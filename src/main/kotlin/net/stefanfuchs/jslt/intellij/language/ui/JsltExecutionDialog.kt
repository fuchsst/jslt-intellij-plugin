package net.stefanfuchs.jslt.intellij.language.ui

import com.intellij.json.JsonFileType
import com.intellij.openapi.project.Project
import com.intellij.openapi.ui.DialogWrapper
import com.intellij.openapi.vfs.VirtualFile
import com.intellij.ui.JBColor
import com.intellij.ui.LanguageTextField
import com.intellij.ui.components.JBScrollPane
import net.stefanfuchs.jslt.intellij.language.JsltLanguage
import net.stefanfuchs.jslt.intellij.language.execution.JsltRunner
import java.awt.BorderLayout
import java.awt.Dimension
import javax.swing.*

class JsltExecutionDialog(
    private val project: Project,
    private val jsltContent: String = "",
    private val jsonContent: String = "",
    private val jsltFile: VirtualFile? = null
) : DialogWrapper(project) {

    private val jsltEditor: LanguageTextField
    private val jsonInputEditor: LanguageTextField
    private val jsonOutputEditor: LanguageTextField
    private val executeButton: JButton
    private val statusLabel: JLabel

    init {
        title = "JSLT Transformation Executor"

        jsltEditor = LanguageTextField(JsltLanguage, project, jsltContent, false)
        jsonInputEditor = LanguageTextField(JsonFileType.INSTANCE.language, project, jsonContent, false)
        jsonOutputEditor = LanguageTextField(JsonFileType.INSTANCE.language, project, "", false).apply {
            isViewer = true
        }

        executeButton = JButton("Execute Transformation")
        executeButton.addActionListener { executeTransformation() }

        statusLabel = JLabel("Ready")

        init()
    }

    override fun createCenterPanel(): JComponent {
        val mainPanel = JPanel(BorderLayout(0, 6))
        mainPanel.preferredSize = Dimension(950, 620)

        val splitPane = JSplitPane(JSplitPane.HORIZONTAL_SPLIT).apply {
            resizeWeight = 0.5
        }

        val leftPanel = JPanel(BorderLayout(0, 4))
        val inputSplitPane = JSplitPane(JSplitPane.VERTICAL_SPLIT).apply {
            resizeWeight = 0.5
        }

        val jsltPanel = JPanel(BorderLayout(0, 4))
        jsltPanel.add(JLabel("JSLT Transformation:"), BorderLayout.NORTH)
        jsltEditor.preferredSize = Dimension(420, 260)
        jsltPanel.add(JBScrollPane(jsltEditor), BorderLayout.CENTER)

        val jsonInputPanel = JPanel(BorderLayout(0, 4))
        jsonInputPanel.add(JLabel("JSON Input:"), BorderLayout.NORTH)
        jsonInputEditor.preferredSize = Dimension(420, 260)
        jsonInputPanel.add(JBScrollPane(jsonInputEditor), BorderLayout.CENTER)

        inputSplitPane.topComponent = jsltPanel
        inputSplitPane.bottomComponent = jsonInputPanel

        leftPanel.add(inputSplitPane, BorderLayout.CENTER)
        leftPanel.add(executeButton, BorderLayout.SOUTH)

        val rightPanel = JPanel(BorderLayout(0, 4))
        rightPanel.add(JLabel("JSON Output:"), BorderLayout.NORTH)
        jsonOutputEditor.preferredSize = Dimension(420, 520)
        rightPanel.add(JBScrollPane(jsonOutputEditor), BorderLayout.CENTER)

        splitPane.leftComponent = leftPanel
        splitPane.rightComponent = rightPanel

        mainPanel.add(splitPane, BorderLayout.CENTER)
        mainPanel.add(statusLabel, BorderLayout.SOUTH)

        return mainPanel
    }

    private fun executeTransformation() {
        when (val result = JsltRunner.execute(jsltEditor.text, jsonInputEditor.text, jsltFile)) {
            is JsltRunner.ExecutionResult.Success -> {
                jsonOutputEditor.text = result.formattedJson
                statusLabel.foreground = JBColor.foreground()
                statusLabel.text = "Transformation succeeded in ${result.elapsedMs} ms"
            }
            is JsltRunner.ExecutionResult.Failure -> {
                statusLabel.foreground = JBColor.RED
                statusLabel.text = "${result.errorType}: ${result.message}"
                jsonOutputEditor.text = """
                    {
                      "error": "${result.errorType}",
                      "message": "${result.message.replace("\"", "\\\"")}"
                    }
                """.trimIndent()
            }
        }
    }

    override fun createActions() = arrayOf(okAction)
}
