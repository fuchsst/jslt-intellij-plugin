package net.stefanfuchs.jslt.intellij.language.execution

import com.intellij.openapi.components.PersistentStateComponent
import com.intellij.openapi.components.Service
import com.intellij.openapi.components.State
import com.intellij.openapi.components.Storage
import com.intellij.openapi.project.Project
import com.intellij.util.xmlb.XmlSerializerUtil

/**
 * Persists JSLT execution preferences per project, including the last paired
 * JSON input file for each JSLT file and the Live Preview auto-run setting.
 */
@Service(Service.Level.PROJECT)
@State(name = "JsltExecutionSettings", storages = [Storage("jsltSettings.xml")])
class JsltExecutionSettings : PersistentStateComponent<JsltExecutionSettings.State> {

    data class State(
        var pairedJsonByJslt: MutableMap<String, String> = mutableMapOf(),
        var autoRunPreview: Boolean = true
    )

    private var myState = State()

    override fun getState(): State = myState

    override fun loadState(state: State) {
        XmlSerializerUtil.copyBean(state, myState)
    }

    fun getPairedJsonPath(jsltPath: String): String? = myState.pairedJsonByJslt[jsltPath]

    fun setPairedJsonPath(jsltPath: String, jsonPath: String?) {
        if (jsonPath.isNullOrBlank()) {
            myState.pairedJsonByJslt.remove(jsltPath)
        } else {
            myState.pairedJsonByJslt[jsltPath] = jsonPath
        }
    }

    var autoRunPreview: Boolean
        get() = myState.autoRunPreview
        set(value) {
            myState.autoRunPreview = value
        }

    companion object {
        fun getInstance(project: Project): JsltExecutionSettings =
            project.getService(JsltExecutionSettings::class.java)
    }
}
