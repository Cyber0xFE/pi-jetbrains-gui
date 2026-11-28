package dev.pi.jetbrains.ui

import com.intellij.ide.AppLifecycleListener
import com.intellij.openapi.application.ApplicationInfo
import com.intellij.openapi.diagnostic.Logger
import com.intellij.openapi.util.SystemInfoRt
import com.intellij.ui.jcef.JBCefAppRequiredArgumentsProvider

/**
 * Applies the JCEF rendering workaround before the first browser is initialized.
 *
 * IDEA 2025+ may enable JCEF remote/OSR rendering depending on the bundled JCEF version.
 * The provider is invoked while JCEF assembles its Chromium arguments, including when another
 * plugin initializes JCEF before the Pi tool window is opened.
 *
 * Windows also refuses to start Chromium's browser process from an elevated (administrator) IDE;
 * the webview then stays blank. `--do-not-de-elevate` keeps the browser process in the IDE's
 * elevated token, so it is added only when the IDE process really is elevated.
 */
object JcefCompatibility {
    private const val MINIMUM_BASELINE = 251
    private const val GPU_COMPOSITING_ARGUMENT = "--disable-gpu-compositing"
    private const val DO_NOT_DE_ELEVATE_ARGUMENT = "--do-not-de-elevate"
    private const val EXTRA_ARGS_PROPERTY = "ide.browser.jcef.extra.args"
    private const val REMOTE_PROPERTY = "jcef.remote.enabled"
    private const val OUT_OF_PROCESS_PROPERTY = "ide.browser.jcef.out-of-process.enabled"
    private val LOG = Logger.getInstance(JcefCompatibility::class.java)

    fun apply() {
        if (isAffectedIde()) {
            System.setProperty(REMOTE_PROPERTY, "false")
            System.setProperty(OUT_OF_PROCESS_PROPERTY, "false")
        }
        val arguments = desiredArguments()
        if (arguments.isEmpty()) return

        appendArguments(arguments)
        LOG.info(
            "Applied JCEF compatibility settings: " +
                "remote=${System.getProperty(REMOTE_PROPERTY)}, " +
                "outOfProcess=${System.getProperty(OUT_OF_PROCESS_PROPERTY)}, " +
                "extraArgs=${System.getProperty(EXTRA_ARGS_PROPERTY)}, " +
                "elevated=${ProcessElevation.isElevated()}",
        )
    }

    fun requiredArguments(): List<String> {
        val arguments = desiredArguments()
        if (arguments.isEmpty()) return emptyList()
        apply()
        return arguments
    }

    private fun desiredArguments(): List<String> = buildList {
        if (isAffectedIde()) add(GPU_COMPOSITING_ARGUMENT)
        if (ProcessElevation.isElevated()) add(DO_NOT_DE_ELEVATE_ARGUMENT)
    }

    private fun appendArguments(arguments: List<String>) {
        synchronized(this) {
            System.setProperty(
                EXTRA_ARGS_PROPERTY,
                mergeExtraArguments(System.getProperty(EXTRA_ARGS_PROPERTY), arguments),
            )
        }
    }

    /**
     * Chromium splits `ide.browser.jcef.extra.args` on commas, so a new flag has to join that list
     * instead of replacing it; flags that are already present are kept as they are so repeated
     * [apply] calls stay idempotent.
     */
    internal fun mergeExtraArguments(existing: String?, arguments: List<String>): String {
        val current = existing.orEmpty()
            .split(',')
            .map { it.trim() }
            .filter { it.isNotEmpty() }
        return (current + arguments.filterNot { it in current }).joinToString(",")
    }

    private fun isAffectedIde(): Boolean =
        runCatching { ApplicationInfo.getInstance().build.baselineVersion >= MINIMUM_BASELINE }.getOrDefault(false)
}

/**
 * Detects whether the current process runs with an elevated (administrator) Windows token.
 *
 * The result is cached: the token cannot change for a running IDE process. JNA lives in the IDE's
 * bundled JNA module, so it is reached through reflection and simply reports "not elevated" when
 * that module is unavailable (non-Windows platforms, or an IDE that ships without JNA).
 */
object ProcessElevation {
    private val LOG = Logger.getInstance(ProcessElevation::class.java)
    private val elevated: Boolean by lazy { detect() }

    fun isElevated(): Boolean = elevated

    private fun detect(): Boolean {
        if (!SystemInfoRt.isWindows) return false
        return runCatching {
            val advapi32Util = Class.forName("com.sun.jna.platform.win32.Advapi32Util")
            advapi32Util.getMethod("isCurrentProcessElevated").invoke(null) as Boolean
        }.getOrElse { error ->
            LOG.debug("Cannot detect whether the IDE runs as administrator", error)
            false
        }
    }
}

/** Applies the workaround as soon as the application frame exists, before JCEF is initialized. */
class PiJcefAppLifecycleListener : AppLifecycleListener {
    override fun appFrameCreated(commandLineArgs: List<String>) {
        JcefCompatibility.apply()
    }
}

class PiJcefRequiredArgumentsProvider : JBCefAppRequiredArgumentsProvider {
    override val options: List<String>
        get() = JcefCompatibility.requiredArguments()
}
