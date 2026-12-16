package dev.pi.jetbrains.rpc

import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import java.io.IOException
import java.time.Duration
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import java.util.concurrent.TimeoutException
import java.util.concurrent.atomic.AtomicLong

/** Raised for requests still pending when the child process exits. */
class PiProcessExitedException(val exitCode: Int?) :
    IOException("pi process exited (code=${exitCode ?: "unknown"})")

/** Raised when a command is not answered within its deadline. */
class PiRequestTimeoutException(
    val requestId: String,
    val commandType: String,
    val timeout: Duration,
) : TimeoutException("pi did not answer '$commandType' ($requestId) within ${timeout.toMillis()}ms")

/**
 * Raised when pi answered a command but its record could not be parsed.
 *
 * Without this the deferred stays pending and the request only surfaces as a misleading timeout,
 * which hides the actual cause (e.g. a `StackOverflowError` from a deeply nested `get_tree`).
 */
class PiResponseParseException(
    val requestId: String,
    val commandType: String,
    cause: Throwable,
) : IOException(
    "pi answered '$commandType' ($requestId) with an unparseable record (${cause.javaClass.simpleName})",
    cause,
)

/** Raised when pi's answer exceeded the reader's single-record ceiling and was skipped. */
class PiRecordTooLargeException(
    val requestId: String,
    val commandType: String,
    val limit: Int,
) : IOException("pi answered '$commandType' ($requestId) with a record over the $limit character limit")

/**
 * Command / response correlation and event fan-out over one [PiProcess] (plan 5.3).
 *
 * Both responses and session events are published on [events]; responses additionally resolve the
 * matching [send] deferred. Stream consumers should ignore [PiEvent.Response].
 */
class PiClient(
    private val process: PiProcess,
    private val log: (String) -> Unit = {},
    private val requestTimeout: Duration = DEFAULT_TIMEOUT,
    private val onExit: (Int?) -> Unit = {},
) {
    private class Pending(
        val command: RpcCommand,
        val deferred: CompletableDeferred<RpcResponse>,
        val deadline: Duration,
    )

    private val _events = MutableSharedFlow<PiEvent>(
        extraBufferCapacity = 1024,
        onBufferOverflow = kotlinx.coroutines.channels.BufferOverflow.DROP_OLDEST,
    )
    val events: SharedFlow<PiEvent> = _events.asSharedFlow()

    private val _running = MutableStateFlow(false)
    val running: StateFlow<Boolean> = _running.asStateFlow()

    private val pending = ConcurrentHashMap<String, Pending>()
    private val sequence = AtomicLong()
    private val timeouts = Executors.newSingleThreadScheduledExecutor { runnable ->
        Thread(runnable, "pi-request-timeouts").apply { isDaemon = true }
    }

    val exitCode: Int?
        get() = process.exitCode

    fun start(): Boolean {
        val started = process.start(
            onStdoutLine = ::handleLine,
            onStderrLine = { log("[stderr] $it") },
            onExit = ::handleExit,
            onOversizedRecord = ::handleOversizedRecord,
        )
        _running.value = started
        return started
    }

    /** Sends a command and resolves with its response. The id is generated when absent. */
    fun send(command: RpcCommand, timeout: Duration = requestTimeout): CompletableDeferred<RpcResponse> {
        val id = command.id ?: "req-${sequence.incrementAndGet()}"
        val request = command.copy(id = id)
        val deferred = CompletableDeferred<RpcResponse>()
        pending[id] = Pending(request, deferred, timeout)

        val payload = PiJson.encodeToString(RpcCommand.serializer(), request)
        if (!process.writeLine(payload)) {
            pending.remove(id)
            deferred.completeExceptionally(IOException("pi process is not running"))
            return deferred
        }

        val scheduled = timeouts.schedule(
            { completeTimeout(id) },
            timeout.toMillis(),
            TimeUnit.MILLISECONDS,
        )
        deferred.invokeOnCompletion { scheduled.cancel(false) }
        return deferred
    }

    /** Sends a response to an extension_ui_request (it is not a normal RPC command). */
    fun respondToExtensionUi(response: RpcExtensionUiResponse): Boolean {
        val payload = when (response) {
            is RpcExtensionUiResponse.Value -> PiJson.encodeToString(RpcExtensionUiResponse.Value.serializer(), response)
            is RpcExtensionUiResponse.Confirmation -> PiJson.encodeToString(RpcExtensionUiResponse.Confirmation.serializer(), response)
            is RpcExtensionUiResponse.Cancelled -> PiJson.encodeToString(RpcExtensionUiResponse.Cancelled.serializer(), response)
        }
        return process.writeLine(payload)
    }

    /** Stops the child process; pending requests fail with [PiProcessExitedException]. */
    fun stop() {
        process.stop()
        _running.value = false
    }

    /** Stops the process and releases the timeout scheduler. The client is unusable afterwards. */
    fun close() {
        stop()
        timeouts.shutdownNow()
    }

    private fun completeTimeout(id: String) {
        val request = pending.remove(id) ?: return
        log("request $id (${request.command.type}) timed out")
        request.deferred.completeExceptionally(
            PiRequestTimeoutException(id, request.command.type, request.deadline),
        )
    }

    private fun handleLine(line: String) {
        val event = try {
            PiEvent.parse(line)
        } catch (t: Throwable) {
            failUnparseableResponse(line, t)
            log("dropping unparseable record: ${t.message ?: t.javaClass.simpleName} :: ${line.take(200)}")
            return
        }

        if (event is PiEvent.Response) {
            val id = event.response.id
            when {
                id == null -> log("response without id: command=${event.response.command}")
                else -> {
                    val request = pending.remove(id)
                    if (request == null) {
                        log("response for unknown id $id (command=${event.response.command})")
                    } else {
                        request.deferred.complete(event.response)
                    }
                }
            }
        }

        if (!_events.tryEmit(event)) {
            log("event buffer overflow, dropped ${event.javaClass.simpleName}")
        }
    }

    /**
     * A response that fails to parse never resolves its deferred on its own, so fail the pending
     * request here. The id is read from the record head instead of re-parsing the payload, which is
     * exactly what just failed.
     */
    private fun failUnparseableResponse(line: String, cause: Throwable) {
        failPendingResponse(line.take(PARSE_FAILURE_HEAD_CHARS), "unparseable response") { id, command ->
            PiResponseParseException(id, command.type, cause)
        }
    }

    /** An oversized record is skipped by the reader; fail its request instead of waiting for timeout. */
    private fun handleOversizedRecord(head: String, limit: Int) {
        failPendingResponse(head, "oversized response") { id, command ->
            PiRecordTooLargeException(id, command.type, limit)
        }
    }

    private fun failPendingResponse(
        head: String,
        reason: String,
        error: (String, RpcCommand) -> Throwable,
    ) {
        if (!RESPONSE_TYPE.containsMatchIn(head)) return
        val id = REQUEST_ID.find(head)?.groupValues?.get(1) ?: return
        val request = pending.remove(id) ?: return
        log("failing $id (${request.command.type}) after $reason")
        request.deferred.completeExceptionally(error(id, request.command))
    }

    private fun handleExit(code: Int?) {
        _running.value = false
        val failure = PiProcessExitedException(code)
        val outstanding = pending.keys.toList()
        if (outstanding.isNotEmpty()) {
            log("failing ${outstanding.size} pending request(s) after exit")
        }
        for (id in outstanding) {
            pending.remove(id)?.deferred?.completeExceptionally(failure)
        }
        onExit(code)
    }

    companion object {
        val DEFAULT_TIMEOUT: Duration = Duration.ofSeconds(30)

        /** pi writes `id`/`type` first, so the head is enough to correlate a broken record. */
        private const val PARSE_FAILURE_HEAD_CHARS = 512
        private val RESPONSE_TYPE = Regex("\"type\"\\s*:\\s*\"response\"")
        private val REQUEST_ID = Regex("\"id\"\\s*:\\s*\"([^\"\\\\]{1,120})\"")
    }
}
