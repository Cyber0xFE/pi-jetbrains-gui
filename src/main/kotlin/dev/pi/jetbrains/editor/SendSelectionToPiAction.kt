package dev.pi.jetbrains.editor

import com.intellij.openapi.actionSystem.ActionUpdateThread
import com.intellij.openapi.actionSystem.AnAction
import com.intellij.openapi.actionSystem.AnActionEvent
import com.intellij.openapi.actionSystem.CommonDataKeys
import com.intellij.openapi.components.service
import dev.pi.jetbrains.PiChatTabsService

/** Attaches the selected editor code to the pi chat as context (right-click menu). */
class SendSelectionToPiAction : AnAction("发送到 Pi", "将选中的代码关联到 Pi 对话", null) {
    override fun getActionUpdateThread(): ActionUpdateThread = ActionUpdateThread.BGT

    override fun actionPerformed(event: AnActionEvent) {
        val project = event.project ?: return
        val editor = event.getData(CommonDataKeys.EDITOR) ?: return
        if (!editor.selectionModel.hasSelection()) return
        project.service<PiChatTabsService>().showToolWindow(editor = editor)
    }

    override fun update(event: AnActionEvent) {
        val editor = event.getData(CommonDataKeys.EDITOR)
        event.presentation.isEnabledAndVisible = event.project != null &&
            editor?.selectionModel?.hasSelection() == true
    }
}
