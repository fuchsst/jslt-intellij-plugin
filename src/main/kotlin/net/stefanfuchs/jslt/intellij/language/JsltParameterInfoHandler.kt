package net.stefanfuchs.jslt.intellij.language

import com.intellij.lang.parameterInfo.CreateParameterInfoContext
import com.intellij.lang.parameterInfo.ParameterInfoHandler
import com.intellij.lang.parameterInfo.ParameterInfoUIContext
import com.intellij.lang.parameterInfo.ParameterInfoUtils
import com.intellij.lang.parameterInfo.UpdateParameterInfoContext
import com.intellij.psi.util.PsiTreeUtil
import net.stefanfuchs.jslt.intellij.language.psi.JsltFunctionCall
import net.stefanfuchs.jslt.intellij.language.psi.JsltFunctionDecl
import net.stefanfuchs.jslt.intellij.language.psi.JsltFunctionDeclNameDecl
import net.stefanfuchs.jslt.intellij.language.psi.JsltTypes

/**
 * Provides parameter info popups (Ctrl+P) inside JSLT function calls
 * for both built-in functions and user-defined / imported `def` functions.
 */
class JsltParameterInfoHandler : ParameterInfoHandler<JsltFunctionCall, Any> {

    override fun findElementForParameterInfo(context: CreateParameterInfoContext): JsltFunctionCall? {
        val element = context.file.findElementAt(context.offset) ?: return null
        val call = PsiTreeUtil.getParentOfType(element, JsltFunctionCall::class.java) ?: return null
        val items = resolveSignatureItems(call)
        if (items.isEmpty()) return null
        context.itemsToShow = items.toTypedArray()
        return call
    }

    override fun showParameterInfo(element: JsltFunctionCall, context: CreateParameterInfoContext) {
        context.showHint(element, element.textRange.startOffset, this)
    }

    override fun findElementForUpdatingParameterInfo(context: UpdateParameterInfoContext): JsltFunctionCall? {
        val element = context.file.findElementAt(context.offset) ?: return null
        return PsiTreeUtil.getParentOfType(element, JsltFunctionCall::class.java)
    }

    override fun updateParameterInfo(parameterOwner: JsltFunctionCall, context: UpdateParameterInfoContext) {
        val currentIndex = ParameterInfoUtils.getCurrentParameterIndex(
            parameterOwner.node,
            context.offset,
            JsltTypes.COMMA
        )
        context.setCurrentParameter(currentIndex)
    }

    override fun updateUI(p: Any?, context: ParameterInfoUIContext) {
        val params: List<String> = when (p) {
            is JsltBuiltinFunctions.BuiltinFunctionSpec -> p.params.map { it.display() }
            is JsltFunctionDecl -> p.functionDeclParamList?.functionDeclParamDeclList?.mapNotNull { it.name } ?: emptyList()
            else -> return
        }

        if (params.isEmpty()) {
            context.setupUIComponentPresentation("<no parameters>", -1, -1, false, false, false, context.defaultParameterColor)
            return
        }

        val currentParamIndex = context.currentParameterIndex
        val text = params.joinToString(", ")
        var highlightStart = -1
        var highlightEnd = -1
        if (currentParamIndex in params.indices) {
            var offset = 0
            for (i in params.indices) {
                val len = params[i].length
                if (i == currentParamIndex) {
                    highlightStart = offset
                    highlightEnd = offset + len
                    break
                }
                offset += len + 2 // ", "
            }
        }

        context.setupUIComponentPresentation(
            text,
            highlightStart,
            highlightEnd,
            false,
            false,
            false,
            context.defaultParameterColor
        )
    }

    private fun resolveSignatureItems(call: JsltFunctionCall): List<Any> {
        val funcName = call.functionName
        val resolved = funcName.reference.resolve()
        if (resolved is JsltFunctionDeclNameDecl) {
            val decl = resolved.parent as? JsltFunctionDecl
            if (decl != null) return listOf(decl)
        }
        val builtinSpec = JsltBuiltinFunctions.getSpec(funcName.name ?: "")
        return if (builtinSpec != null) listOf(builtinSpec) else emptyList()
    }
}
