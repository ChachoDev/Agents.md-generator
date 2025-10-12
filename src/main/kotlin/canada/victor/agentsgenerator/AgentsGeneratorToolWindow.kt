package canada.victor.agentsgenerator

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
import java.awt.Color
import java.awt.GridLayout
import javax.swing.JButton
import javax.swing.JComboBox
import javax.swing.JPanel
import javax.swing.JProgressBar
import javax.swing.JScrollPane
import javax.swing.JTextArea
import javax.swing.SwingConstants
import javax.swing.SwingUtilities
import javax.swing.event.DocumentEvent
import javax.swing.event.DocumentListener

class AgentsGeneratorToolWindow : ToolWindowFactory {

    override fun createToolWindowContent(
        project: Project,
        toolWindow: com.intellij.openapi.wm.ToolWindow
    ) {

        val mainPanel = JPanel(VerticalLayout(12)).apply {
            border = JBUI.Borders.empty(20)
            background = JBColor(Color(250, 250, 250), Color(45, 45, 45))
        }

        val titleLabel = JBLabel("🐔🐔 AGENTS.md Generator").apply {
            font = JBUI.Fonts.label(20f)
            foreground = JBColor(Color(40, 40, 40), Color(255, 255, 255))
            horizontalAlignment = SwingConstants.CENTER
        }
        mainPanel.add(titleLabel)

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

        val fields = mapOf(
            "UI Type (XML Compose)" to limitedTextField(50),
            "Presentation Pattern (MVP MVI MVVM MVC)" to limitedTextField(50),
            "DI Library (Hilt Koin Dagger Kodein)" to limitedTextField(50),
            "Test Library (Mockito MockK Truth Kotest Robolectric)" to limitedTextField(50),
            "Gradle Type (Groovy DSL Kotlin DSL)" to limitedTextField(50),
            "Data Architecture (Clean Architecture Hexagonal Architecture Repository Pattern)" to limitedTextField(
                50
            ),
            "Navigation Library (Jetpack Navigation Component Navigation Compose)" to limitedTextField(
                50
            ),
            "State Management (Jetpack ViewModel LiveData StateFlow ReKotlin)" to limitedTextField(
                50
            )
        )

        val additionalInfoField = JBTextArea().apply {
            lineWrap = true
            wrapStyleWord = true
            document.addDocumentListener(object : DocumentListener {
                private fun enforceLimit() {
                    if (text.length > 500) text = text.take(500)
                }

                override fun insertUpdate(e: DocumentEvent?) = enforceLimit()
                override fun removeUpdate(e: DocumentEvent?) {}
                override fun changedUpdate(e: DocumentEvent?) {}
            })
        }

        val aiOptions = arrayOf("Groq", "Gemini", "No AI")
        val aiSelect = JComboBox(aiOptions).apply { selectedItem = "Groq" }

        val apiKeyField = JBPasswordField()
        val apiKeyLabel = JBLabel("API Key")

        fun updateApiKeyVisibility() {
            when (aiSelect.selectedItem.toString()) {
                "Groq" -> {
                    apiKeyLabel.text = "Groq API Key"
                    apiKeyLabel.isVisible = true
                    apiKeyField.isVisible = true
                }

                "Gemini" -> {
                    apiKeyLabel.text = "Gemini API Key"
                    apiKeyLabel.isVisible = true
                    apiKeyField.isVisible = true
                }

                "No AI" -> {
                    apiKeyLabel.isVisible = false
                    apiKeyField.isVisible = false
                }
            }
        }

        aiSelect.addActionListener { updateApiKeyVisibility() }

        val formBuilderPanel = FormBuilder.createFormBuilder().apply {
            for ((label, field) in fields) addLabeledComponent(JBLabel(label), field)
            addLabeledComponent(JBLabel("Additional Information"), JScrollPane(additionalInfoField))
            addLabeledComponent(JBLabel("Select AI"), aiSelect)
            addLabeledComponent(apiKeyLabel, apiKeyField)
        }.panel

        mainPanel.add(formBuilderPanel)
        updateApiKeyVisibility()

        val logArea = JTextArea().apply {
            isEditable = false
            lineWrap = true
            wrapStyleWord = true
        }
        mainPanel.add(JScrollPane(logArea).apply { preferredSize = JBUI.size(600, 300) })

        val progressBar = JProgressBar().apply {
            isIndeterminate = false
            isVisible = false
            foreground = JBColor(Color(0x007AFF), Color(0x007AFF))
        }
        mainPanel.add(progressBar)

        val buttonPanel = JPanel(GridLayout(1, 2, 8, 0))
        val clearLogsButton = JButton("Clear Logs").apply {
            background = Color(0xAAAAAA)
            foreground = JBColor.WHITE
            isFocusPainted = false
        }
        val generateButton = JButton("✨ Generate AGENTS.md").apply {
            background = Color(0x007AFF)
            foreground = JBColor.WHITE
            isFocusPainted = false
        }
        buttonPanel.add(clearLogsButton)
        buttonPanel.add(generateButton)
        mainPanel.add(buttonPanel)

        clearLogsButton.addActionListener { logArea.text = "" }

        generateButton.addActionListener {
            logArea.text = ""
            val answers = fields.mapValues { it.value.text.trim() } +
                    ("Additional Information" to additionalInfoField.text.trim())
            val apiKey = apiKeyField.password.joinToString("")
            val aiChoice = aiSelect.selectedItem.toString()
            val technology = "Android"

            if (aiChoice != "No AI" &&
                (answers.filterKeys { it != "Additional Information" }.values.any { it.isEmpty() } || apiKey.isEmpty())
            ) {
                Messages.showWarningDialog(
                    project,
                    "Please fill all fields (except Additional Information) and API Key before generating.",
                    "Incomplete Fields"
                )
                return@addActionListener
            }

            generateButton.isEnabled = false
            progressBar.isVisible = true
            progressBar.isIndeterminate = true

            CoroutineScope(Dispatchers.IO).launch {
                try {
                    val mdContent = when (aiChoice) {
                        "Groq" -> GroqService.generateAgentsMd(
                            project,
                            answers,
                            apiKey,
                            technology,
                        ) { log ->
                            SwingUtilities.invokeLater { logArea.append("$log\n") }
                        }

                        "Gemini" -> GeminiService.generateAgentsMd(
                            project,
                            answers,
                            apiKey,
                            technology,
                        ) { log ->
                            SwingUtilities.invokeLater { logArea.append("$log\n") }
                        }

                        else -> AutomaticService.generateAgentsMd(
                            project,
                            answers,
                            apiKey,
                            technology,
                        )
                    }

                    withContext(Dispatchers.Main) {
                        val save = Messages.showYesNoDialog(
                            project,
                            "Do you want to save AGENTS.md with this content?",
                            "Confirm Save",
                            null
                        )
                        if (save == Messages.YES) {
                            val file = java.io.File(project.basePath, "AGENTS.md")
                            file.writeText(mdContent)
                            Messages.showInfoMessage(
                                project,
                                "✅ AGENTS.md saved successfully in the project root.",
                                "Success"
                            )
                        }
                        progressBar.isVisible = false
                        generateButton.isEnabled = true
                    }
                } catch (e: Exception) {
                    withContext(Dispatchers.Main) {
                        logArea.append("❌ Error: ${e.message}\n")
                        Messages.showErrorDialog(
                            project,
                            "Error generating AGENTS.md: ${e.message}",
                            "Error"
                        )
                        progressBar.isVisible = false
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
