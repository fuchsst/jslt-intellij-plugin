package net.stefanfuchs.jslt.intellij.language

import com.intellij.lang.documentation.AbstractDocumentationProvider
import com.intellij.lang.documentation.DocumentationMarkup
import com.intellij.openapi.util.text.HtmlChunk
import com.intellij.psi.PsiComment
import com.intellij.psi.PsiElement
import com.intellij.psi.PsiWhiteSpace
import net.stefanfuchs.jslt.intellij.language.psi.*

/**
 * Provides Quick Documentation (Ctrl+Q / hover) for JSLT built-in functions,
 * user-defined functions, let variables, and function parameters.
 */
class JsltDocumentationProvider : AbstractDocumentationProvider() {

    override fun generateDoc(element: PsiElement?, originalElement: PsiElement?): String? {
        val target = element ?: originalElement ?: return null

        // 1. Built-in function call
        if (target is JsltFunctionName) {
            val resolved = target.reference.resolve()
            if (resolved != null && resolved != target) {
                return generateDoc(resolved, originalElement)
            }
            val spec = JsltBuiltinFunctions.getSpec(target.name ?: "") ?: return null
            return renderBuiltinDoc(spec)
        }

        // Check if originalElement is inside a JsltFunctionName (e.g. IDENT leaf)
        val parentFuncName = originalElement?.parent as? JsltFunctionName
        if (parentFuncName != null && target == originalElement) {
            val spec = JsltBuiltinFunctions.getSpec(parentFuncName.name ?: "")
            if (spec != null) return renderBuiltinDoc(spec)
        }

        // 2. User-defined function declaration
        if (target is JsltFunctionDeclNameDecl) {
            val funcDecl = target.parent as? JsltFunctionDecl ?: return null
            return renderUserFunctionDoc(funcDecl)
        }

        // 3. Let variable declaration
        if (target is JsltLetVariableDecl) {
            val letAssign = target.parent as? JsltLetAssignment ?: return null
            return renderLetVariableDoc(letAssign)
        }

        // 4. Function parameter declaration
        if (target is JsltFunctionDeclParamDecl) {
            val funcDecl = target.parent?.parent as? JsltFunctionDecl
            val funcName = funcDecl?.name ?: "?"
            return buildString {
                append(DocumentationMarkup.DEFINITION_START)
                append("parameter <b>$${escapeHtml(target.name ?: "")}</b> of <code>${escapeHtml(funcName)}</code>")
                append(DocumentationMarkup.DEFINITION_END)
            }
        }

        return null
    }

    private fun renderBuiltinDoc(spec: JsltBuiltinFunctions.BuiltinFunctionSpec): String = buildString {
        append(DocumentationMarkup.DEFINITION_START)
        append("<code>${escapeHtml(spec.signature)}</code>")
        append(DocumentationMarkup.DEFINITION_END)
        append(DocumentationMarkup.CONTENT_START)
        append("<p>${escapeHtml(spec.description)}</p>")
        if (spec.example != null) {
            append("<pre><code>${escapeHtml(spec.example)}</code></pre>")
        }
        append(DocumentationMarkup.CONTENT_END)
        append(DocumentationMarkup.SECTIONS_START)
        append(DocumentationMarkup.SECTION_HEADER_START)
        append("Category:")
        append(DocumentationMarkup.SECTION_SEPARATOR)
        append("<p>${escapeHtml(spec.category)} (built-in)</p>")
        append(DocumentationMarkup.SECTION_END)
        append(DocumentationMarkup.SECTIONS_END)
    }

    private fun renderUserFunctionDoc(funcDecl: JsltFunctionDecl): String {
        val params = funcDecl.functionDeclParamList?.functionDeclParamDeclList
            ?.joinToString(", ") { it.name ?: "" } ?: ""
        val comment = extractPrecedingComments(funcDecl)
        return buildString {
            append(DocumentationMarkup.DEFINITION_START)
            append("<code>def ${escapeHtml(funcDecl.name ?: "")}($params)</code>")
            append(DocumentationMarkup.DEFINITION_END)
            if (comment.isNotEmpty()) {
                append(DocumentationMarkup.CONTENT_START)
                append("<p>${escapeHtml(comment).replace("\n", "<br/>")}</p>")
                append(DocumentationMarkup.CONTENT_END)
            }
            append(DocumentationMarkup.SECTIONS_START)
            append(DocumentationMarkup.SECTION_HEADER_START)
            append("Defined in:")
            append(DocumentationMarkup.SECTION_SEPARATOR)
            append("<p>${escapeHtml(funcDecl.containingFile.name)}</p>")
            append(DocumentationMarkup.SECTION_END)
            append(DocumentationMarkup.SECTIONS_END)
        }
    }

    private fun renderLetVariableDoc(letAssign: JsltLetAssignment): String {
        val exprPreview = letAssign.expr?.text?.take(120) ?: ""
        val comment = extractPrecedingComments(letAssign)
        return buildString {
            append(DocumentationMarkup.DEFINITION_START)
            append("<code>let ${escapeHtml(letAssign.name ?: "")} = ${escapeHtml(exprPreview)}</code>")
            append(DocumentationMarkup.DEFINITION_END)
            if (comment.isNotEmpty()) {
                append(DocumentationMarkup.CONTENT_START)
                append("<p>${escapeHtml(comment).replace("\n", "<br/>")}</p>")
                append(DocumentationMarkup.CONTENT_END)
            }
        }
    }

    private fun extractPrecedingComments(element: PsiElement): String {
        val lines = mutableListOf<String>()
        var prev = element.prevSibling
        while (prev is PsiComment || prev is PsiWhiteSpace) {
            if (prev is PsiComment) {
                lines.add(prev.text.removePrefix("//").trim())
            }
            prev = prev.prevSibling
        }
        return lines.reversed().joinToString("\n")
    }

    private fun escapeHtml(text: String): String =
        HtmlChunk.text(text).toString()
}
