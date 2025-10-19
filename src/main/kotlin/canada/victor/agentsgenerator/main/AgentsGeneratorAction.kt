package canada.victor.agentsgenerator.main

import com.intellij.openapi.actionSystem.AnAction
import com.intellij.openapi.actionSystem.AnActionEvent
import com.intellij.openapi.wm.ToolWindowManager

/**
 * Action that is executed when the user clicks the "Generate AGENTS.md" menu item.
 * Its purpose is to show the main "AgentsGenerator" tool window.
 */
class AgentsGeneratorAction : AnAction() {
    override fun actionPerformed(e: AnActionEvent) {
        val project = e.project ?: return
        // Retrieve the ToolWindow instance using its registered ID
        val toolWindow = ToolWindowManager.getInstance(project).getToolWindow("AgentsGenerator")
        // Show the tool window to the user
        toolWindow?.show()
    }
}