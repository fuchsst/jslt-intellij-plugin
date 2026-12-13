package net.stefanfuchs.jslt.intellij.language

import com.intellij.codeInsight.template.TemplateActionContext
import com.intellij.codeInsight.template.TemplateContextType

class JsltTemplateContextType : TemplateContextType("JSLT") {
    override fun isInContext(templateActionContext: TemplateActionContext): Boolean {
        return templateActionContext.file.language.isKindOf(JsltLanguage)
    }
}
