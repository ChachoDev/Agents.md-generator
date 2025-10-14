package canada.victor.agentsgenerator

import canada.victor.agentsgenerator.PromptBuilder.Keys
import com.intellij.openapi.project.Project
import com.intellij.openapi.ui.Messages
import com.intellij.openapi.wm.ToolWindowFactory
import com.intellij.ui.JBColor
import com.intellij.ui.components.JBLabel
import com.intellij.ui.components.JBPasswordField
import com.intellij.ui.components.JBTextArea
import com.intellij.ui.components.JBTextField
import com.intellij.ui.components.panels.VerticalLayout
import com.intellij.ui.content.ContentFactory
import com.intellij.util.ui.FormBuilder
import com.intellij.util.ui.JBUI
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.awt.BorderLayout
import java.awt.Color
import java.awt.GridLayout
import javax.swing.*
import javax.swing.event.DocumentEvent
import javax.swing.event.DocumentListener

class AgentsGeneratorToolWindow : ToolWindowFactory {

    override fun createToolWindowContent(
        project: Project,
        toolWindow: com.intellij.openapi.wm.ToolWindow
    ) {
        val mainPanel = JPanel(BorderLayout(0, 12)).apply {
            border = JBUI.Borders.empty(20)
            background = JBColor(Color(250, 250, 250), Color(45, 45, 45))
        }

        val titleLabel = JBLabel("🐔🐔 AGENTS.md Generator").apply {
            font = JBUI.Fonts.label(20f)
            foreground = JBColor(Color(40, 40, 40), Color(255, 255, 255))
            horizontalAlignment = SwingConstants.CENTER
        }

        val limitedTextField = { limit: Int ->
            JBTextField().apply {
                document.addDocumentListener(object : DocumentListener {
                    private fun enforceLimit() {
                        if (text.length > limit) text = text.take(limit)
                    }
                    override fun insertUpdate(e: DocumentEvent?) = enforceLimit()
                    override fun removeUpdate(e: DocumentEvent?) {}
                    override fun changedUpdate(e: DocumentEvent?) {}
                })
            }
        }
        val fieldDefinitions = mapOf(
            Keys.UI_TYPE to "UI Type (XML, Compose)",
            Keys.PRESENTATION_PATTERN to "Presentation Pattern (MVP, MVI, MVVM, MVC)",
            Keys.DI_LIBRARY to "DI Library (Hilt, Koin, Dagger, Kodein)",
            Keys.TEST_LIBRARY to "Test Library (Mockito, MockK, Truth, Kotest)",
            Keys.GRADLE_TYPE to "Gradle Type (Groovy DSL, Kotlin DSL)",
            Keys.DATA_ARCHITECTURE to "Data Architecture (Clean, Hexagonal, Repository)",
            Keys.NAVIGATION_LIBRARY to "Navigation Library (Jetpack Navigation, Compose)",
            Keys.STATE_MANAGEMENT to "State Management (ViewModel, LiveData, StateFlow)"
        )
        val textFields = fieldDefinitions.keys.associateWith { limitedTextField(50) }
        val additionalInfoField = JBTextArea().apply { lineWrap = true; wrapStyleWord = true }
        val additionalInfoScrollPane = JScrollPane(additionalInfoField).apply {
            preferredSize = JBUI.size(-1, 50)
        }
        val aiOptions = arrayOf("Groq", "Gemini", "No AI")
        val aiSelect = JComboBox(aiOptions).apply { selectedItem = "Groq" }
        val apiKeyField = JBPasswordField()
        val apiKeyLabel = JBLabel("API Key")

        fun updateApiKeyVisibility() {
            val selected = aiSelect.selectedItem.toString()
            apiKeyLabel.text = if (selected != "No AI") "$selected API Key" else ""
            apiKeyLabel.isVisible = selected != "No AI"
            apiKeyField.isVisible = selected != "No AI"
        }
        aiSelect.addActionListener { updateApiKeyVisibility() }

        val formBuilderPanel = FormBuilder.createFormBuilder().apply {
            fieldDefinitions.forEach { (key, label) ->
                addLabeledComponent(JBLabel(label), textFields[key]!!)
            }
            addLabeledComponent(JBLabel("Additional Information"), additionalInfoScrollPane)
            addLabeledComponent(JBLabel("Select AI"), aiSelect)
            addLabeledComponent(apiKeyLabel, apiKeyField)
        }.panel
        updateApiKeyVisibility()

        val topStaticPanel = JPanel(VerticalLayout(12))
        topStaticPanel.add(titleLabel)
        topStaticPanel.add(formBuilderPanel)
        mainPanel.add(topStaticPanel, BorderLayout.NORTH)

        val logArea = JTextArea().apply {
            isEditable = false
            lineWrap = true
            wrapStyleWord = true
        }
        val logScrollPane = JScrollPane(logArea).apply {
            preferredSize = JBUI.size(-1, 200)
        }

        val progressBar = JProgressBar().apply {
            isIndeterminate = false
            isVisible = false
            foreground = JBColor(Color(0x007AFF), Color(0x007AFF))
        }
        val buttonPanel = JPanel(GridLayout(1, 2, 8, 0))
        val clearLogsButton = JButton("Clear Logs")
        val generateButton = JButton("✨ Generate AGENTS.md")
        buttonPanel.add(clearLogsButton)
        buttonPanel.add(generateButton)
        val bottomControlsPanel = JPanel(VerticalLayout(8)).apply {
            add(progressBar)
            add(buttonPanel)
            minimumSize = JBUI.size(0, 60)
        }

        val resizableArea = JSplitPane(JSplitPane.VERTICAL_SPLIT, logScrollPane, bottomControlsPanel).apply {
            resizeWeight = 1.0
            isContinuousLayout = true
            border = null
        }
        mainPanel.add(resizableArea, BorderLayout.CENTER)

        clearLogsButton.addActionListener { logArea.text = "" }
        generateButton.addActionListener {
            logArea.text = ""
            val answers = textFields.mapValues { it.value.text.trim() } +
                    (Keys.ADDITIONAL_INFO to additionalInfoField.text.trim())
            val apiKey = apiKeyField.password.joinToString("")
            val aiChoice = aiSelect.selectedItem.toString()
            val technology = "Android"
            if (aiChoice != "No AI" && (answers.any { it.key != Keys.ADDITIONAL_INFO && it.value.isEmpty() } || apiKey.isEmpty())) {
                Messages.showWarningDialog(project, "Please fill all fields and API Key.", "Incomplete Fields")
                return@addActionListener
            }
            generateButton.isEnabled = false
            progressBar.isVisible = true
            progressBar.isIndeterminate = true
            CoroutineScope(Dispatchers.IO).launch {
                try {
                    val mdContent = when (aiChoice) {
                        "Groq" -> GroqService.generateAgentsMd(project, answers, apiKey, technology) { log -> SwingUtilities.invokeLater { logArea.append("$log\n") } }
                        "Gemini" -> GeminiService.generateAgentsMd(project, answers, apiKey, technology) { log -> SwingUtilities.invokeLater { logArea.append("$log\n") } }
                        else -> AutomaticService.generateAgentsMd(project, answers, technology)
                    }
                    withContext(Dispatchers.Main) {
                        val save = Messages.showYesNoDialog(project, "Save AGENTS.md?", "Confirm Save", null)
                        if (save == Messages.YES) {
                            val file = java.io.File(project.basePath, "AGENTS.md")
                            file.writeText(mdContent)
                            Messages.showInfoMessage(project, "✅ AGENTS.md saved successfully.", "Success")
                        }
                    }
                } catch (e: Exception) {
                    withContext(Dispatchers.Main) {
                        logArea.append("❌ Error: ${e.message}\n")
                        Messages.showErrorDialog(project, "Error: ${e.message}", "Error")
                    }
                } finally {
                    withContext(Dispatchers.Main) {
                        progressBar.isVisible = false
                        progressBar.isIndeterminate = false
                        generateButton.isEnabled = true
                    }
                }
            }
        }
        val scrollablePanel = JScrollPane(mainPanel)
        val content = ContentFactory.getInstance().createContent(scrollablePanel, "", false)
        toolWindow.contentManager.addContent(content)
    }
}