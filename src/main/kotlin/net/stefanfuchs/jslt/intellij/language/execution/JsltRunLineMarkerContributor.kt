package net.stefanfuchs.jslt.intellij.language.execution

import com.intellij.execution.lineMarker.RunLineMarkerContributor
import com.intellij.icons.AllIcons
import com.intellij.openapi.actionSystem.AnAction
import com.intellij.openapi.actionSystem.AnActionEvent
import com.intellij.openapi.wm.ToolWindowManager
import com.intellij.psi.PsiElement
import com.intellij.psi.util.PsiTreeUtil
import net.stefanfuchs.jslt.intellij.language.JsltFile
import net.stefanfuchs.jslt.intellij.language.ui.JsltExecutionDialog

/**
 * Adds a green Run icon in the gutter of the first non-whitespace element in a .jslt file
 * to open/run the JSLT transformation.
 */
class JsltRunLineMarkerContributor : RunLineMarkerContributor() {

    override fun getInfo(element: PsiElement): Info? {
        val file = element.containingFile as? JsltFile ?: return null
        val firstLeaf = PsiTreeUtil.firstChild(file) ?: return null
        if (element != firstLeaf) return null

        val action = object : AnAction("Run JSLT Transformation", "Open JSLT Preview / Executor", AllIcons.RunConfigurations.TestState.Run) {
            override fun actionPerformed(e: AnActionEvent) {
                val project = e.project ?: return
                val vf = file.virtualFile
                val pairedPath = vf?.let { JsltExecutionSettings.getInstance(project).getPairedJsonPath(it.path) }
                val toolWindow = ToolWindowManager.getInstance(project).getToolWindow("JSLT Preview")
                if (toolWindow != null && !pairedPath.isNullOrBlank()) {
                    toolWindow.show(null)
                } else {
                    JsltExecutionDialog(project, jsltContent = file.text, jsltFile = vf).show()
                }
            }
        }
        return Info(AllIcons.RunConfigurations.TestState.Run, arrayOf(action)) { "Run JSLT Transformation" }
    }
}
