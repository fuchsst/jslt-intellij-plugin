package net.stefanfuchs.jslt.intellij.language

/**
 * Documentation for JSLT built-in functions based on official documentation:
 * https://github.com/schibsted/jslt/blob/master/functions.md
 *
 * Delegates to [JsltBuiltinFunctions] as the single source of truth.
 */
object JsltBuiltinFunctionDocumentation {

    fun getDocumentation(functionName: String): String? {
        val spec = JsltBuiltinFunctions.getSpec(functionName) ?: return null
        return "${spec.signature}\n${spec.description}"
    }

    fun getShortDescription(functionName: String): String {
        return JsltBuiltinFunctions.getSpec(functionName)?.description ?: ""
    }

    fun getAllFunctionNames(): Set<String> {
        return JsltBuiltinFunctions.getAllFunctionNames()
    }
}
