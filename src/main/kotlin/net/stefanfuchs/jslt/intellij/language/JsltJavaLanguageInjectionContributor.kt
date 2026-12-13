package net.stefanfuchs.jslt.intellij.language

import com.intellij.lang.injection.general.Injection
import com.intellij.lang.injection.general.LanguageInjectionContributor
import com.intellij.lang.injection.general.SimpleInjection
import com.intellij.psi.PsiElement
import com.intellij.psi.PsiLiteralExpression

/**
 * Injects JSLT language support into Java string literals and text blocks
 * whose content starts with `// JSLT`.
 */
class JsltJavaLanguageInjectionContributor : LanguageInjectionContributor {

    override fun getInjection(context: PsiElement): Injection? {
        if (context !is PsiLiteralExpression) return null
        val value = context.value as? String ?: return null
        return if (value.trimStart().startsWith("// JSLT")) {
            SimpleInjection(JsltLanguage, "", "", null)
        } else {
            null
        }
    }
}
