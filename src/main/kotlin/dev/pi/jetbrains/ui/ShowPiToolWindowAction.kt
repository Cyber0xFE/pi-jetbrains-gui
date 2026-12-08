package dev.pi.jetbrains.ui

import com.intellij.openapi.actionSystem.ActionUpdateThread
import com.intellij.openapi.actionSystem.AnAction
import com.intellij.openapi.actionSystem.AnActionEvent
import com.intellij.openapi.actionSystem.CommonDataKeys
import com.intellij.openapi.components.service
import dev.pi.jetbrains.PiChatTabsService
import dev.pi.jetbrains.PiSettings

/** Opens the Pi chat tool window. */
class ShowPiToolWindowAction : AnAction("打开 Pi 面板", "打开 Pi 聊天面板", null) {
    init {
        PiSettings.get().applyShortcuts()
    }

    override fun getActionUpdateThread(): ActionUpdateThread = ActionUpdateThread.BGT

    override fun actionPerformed(event: AnActionEvent) {
        val project = event.project ?: return
        // With auto-attach off, this shortcut also attaches the current selection.
        val editor = event.getData(CommonDataKeys.EDITOR)?.takeIf {
            !PiSettings.get().getState().autoAttachSelection && it.selectionModel.hasSelection()
        }
        project.service<PiChatTabsService>().showToolWindow(editor = editor)
    }

    override fun update(event: AnActionEvent) {
        event.presentation.isEnabledAndVisible = event.project != null
    }
}
