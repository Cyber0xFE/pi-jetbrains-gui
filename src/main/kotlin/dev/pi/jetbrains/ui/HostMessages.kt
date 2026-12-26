package dev.pi.jetbrains.ui

import dev.pi.jetbrains.PiChatService
import dev.pi.jetbrains.rpc.PiJson
import dev.pi.jetbrains.rpc.RpcModelInfo
import dev.pi.jetbrains.rpc.RpcResponse
import dev.pi.jetbrains.rpc.RpcSlashCommand
import dev.pi.jetbrains.session.FlatTreeEntry
import dev.pi.jetbrains.session.SessionSummary
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonElement

/** One message from Kotlin to the webview; see `web/src/types.ts` (`Inbound`). */
@Serializable
data class HostContextUsage(
    val tokens: Long? = null,
    val contextWindow: Long? = null,
    val percent: Double? = null,
)

/** Cumulative session usage shown in the TUI-style footer. */
@Serializable
data class HostUsage(
    val input: Long? = null,
    val output: Long? = null,
    val cacheRead: Long? = null,
    val cacheWrite: Long? = null,
    val cost: Double? = null,
)

@Serializable
data class HostRetry(
    val attempt: Int = 0,
    val maxAttempts: Int = 0,
    val delayMs: Long = 0,
    val errorMessage: String? = null,
)

@Serializable
data class HostStatus(
    val phase: String,
    val message: String,
    val node: String? = null,
    val pi: String? = null,
    val sessionId: String? = null,
    val sessionFile: String? = null,
    val sessionName: String? = null,
    val model: String? = null,
    val provider: String? = null,
    val reasoning: Boolean? = null,
    val thinkingLevel: String? = null,
    val isStreaming: Boolean = false,
    val isCompacting: Boolean = false,
    val autoCompaction: Boolean = true,
    val contextWindow: Long? = null,
    val usage: HostUsage? = null,
    val context: HostContextUsage? = null,
    val retry: HostRetry? = null,
    val pendingContexts: List<String> = emptyList(),
) {
    companion object {
        fun from(status: PiChatService.Status): HostStatus = HostStatus(
            phase = status.phase.name.lowercase(),
            message = status.message,
            node = status.node,
            pi = status.pi,
            sessionId = status.sessionId,
            sessionFile = status.sessionFile,
            sessionName = status.sessionName,
            model = status.model,
            provider = status.provider,
            reasoning = status.reasoning,
            thinkingLevel = status.thinkingLevel,
            isStreaming = status.isStreaming,
            isCompacting = status.isCompacting,
            autoCompaction = status.autoCompaction,
            contextWindow = status.contextWindow,
            usage = status.context?.let { usage ->
                HostUsage(
                    input = usage.input,
                    output = usage.output,
                    cacheRead = usage.cacheRead,
                    cacheWrite = usage.cacheWrite,
                    cost = usage.cost,
                )
            },
            context = status.context?.let { usage ->
                HostContextUsage(usage.tokens, usage.contextWindow, usage.percent)
            },
            retry = status.retry?.let {
                HostRetry(it.attempt, it.maxAttempts, it.delayMs, it.errorMessage)
            },
            pendingContexts = status.pendingContexts,
        )
    }
}

@Serializable
data class HostTheme(
    val background: String,
    val foreground: String,
    val foregroundDim: String,
    val raisedBackground: String,
    val border: String,
    val accent: String,
    val error: String,
    val errorBackground: String,
    val dark: Boolean,
    val fontSize: Float,
    /** Optional `data:` URI with the background image; null or blank means no image. */
    val backgroundImage: String? = null,
    /** Background image opacity as a 0..1 fraction. */
    val backgroundImageOpacity: Float = 0f,
    /** Wheel scroll sensitivity as a fraction of the default speed (1 = default). */
    val wheelSensitivity: Float = 1f,
    /** UI language used by the webview (`zh` or `en`). */
    val language: String = "en",
)

@Serializable
data class HostThemeMessage(val type: String = "theme", val theme: HostTheme)

@Serializable
data class HostStatusMessage(val type: String = "status", val status: HostStatus)

@Serializable
data class HostRecordsMessage(val type: String = "records", val records: List<JsonElement>)

@Serializable
data class HostHistoryMessage(
    val type: String = "history",
    val messages: List<JsonElement>,
    val final: Boolean,
)

@Serializable
data class HostNoticeMessage(
    val type: String = "notice",
    val level: String = "error",
    val message: String,
)

@Serializable
data class HostExtensionStatusMessage(
    val type: String = "extension_status",
    val key: String,
    val text: String? = null,
)

@Serializable
data class HostWidgetMessage(
    val type: String = "widget",
    val key: String,
    val lines: List<String> = emptyList(),
    val placement: String = "aboveEditor",
)

/** One session row for the session picker (plan M3.2). */
@Serializable
data class HostSession(
    val path: String,
    val id: String,
    val name: String? = null,
    val cwd: String? = null,
    val created: Long? = null,
    val modified: Long = 0,
    val messageCount: Int = 0,
    val firstMessage: String? = null,
    val parentSessionPath: String? = null,
    val current: Boolean = false,
) {
    companion object {
        fun from(summary: SessionSummary, currentPath: String?): HostSession = HostSession(
            path = summary.path,
            id = summary.id,
            name = summary.name,
            cwd = summary.cwd,
            created = summary.created,
            modified = summary.modified,
            messageCount = summary.messageCount,
            firstMessage = summary.firstMessage,
            parentSessionPath = summary.parentSessionPath,
            current = summary.path == currentPath,
        )
    }
}

@Serializable
data class HostSessionsMessage(val type: String = "sessions", val sessions: List<HostSession>)

/** One row of the flattened `get_tree` result (plan M3.3). */
@Serializable
data class HostTreeEntry(
    val id: String,
    val parentId: String? = null,
    val type: String,
    val role: String? = null,
    val label: String? = null,
    val text: String = "",
    val depth: Int = 0,
    val forkable: Boolean = false,
    val active: Boolean = false,
    val images: List<ClientImage> = emptyList(),
) {
    companion object {
        fun from(entry: FlatTreeEntry): HostTreeEntry = HostTreeEntry(
            id = entry.id,
            parentId = entry.parentId,
            type = entry.type,
            role = entry.role,
            label = entry.label,
            text = entry.text,
            depth = entry.depth,
            forkable = entry.forkable,
            active = entry.active,
            images = entry.images.map { ClientImage(data = it.data, mimeType = it.mimeType) },
        )
    }
}

@Serializable
data class HostTreeMessage(
    val type: String = "session_tree",
    val entries: List<HostTreeEntry>,
    val leafId: String? = null,
    val sessionId: String? = null,
)

/** Picker row for `get_available_models` (plan M3.4). */
@Serializable
data class HostModel(
    val id: String,
    val name: String? = null,
    val provider: String? = null,
    val reasoning: Boolean? = null,
    val contextWindow: Long? = null,
    val maxTokens: Long? = null,
    val api: String? = null,
    val baseUrl: String? = null,
    val input: List<String>? = null,
    /** True when the model was added via the dialog (~/.pi/agent/models.json `providers`). */
    val custom: Boolean = false,
) {
    companion object {
        fun from(model: RpcModelInfo, custom: Boolean): HostModel = HostModel(
            id = model.id,
            name = model.name,
            provider = model.provider,
            reasoning = model.reasoning,
            contextWindow = model.contextWindow,
            maxTokens = model.maxTokens,
            api = model.api,
            baseUrl = model.baseUrl,
            input = model.input,
            custom = custom,
        )
    }
}

@Serializable
data class HostModelsMessage(
    val type: String = "models",
    val models: List<HostModel>,
    val currentProvider: String? = null,
    val currentModel: String? = null,
    val defaultProvider: String? = null,
    val defaultModel: String? = null,
)

@Serializable
data class HostThinkingLevelsMessage(
    val type: String = "thinking_levels",
    val levels: List<String>,
    val current: String? = null,
)

/** Slash command completion row (plan M3.8). */
@Serializable
data class HostCommand(
    val name: String,
    val description: String? = null,
    val source: String = "prompt",
) {
    companion object {
        fun from(command: RpcSlashCommand): HostCommand =
            HostCommand(command.name, command.description, command.source)
    }
}

@Serializable
data class HostCommandsMessage(val type: String = "commands", val commands: List<HostCommand>)

@Serializable
data class HostFilesMessage(val type: String = "files", val files: List<String>)

/** Clears the transcript after `switch_session` / `new_session` / `fork`. */
@Serializable
data class HostResetMessage(val type: String = "reset", val reason: String = "session")

/** Seeds the composer, e.g. with the prompt text returned by `fork`. */
@Serializable
data class HostPrefillMessage(
    val type: String = "prefill",
    val text: String,
    val images: List<ClientImage> = emptyList(),
)

/** `/btw` side-question events: stages, answer/thinking deltas, then `answer`/`stopped`/`error`. */
@Serializable
data class HostBtwMessage(
    val type: String = "btw",
    val state: String,
    val question: String,
    val delta: String? = null,
    val thinkingDelta: String? = null,
    val answer: String? = null,
    val error: String? = null,
)

@Serializable
data class HostFocusComposerMessage(val type: String = "focus_composer")

/** Restores cleared queue messages to the composer for editing (pi TUI `Alt+Up` dequeue). */
@Serializable
data class HostDequeueMessage(
    val type: String = "dequeue",
    val steering: List<String> = emptyList(),
    val followUp: List<String> = emptyList(),
)

@Serializable
data class HostScrollToLatestMessage(val type: String = "scroll_to_latest")

@Serializable
data class HostScrollToFirstMessage(val type: String = "scroll_to_first")

/** Jumps to the previous or next user message relative to the current viewport. */
@Serializable
data class HostScrollToUserMessageMessage(
    val type: String = "scroll_to_user_message",
    val direction: String,
)

/** Outcome of a `!` shell command (pi TUI bash mode), sent once after the command finished. */
@Serializable
data class HostBashResultMessage(
    val type: String = "bash_result",
    val id: String,
    val command: String,
    val output: String,
    val exitCode: Int? = null,
    val cancelled: Boolean = false,
    val truncated: Boolean = false,
    val fullOutputPath: String? = null,
    val excludeFromContext: Boolean = false,
    val error: String? = null,
)

/** Result of a `load_image` request: the data URI for a local Markdown image, or an error. */
@Serializable
data class HostImageMessage(
    val type: String = "image",
    val path: String,
    val src: String? = null,
    val error: String? = null,
)

/** One message from the webview to Kotlin; see `web/src/types.ts` (`Outbound`). */
@Serializable
data class ClientMessage(
    val type: String,
    val message: String? = null,
    /** `open_path` / `open_url` payloads (M2 editor navigation). */
    val path: String? = null,
    val line: Int? = null,
    val endLine: Int? = null,
    val url: String? = null,
    /** M3 model / thinking / session selectors. */
    val provider: String? = null,
    val modelId: String? = null,
    /** `save_custom_model` payload (new model appended to ~/.pi/agent/models.json). */
    val api: String? = null,
    val baseUrl: String? = null,
    val apiKey: String? = null,
    val contextWindow: Long? = null,
    val maxTokens: Long? = null,
    val reasoning: Boolean? = null,
    val input: List<String> = emptyList(),
    val level: String? = null,
    val enabled: Boolean? = null,
    val entryId: String? = null,
    /** Session id for `switch_session`; lets the host find a tab that already opened it. */
    val sessionId: String? = null,
    /** Session title for `set_session_name`. */
    val name: String? = null,
    /** `remove_context`: zero-based position of the queued editor context to drop. */
    val index: Int? = null,
    /** `/btw` side question text. */
    val question: String? = null,
    /** `bash` shell escape: request correlation id echoed back in `bash_result`. */
    val id: String? = null,
    /** `bash` shell escape: the command to run (without the `!` prefix). */
    val command: String? = null,
    /** `bash` shell escape: `!!` — keep the output out of the LLM context. */
    val excludeFromContext: Boolean? = null,
    /** Queue behavior for `prompt` while pi is streaming: `steer` or `followUp`. */
    val streamingBehavior: String? = null,
    /** `fork` by timestamp: locates the user message on the current branch when `entryId` is omitted. */
    val targetTimestamp: Long? = null,
    /** `send_queued`: pending messages re-ordered by the queue editor, posted one by one. */
    val queued: List<ClientQueuedMessage> = emptyList(),
    /** Clipboard/editor images sent with a prompt; also used by `copy_image` requests. */
    val images: List<ClientImage> = emptyList(),
)

/** One message from the queue editor; `kind` keeps the steering/follow-up identity. */
@Serializable
data class ClientQueuedMessage(
    val text: String,
    val kind: String = "followUp",
)

@Serializable
data class ClientImage(
    val data: String,
    val mimeType: String,
)

/** Encodes host messages with the shared RPC JSON settings. */
object HostMessages {
    fun theme(theme: HostTheme): JsonElement =
        PiJson.encodeToJsonElement(HostThemeMessage.serializer(), HostThemeMessage(theme = theme))

    fun status(status: PiChatService.Status): JsonElement =
        PiJson.encodeToJsonElement(HostStatusMessage.serializer(), HostStatusMessage(status = HostStatus.from(status)))

    /** The reducer only reads response metadata; data travels via dedicated host messages. */
    fun response(response: RpcResponse): JsonElement =
        PiJson.encodeToJsonElement(RpcResponse.serializer(), response.copy(data = null))

    fun records(records: List<JsonElement>): JsonElement =
        PiJson.encodeToJsonElement(HostRecordsMessage.serializer(), HostRecordsMessage(records = records))

    fun history(messages: List<JsonElement>, final: Boolean): JsonElement =
        PiJson.encodeToJsonElement(
            HostHistoryMessage.serializer(),
            HostHistoryMessage(messages = messages, final = final),
        )

    fun notice(message: String, level: String = "error"): JsonElement =
        PiJson.encodeToJsonElement(
            HostNoticeMessage.serializer(),
            HostNoticeMessage(level = level, message = message),
        )

    fun extensionStatus(key: String, text: String?): JsonElement =
        PiJson.encodeToJsonElement(
            HostExtensionStatusMessage.serializer(),
            HostExtensionStatusMessage(key = key, text = text),
        )

    fun widget(key: String, lines: List<String>, placement: String): JsonElement =
        PiJson.encodeToJsonElement(
            HostWidgetMessage.serializer(),
            HostWidgetMessage(key = key, lines = lines, placement = placement),
        )

    fun sessions(sessions: List<SessionSummary>, currentPath: String?): JsonElement =
        PiJson.encodeToJsonElement(
            HostSessionsMessage.serializer(),
            HostSessionsMessage(sessions = sessions.map { HostSession.from(it, currentPath) }),
        )

    fun tree(entries: List<FlatTreeEntry>, leafId: String?, sessionId: String?): JsonElement =
        PiJson.encodeToJsonElement(
            HostTreeMessage.serializer(),
            HostTreeMessage(
                entries = entries.map { HostTreeEntry.from(it) },
                leafId = leafId,
                sessionId = sessionId,
            ),
        )

    fun models(
        models: List<RpcModelInfo>,
        currentProvider: String?,
        currentModel: String?,
        defaultProvider: String? = null,
        defaultModel: String? = null,
        customKeys: Set<Pair<String, String>> = emptySet(),
    ): JsonElement =
        PiJson.encodeToJsonElement(
            HostModelsMessage.serializer(),
            HostModelsMessage(
                models = models.map {
                    HostModel.from(
                        it,
                        custom = it.provider != null && customKeys.contains(it.provider to it.id),
                    )
                },
                currentProvider = currentProvider,
                currentModel = currentModel,
                defaultProvider = defaultProvider,
                defaultModel = defaultModel,
            ),
        )

    fun thinkingLevels(levels: List<String>, current: String?): JsonElement =
        PiJson.encodeToJsonElement(
            HostThinkingLevelsMessage.serializer(),
            HostThinkingLevelsMessage(levels = levels, current = current),
        )

    fun commands(commands: List<RpcSlashCommand>): JsonElement =
        PiJson.encodeToJsonElement(
            HostCommandsMessage.serializer(),
            HostCommandsMessage(commands = commands.map { HostCommand.from(it) }),
        )

    fun files(files: List<String>): JsonElement =
        PiJson.encodeToJsonElement(HostFilesMessage.serializer(), HostFilesMessage(files = files))

    fun reset(reason: String = "session"): JsonElement =
        PiJson.encodeToJsonElement(HostResetMessage.serializer(), HostResetMessage(reason = reason))

    fun prefill(text: String, images: List<ClientImage> = emptyList()): JsonElement =
        PiJson.encodeToJsonElement(
            HostPrefillMessage.serializer(),
            HostPrefillMessage(text = text, images = images),
        )

    fun btw(
        state: String,
        question: String,
        delta: String? = null,
        thinkingDelta: String? = null,
        answer: String? = null,
        error: String? = null,
    ): JsonElement =
        PiJson.encodeToJsonElement(
            HostBtwMessage.serializer(),
            HostBtwMessage(state = state, question = question, delta = delta, thinkingDelta = thinkingDelta, answer = answer, error = error),
        )

    fun focusComposer(): JsonElement =
        PiJson.encodeToJsonElement(HostFocusComposerMessage.serializer(), HostFocusComposerMessage())

    fun dequeue(steering: List<String>, followUp: List<String>): JsonElement =
        PiJson.encodeToJsonElement(
            HostDequeueMessage.serializer(),
            HostDequeueMessage(steering = steering, followUp = followUp),
        )

    fun scrollToLatest(): JsonElement =
        PiJson.encodeToJsonElement(HostScrollToLatestMessage.serializer(), HostScrollToLatestMessage())

    fun scrollToFirst(): JsonElement =
        PiJson.encodeToJsonElement(HostScrollToFirstMessage.serializer(), HostScrollToFirstMessage())

    fun scrollToUserMessage(direction: String): JsonElement =
        PiJson.encodeToJsonElement(
            HostScrollToUserMessageMessage.serializer(),
            HostScrollToUserMessageMessage(direction = direction),
        )

    fun image(path: String, src: String? = null, error: String? = null): JsonElement =
        PiJson.encodeToJsonElement(
            HostImageMessage.serializer(),
            HostImageMessage(path = path, src = src, error = error),
        )

    fun bashResult(
        id: String,
        command: String,
        output: String,
        exitCode: Int? = null,
        cancelled: Boolean = false,
        truncated: Boolean = false,
        fullOutputPath: String? = null,
        excludeFromContext: Boolean = false,
        error: String? = null,
    ): JsonElement =
        PiJson.encodeToJsonElement(
            HostBashResultMessage.serializer(),
            HostBashResultMessage(
                id = id,
                command = command,
                output = output,
                exitCode = exitCode,
                cancelled = cancelled,
                truncated = truncated,
                fullOutputPath = fullOutputPath,
                excludeFromContext = excludeFromContext,
                error = error,
            ),
        )
}
