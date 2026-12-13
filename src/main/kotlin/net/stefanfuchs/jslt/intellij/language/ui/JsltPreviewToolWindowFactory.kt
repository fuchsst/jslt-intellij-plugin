package net.stefanfuchs.jslt.intellij.language.ui

import com.intellij.icons.AllIcons
import com.intellij.json.JsonFileType
import com.intellij.openapi.Disposable
import com.intellij.openapi.application.ApplicationManager
import com.intellij.openapi.editor.EditorFactory
import com.intellij.openapi.editor.event.DocumentEvent
import com.intellij.openapi.editor.event.DocumentListener
import com.intellij.openapi.fileChooser.FileChooserDescriptorFactory
import com.intellij.openapi.ui.TextBrowseFolderListener
import com.intellij.openapi.fileEditor.FileDocumentManager
import com.intellij.openapi.fileEditor.FileEditorManager
import com.intellij.openapi.fileEditor.FileEditorManagerEvent
import com.intellij.openapi.fileEditor.FileEditorManagerListener
import com.intellij.openapi.project.DumbAware
import com.intellij.openapi.project.Project
import com.intellij.openapi.ui.TextFieldWithBrowseButton
import com.intellij.openapi.vfs.LocalFileSystem
import com.intellij.openapi.vfs.VirtualFile
import com.intellij.openapi.wm.ToolWindow
import com.intellij.openapi.wm.ToolWindowFactory
import com.intellij.ui.JBColor
import com.intellij.ui.LanguageTextField
import com.intellij.ui.components.JBCheckBox
import com.intellij.ui.components.JBLabel
import com.intellij.ui.components.JBScrollPane
import com.intellij.ui.content.ContentFactory
import com.intellij.util.Alarm
import net.stefanfuchs.jslt.intellij.language.JsltFileType
import net.stefanfuchs.jslt.intellij.language.execution.JsltExecutionSettings
import net.stefanfuchs.jslt.intellij.language.execution.JsltRunner
import java.awt.BorderLayout
import java.awt.FlowLayout
import java.nio.charset.StandardCharsets
import javax.swing.JButton
import javax.swing.JPanel
import javax.swing.JSplitPane

/**
 * Dockable Tool Window providing a live split-view JSLT transformation preview.
 * Pairs each .jslt file with a sample .json file (persisted per project) and
 * auto-updates output on edits.
 */
class JsltPreviewToolWindowFactory : ToolWindowFactory, DumbAware {

    override fun createToolWindowContent(project: Project, toolWindow: ToolWindow) {
        val panel = JsltPreviewPanel(project, toolWindow.disposable)
        val content = ContentFactory.getInstance().createContent(panel, "", false)
        toolWindow.contentManager.addContent(content)
    }
}

class JsltPreviewPanel(
    private val project: Project,
    parentDisposable: Disposable
) : JPanel(BorderLayout(0, 6)), Disposable {

    private val settings = JsltExecutionSettings.getInstance(project)
    private val alarm = Alarm(Alarm.ThreadToUse.SWING_THREAD, this)

    private val jsonPathField = TextFieldWithBrowseButton()
    private val autoRunCheckBox = JBCheckBox("Auto-run", settings.autoRunPreview)
    private val runButton = JButton("Run", AllIcons.Actions.Execute)
    private val statusLabel = JBLabel("Open a .jslt file to preview")

    private val jsonInputEditor = LanguageTextField(JsonFileType.INSTANCE.language, project, "{}", false)
    private val jsonOutputEditor = LanguageTextField(JsonFileType.INSTANCE.language, project, "", false).apply {
        isViewer = true
    }

    private var currentJsltFile: VirtualFile? = null

    init {
        com.intellij.openapi.util.Disposer.register(parentDisposable, this)

        val jsonDescriptor = FileChooserDescriptorFactory.createSingleFileDescriptor(JsonFileType.INSTANCE)
            .withTitle("Select Sample JSON Input")
            .withDescription("Choose a JSON file to pair with the active JSLT file")
        jsonPathField.addBrowseFolderListener(object : TextBrowseFolderListener(jsonDescriptor, project) {
            override fun onFileChosen(chosenFile: VirtualFile) {
                super.onFileChosen(chosenFile)
                loadJsonFile(chosenFile)
                currentJsltFile?.let { jsltVf ->
                    settings.setPairedJsonPath(jsltVf.path, chosenFile.path)
                }
                scheduleRun()
            }
        })

        autoRunCheckBox.addActionListener {
            settings.autoRunPreview = autoRunCheckBox.isSelected
            if (autoRunCheckBox.isSelected) scheduleRun()
        }

        runButton.addActionListener { runNow() }

        val topBar = JPanel(BorderLayout(6, 4))
        val controlsRow = JPanel(FlowLayout(FlowLayout.LEFT, 6, 2)).apply {
            add(JBLabel("JSON:"))
            add(runButton)
            add(autoRunCheckBox)
        }
        topBar.add(jsonPathField, BorderLayout.CENTER)
        topBar.add(controlsRow, BorderLayout.EAST)

        val inputPanel = JPanel(BorderLayout(0, 4)).apply {
            add(JBLabel("JSON Input:"), BorderLayout.NORTH)
            add(JBScrollPane(jsonInputEditor), BorderLayout.CENTER)
        }
        val outputPanel = JPanel(BorderLayout(0, 4)).apply {
            add(JBLabel("JSON Output:"), BorderLayout.NORTH)
            add(JBScrollPane(jsonOutputEditor), BorderLayout.CENTER)
        }

        val splitPane = JSplitPane(JSplitPane.VERTICAL_SPLIT, inputPanel, outputPanel).apply {
            resizeWeight = 0.45
        }

        add(topBar, BorderLayout.NORTH)
        add(splitPane, BorderLayout.CENTER)
        add(statusLabel, BorderLayout.SOUTH)

        // Listen for active editor changes
        project.messageBus.connect(this).subscribe(
            FileEditorManagerListener.FILE_EDITOR_MANAGER,
            object : FileEditorManagerListener {
                override fun selectionChanged(event: FileEditorManagerEvent) {
                    val file = event.newFile
                    if (file != null && file.fileType == JsltFileType.INSTANCE) {
                        onJsltFileSelected(file)
                    }
                }
            }
        )

        // Listen for edits in any open document (debounced)
        EditorFactory.getInstance().eventMulticaster.addDocumentListener(
            object : DocumentListener {
                override fun documentChanged(event: DocumentEvent) {
                    if (!settings.autoRunPreview) return
                    val activeFile = currentJsltFile ?: return
                    val docFile = FileDocumentManager.getInstance().getFile(event.document)
                    if (docFile == activeFile || event.document == jsonInputEditor.document) {
                        scheduleRun()
                    }
                }
            },
            this
        )

        // Initialize with currently selected file if it's JSLT
        FileEditorManager.getInstance(project).selectedFiles
            .firstOrNull { it.fileType == JsltFileType.INSTANCE }
            ?.let { onJsltFileSelected(it) }
    }

    fun onJsltFileSelected(jsltFile: VirtualFile) {
        currentJsltFile = jsltFile
        val pairedPath = settings.getPairedJsonPath(jsltFile.path)
        if (!pairedPath.isNullOrBlank()) {
            jsonPathField.text = pairedPath
            LocalFileSystem.getInstance().findFileByPath(pairedPath)?.let { loadJsonFile(it) }
        } else {
            jsonPathField.text = ""
        }
        if (settings.autoRunPreview) {
            scheduleRun()
        }
    }

    private fun loadJsonFile(vf: VirtualFile) {
        try {
            val content = String(vf.contentsToByteArray(), StandardCharsets.UTF_8)
            jsonInputEditor.text = content
        } catch (_: Exception) {
            // Keep existing inline text if file read fails
        }
    }

    private fun scheduleRun() {
        alarm.cancelAllRequests()
        alarm.addRequest({ runNow() }, 300)
    }

    fun runNow() {
        val jsltFile = currentJsltFile ?: return
        val jsltDoc = FileDocumentManager.getInstance().getDocument(jsltFile)
        val jsltText = jsltDoc?.text ?: String(jsltFile.contentsToByteArray(), StandardCharsets.UTF_8)
        val jsonText = jsonInputEditor.text

        ApplicationManager.getApplication().executeOnPooledThread {
            val result = JsltRunner.execute(jsltText, jsonText, jsltFile)
            ApplicationManager.getApplication().invokeLater {
                if (project.isDisposed) return@invokeLater
                when (result) {
                    is JsltRunner.ExecutionResult.Success -> {
                        jsonOutputEditor.text = result.formattedJson
                        statusLabel.foreground = JBColor.foreground()
                        statusLabel.text = "${jsltFile.name} — OK (${result.elapsedMs} ms)"
                    }
                    is JsltRunner.ExecutionResult.Failure -> {
                        statusLabel.foreground = JBColor.RED
                        statusLabel.text = "${result.errorType}: ${result.message}"
                    }
                }
            }
        }
    }

    override fun dispose() {
        alarm.cancelAllRequests()
    }
}
