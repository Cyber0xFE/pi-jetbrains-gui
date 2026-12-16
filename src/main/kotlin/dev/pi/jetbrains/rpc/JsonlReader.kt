package dev.pi.jetbrains.rpc

import java.io.BufferedReader
import java.io.IOException
import java.io.InputStream
import java.io.InputStreamReader
import java.nio.charset.StandardCharsets

/** Raised when a single JSONL record exceeds the configured limit and is skipped. */
class RpcLineTooLongException(val limit: Int, val head: String = "") :
    IOException("RPC record exceeded $limit characters; skipping it")

/**
 * Strict JSONL reader for pi's stdout.
 *
 * Framing is LF-only. A UTF-8 [InputStreamReader] keeps multi-byte characters intact when a
 * character is split across pipe reads, which is why this does not scan raw bytes.
 */
class JsonlReader(
    private val input: InputStream,
    private val maxLineChars: Int = DEFAULT_MAX_LINE_CHARS,
    private val onLine: (String) -> Unit,
    private val onError: (Throwable) -> Unit,
) {
    fun run() {
        val reader = BufferedReader(InputStreamReader(input, StandardCharsets.UTF_8))
        val chunk = CharArray(CHUNK_CHARS)
        val line = StringBuilder()
        // Non-null while discarding an over-long record; keeps its head for request correlation.
        var oversizedHead: String? = null

        while (true) {
            val read = try {
                reader.read(chunk)
            } catch (e: IOException) {
                onError(e)
                return
            }
            if (read < 0) break

            var i = 0
            while (i < read) {
                val ch = chunk[i]
                if (ch == '\n') {
                    if (oversizedHead != null) {
                        onError(RpcLineTooLongException(maxLineChars, oversizedHead))
                        oversizedHead = null
                    } else {
                        emit(line)
                    }
                    line.setLength(0)
                } else if (oversizedHead == null) {
                    if (line.length == maxLineChars) {
                        oversizedHead = line.substring(0, minOf(HEAD_CHARS, line.length))
                        line.setLength(0)
                    } else {
                        line.append(ch)
                    }
                }
                i++
            }
        }

        if (oversizedHead != null) {
            onError(RpcLineTooLongException(maxLineChars, oversizedHead))
        } else if (line.isNotEmpty()) {
            emit(line)
        }
    }

    private fun emit(raw: StringBuilder) {
        var end = raw.length
        if (end > 0 && raw[end - 1] == '\r') end--
        if (end == 0) return
        val record = raw.substring(0, end)
        try {
            onLine(record)
        } catch (t: Throwable) {
            onError(t)
        }
    }

    companion object {
        /**
         * Single-record ceiling. Long sessions embed base64 screenshots and tool output, so
         * `get_messages` / `get_entries` answers regularly exceed the old 32 MB limit; records over
         * the ceiling are skipped instead of killing the reader.
         */
        const val DEFAULT_MAX_LINE_CHARS: Int = 128 * 1024 * 1024
        const val HEAD_CHARS: Int = 512
        private const val CHUNK_CHARS = 8 * 1024
    }
}
