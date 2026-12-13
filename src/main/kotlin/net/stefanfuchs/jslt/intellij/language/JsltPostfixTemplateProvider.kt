package net.stefanfuchs.jslt.intellij.language

import com.intellij.codeInsight.template.postfix.templates.PostfixTemplate
import com.intellij.codeInsight.template.postfix.templates.PostfixTemplateExpressionSelector
import com.intellij.codeInsight.template.postfix.templates.PostfixTemplateProvider
import com.intellij.codeInsight.template.postfix.templates.PostfixTemplateWithExpressionSelector
import com.intellij.openapi.editor.Document
import com.intellij.openapi.editor.Editor
import com.intellij.psi.PsiElement
import com.intellij.psi.PsiFile
import com.intellij.psi.util.PsiTreeUtil
import com.intellij.util.Function
import net.stefanfuchs.jslt.intellij.language.psi.JsltExpr

/**
 * Postfix templates for JSLT expressions:
 * - `.for` -> `[for (<expr>) .]`
 * - `.if` -> `if (<expr>) . else null`
 * - `.size` -> `size(<expr>)`
 * - `.str` -> `string(<expr>)`
 */
class JsltPostfixTemplateProvider : PostfixTemplateProvider {

    private val templates: Set<PostfixTemplate> = setOf(
        JsltWrapTemplate("for", "[for (", ") .]", this),
        JsltWrapTemplate("if", "if (", ") . else null", this),
        JsltWrapTemplate("size", "size(", ")", this),
        JsltWrapTemplate("str", "string(", ")", this)
    )

    override fun getTemplates(): Set<PostfixTemplate> = templates

    override fun isTerminalSymbol(currentChar: Char): Boolean = currentChar == '.'

    override fun preExpand(file: PsiFile, editor: Editor) {}

    override fun afterExpand(file: PsiFile, editor: Editor) {}

    override fun preCheck(copyFile: PsiFile, realEditor: Editor, currentOffset: Int): PsiFile = copyFile

    private class JsltExprSelector : PostfixTemplateExpressionSelector {
        override fun hasExpression(context: PsiElement, copyDocument: Document, newOffset: Int): Boolean {
            return findTargetExpr(context) != null
        }

        override fun getExpressions(context: PsiElement, document: Document, offset: Int): List<PsiElement> {
            val expr = findTargetExpr(context) ?: return emptyList()
            return listOf(expr)
        }

        override fun getRenderer(): Function<PsiElement, String> = Function { it.text }

        private fun findTargetExpr(context: PsiElement): JsltExpr? =
            PsiTreeUtil.getParentOfType(context, JsltExpr::class.java, false)
    }

    private class JsltWrapTemplate(
        name: String,
        private val prefix: String,
        private val suffix: String,
        provider: PostfixTemplateProvider
    ) : PostfixTemplateWithExpressionSelector(
        "jslt.$name",
        name,
        "$prefix<expr>$suffix",
        JsltExprSelector(),
        provider
    ) {
        override fun expandForChooseExpression(expression: PsiElement, editor: Editor) {
            val document = editor.document
            val range = expression.textRange
            val exprText = expression.text
            val replacement = "$prefix$exprText$suffix"
            document.replaceString(range.startOffset, range.endOffset, replacement)
            editor.caretModel.moveToOffset(range.startOffset + replacement.length)
        }
    }
}
