package net.stefanfuchs.jslt.intellij.language

import com.intellij.codeInsight.intention.IntentionAction
import com.intellij.openapi.editor.Editor
import com.intellij.openapi.project.Project
import com.intellij.psi.PsiDocumentManager
import com.intellij.psi.PsiElement
import com.intellij.psi.PsiFile
import com.intellij.psi.SmartPointerManager
import com.intellij.psi.SmartPsiElementPointer
import com.intellij.psi.util.PsiTreeUtil
import net.stefanfuchs.jslt.intellij.language.psi.*

/**
 * Quick fix to remove an unused variable, function, or import declaration.
 */
class RemoveUnusedElementQuickFix(
    private val label: String,
    element: PsiElement
) : IntentionAction {

    private val pointer: SmartPsiElementPointer<PsiElement> =
        SmartPointerManager.getInstance(element.project).createSmartPsiElementPointer(element)

    override fun getText(): String = label
    override fun getFamilyName(): String = "Remove unused JSLT element"
    override fun startInWriteAction(): Boolean = true

    override fun isAvailable(project: Project, editor: Editor?, file: PsiFile?): Boolean =
        pointer.element?.isValid == true

    override fun invoke(project: Project, editor: Editor?, file: PsiFile?) {
        val target = pointer.element ?: return
        target.delete()
    }
}

/**
 * Quick fix to create a `let` variable declaration for an unknown variable usage.
 */
class CreateLetVariableQuickFix(private val varName: String) : IntentionAction {

    override fun getText(): String = "Create 'let $varName' declaration"
    override fun getFamilyName(): String = "Create JSLT variable"
    override fun startInWriteAction(): Boolean = true

    override fun isAvailable(project: Project, editor: Editor?, file: PsiFile?): Boolean =
        file is JsltFile && editor != null

    override fun invoke(project: Project, editor: Editor?, file: PsiFile?) {
        val jsltFile = file as? JsltFile ?: return
        val ed = editor ?: return
        val offset = ed.caretModel.offset
        val elementAt = jsltFile.findElementAt(offset)

        // Find nearest enclosing scope that accepts let assignments, or insert at top of file
        val enclosingScope = PsiTreeUtil.getParentOfType(
            elementAt,
            JsltFunctionBody::class.java,
            JsltObjectBody::class.java,
            JsltArrayForBody::class.java,
            JsltObjectComprehensionForBody::class.java
        )

        val insertOffset = when {
            enclosingScope is JsltFunctionBody -> enclosingScope.textRange.startOffset
            enclosingScope is JsltObjectBody -> {
                val firstChild = enclosingScope.firstChild
                firstChild?.textRange?.startOffset ?: enclosingScope.textRange.startOffset
            }
            else -> {
                val firstExpr = jsltFile.children.firstOrNull { it !is JsltImportDeclarations && it !is com.intellij.psi.PsiComment && it !is com.intellij.psi.PsiWhiteSpace }
                firstExpr?.textRange?.startOffset ?: 0
            }
        }

        val document = ed.document
        document.insertString(insertOffset, "let $varName = null\n")
        PsiDocumentManager.getInstance(project).commitDocument(document)
    }
}

/**
 * Quick fix to create a `def` function stub for an undefined function call.
 */
class CreateFunctionQuickFix(
    private val funcName: String,
    private val paramCount: Int
) : IntentionAction {

    override fun getText(): String = "Create function 'def $funcName(...)'"
    override fun getFamilyName(): String = "Create JSLT function"
    override fun startInWriteAction(): Boolean = true

    override fun isAvailable(project: Project, editor: Editor?, file: PsiFile?): Boolean =
        file is JsltFile && editor != null

    override fun invoke(project: Project, editor: Editor?, file: PsiFile?) {
        val jsltFile = file as? JsltFile ?: return
        val ed = editor ?: return

        val params = (1..paramCount).joinToString(", ") { "arg$it" }
        val stub = "def $funcName($params)\n  null\n\n"

        val lastDef = jsltFile.children.filterIsInstance<JsltFunctionDecl>().lastOrNull()
        val insertOffset = if (lastDef != null) {
            lastDef.textRange.endOffset
        } else {
            val imports = jsltFile.children.filterIsInstance<JsltImportDeclarations>().lastOrNull()
            imports?.textRange?.endOffset ?: 0
        }

        val prefix = if (insertOffset > 0) "\n\n" else ""
        val document = ed.document
        document.insertString(insertOffset, "$prefix$stub")
        PsiDocumentManager.getInstance(project).commitDocument(document)
    }
}
