package net.stefanfuchs.jslt.intellij.language.execution

import com.intellij.execution.ExecutionException
import com.intellij.execution.Executor
import com.intellij.execution.configurations.*
import com.intellij.execution.filters.TextConsoleBuilderFactory
import com.intellij.execution.process.ProcessHandler
import com.intellij.execution.process.ProcessOutputTypes
import com.intellij.execution.runners.ExecutionEnvironment
import com.intellij.execution.ui.ConsoleView
import com.intellij.execution.ui.ConsoleViewContentType
import com.intellij.icons.AllIcons
import com.intellij.json.JsonFileType
import com.intellij.openapi.fileChooser.FileChooserDescriptorFactory
import com.intellij.openapi.ui.TextBrowseFolderListener
import com.intellij.openapi.options.SettingsEditor
import com.intellij.openapi.project.Project
import com.intellij.openapi.ui.TextFieldWithBrowseButton
import com.intellij.openapi.vfs.LocalFileSystem
import com.intellij.util.ui.FormBuilder
import net.stefanfuchs.jslt.intellij.language.JsltFileType
import java.io.OutputStream
import java.nio.charset.StandardCharsets
import javax.swing.Icon
import javax.swing.JComponent

class JsltConfigurationType : ConfigurationTypeBase(
    "JsltRunConfiguration",
    "JSLT Transformation",
    "Run a JSLT transformation against a JSON input file",
    AllIcons.Actions.Execute
) {
    init {
        addFactory(JsltConfigurationFactory(this))
    }

    override fun getIcon(): Icon = AllIcons.Actions.Execute
}

class JsltConfigurationFactory(type: ConfigurationType) : ConfigurationFactory(type) {
    override fun getId(): String = "JsltConfigurationFactory"

    override fun createTemplateConfiguration(project: Project): RunConfiguration =
        JsltRunConfiguration(project, this, "JSLT")

    override fun getOptionsClass(): Class<out RunConfigurationOptions> =
        JsltRunConfigurationOptions::class.java
}

class JsltRunConfigurationOptions : RunConfigurationOptions() {
    var jsltFilePath: String? by string("")
    var jsonFilePath: String? by string("")
}

class JsltRunConfiguration(
    project: Project,
    factory: ConfigurationFactory,
    name: String
) : RunConfigurationBase<JsltRunConfigurationOptions>(project, factory, name) {

    override fun getOptions(): JsltRunConfigurationOptions =
        super.getOptions() as JsltRunConfigurationOptions

    var jsltFilePath: String
        get() = options.jsltFilePath.orEmpty()
        set(value) { options.jsltFilePath = value }

    var jsonFilePath: String
        get() = options.jsonFilePath.orEmpty()
        set(value) { options.jsonFilePath = value }

    override fun getConfigurationEditor(): SettingsEditor<out RunConfiguration> =
        JsltSettingsEditor(project)

    @Throws(RuntimeConfigurationException::class)
    override fun checkConfiguration() {
        if (jsltFilePath.isBlank()) {
            throw RuntimeConfigurationError("JSLT file path must not be empty")
        }
        if (jsonFilePath.isBlank()) {
            throw RuntimeConfigurationError("JSON input file path must not be empty")
        }
    }

    @Throws(ExecutionException::class)
    override fun getState(executor: Executor, environment: ExecutionEnvironment): RunProfileState {
        return object : RunProfileState {
            override fun execute(executor: Executor, runner: com.intellij.execution.runners.ProgramRunner<*>): com.intellij.execution.ExecutionResult {
                val console: ConsoleView = TextConsoleBuilderFactory.getInstance().createBuilder(project).console
                val processHandler = object : ProcessHandler() {
                    override fun destroyProcessImpl() { notifyProcessTerminated(0) }
                    override fun detachProcessImpl() { notifyProcessDetached() }
                    override fun detachIsDefault(): Boolean = false
                    override fun getProcessInput(): OutputStream? = null
                    override fun startNotify() {
                        super.startNotify()
                        val jsltVf = LocalFileSystem.getInstance().findFileByPath(jsltFilePath)
                        val jsonVf = LocalFileSystem.getInstance().findFileByPath(jsonFilePath)
                        if (jsltVf == null || jsonVf == null) {
                            console.print("Error: Could not find JSLT or JSON file.\n", ConsoleViewContentType.ERROR_OUTPUT)
                            notifyProcessTerminated(1)
                            return
                        }
                        val jsltText = String(jsltVf.contentsToByteArray(), StandardCharsets.UTF_8)
                        val jsonText = String(jsonVf.contentsToByteArray(), StandardCharsets.UTF_8)
                        when (val res = JsltRunner.execute(jsltText, jsonText, jsltVf)) {
                            is JsltRunner.ExecutionResult.Success -> {
                                console.print(res.formattedJson + "\n", ConsoleViewContentType.NORMAL_OUTPUT)
                                notifyProcessTerminated(0)
                            }
                            is JsltRunner.ExecutionResult.Failure -> {
                                console.print("${res.errorType}: ${res.message}\n", ConsoleViewContentType.ERROR_OUTPUT)
                                notifyProcessTerminated(1)
                            }
                        }
                    }
                }
                console.attachToProcess(processHandler)
                return com.intellij.execution.DefaultExecutionResult(console, processHandler)
            }
        }
    }
}

class JsltSettingsEditor(private val project: Project) : SettingsEditor<JsltRunConfiguration>() {

    private val jsltField = TextFieldWithBrowseButton()
    private val jsonField = TextFieldWithBrowseButton()

    init {
        jsltField.addBrowseFolderListener(
            TextBrowseFolderListener(
                FileChooserDescriptorFactory.createSingleFileDescriptor(JsltFileType.INSTANCE)
                    .withTitle("Select JSLT File"),
                project
            )
        )
        jsonField.addBrowseFolderListener(
            TextBrowseFolderListener(
                FileChooserDescriptorFactory.createSingleFileDescriptor(JsonFileType.INSTANCE)
                    .withTitle("Select JSON Input File"),
                project
            )
        )
    }

    override fun resetEditorFrom(s: JsltRunConfiguration) {
        jsltField.text = s.jsltFilePath
        jsonField.text = s.jsonFilePath
    }

    override fun applyEditorTo(s: JsltRunConfiguration) {
        s.jsltFilePath = jsltField.text
        s.jsonFilePath = jsonField.text
    }

    override fun createEditor(): JComponent = FormBuilder.createFormBuilder()
        .addLabeledComponent("JSLT file:", jsltField)
        .addLabeledComponent("JSON input file:", jsonField)
        .panel
}
