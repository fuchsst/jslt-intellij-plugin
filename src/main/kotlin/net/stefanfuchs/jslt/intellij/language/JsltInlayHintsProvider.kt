@file:Suppress("UnstableApiUsage")

package net.stefanfuchs.jslt.intellij.language

import com.intellij.codeInsight.hints.*
import com.intellij.openapi.editor.Editor
import com.intellij.psi.PsiElement
import com.intellij.psi.PsiFile
import net.stefanfuchs.jslt.intellij.language.psi.JsltFunctionCall
import net.stefanfuchs.jslt.intellij.language.psi.JsltFunctionDecl
import net.stefanfuchs.jslt.intellij.language.psi.JsltFunctionDeclNameDecl
import javax.swing.JComponent
import javax.swing.JPanel

/**
 * Displays parameter name inlay hints at JSLT function call sites.
 */
class JsltInlayHintsProvider : InlayHintsProvider<NoSettings> {

    override val key: SettingsKey<NoSettings> = SettingsKey("jslt.parameter.hints")
    override val name: String = "Parameter names"
    override val previewText: String = """
        def greet(name, greeting)
          ${'$'}greeting + ", " + ${'$'}name

        {
          "msg": greet("World", "Hello"),
          "parts": split("a,b,c", ",")
        }
    """.trimIndent()

    override fun createSettings(): NoSettings = NoSettings()

    override fun createConfigurable(settings: NoSettings): ImmediateConfigurable = object : ImmediateConfigurable {
        override fun createComponent(listener: ChangeListener): JComponent = JPanel()
    }

    override fun getCollectorFor(
        file: PsiFile,
        editor: Editor,
        settings: NoSettings,
        sink: InlayHintsSink
    ): InlayHintsCollector {
        return object : FactoryInlayHintsCollector(editor) {
            override fun collect(element: PsiElement, editor: Editor, sink: InlayHintsSink): Boolean {
                if (element !is JsltFunctionCall) return true

                val args = element.exprList
                if (args.isEmpty()) return true

                val paramNames = resolveParamNames(element) ?: return true
                args.forEachIndexed { index, argExpr ->
                    val paramName = paramNames.getOrNull(index) ?: return@forEachIndexed
                    // Skip redundant hints when argument is already $paramName
                    if (argExpr.text == "$$paramName") return@forEachIndexed
                    val presentation = factory.roundWithBackground(factory.smallText("$paramName:"))
                    sink.addInlineElement(argExpr.textRange.startOffset, false, presentation, false)
                }
                return true
            }
        }
    }

    private fun resolveParamNames(call: JsltFunctionCall): List<String>? {
        val funcName = call.functionName
        val resolved = funcName.reference.resolve()
        if (resolved is JsltFunctionDeclNameDecl) {
            val decl = resolved.parent as? JsltFunctionDecl ?: return null
            return decl.functionDeclParamList?.functionDeclParamDeclList?.mapNotNull { it.name }
        }
        val spec = JsltBuiltinFunctions.getSpec(funcName.name ?: "") ?: return null
        return spec.params.map { it.name }
    }
}
