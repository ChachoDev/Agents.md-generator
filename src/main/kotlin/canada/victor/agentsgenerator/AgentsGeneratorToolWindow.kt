package canada.victor.agentsgenerator

import canada.victor.agentsgenerator.PromptBuilder.Keys
import com.intellij.openapi.project.Project
import com.intellij.openapi.ui.Messages
import com.intellij.openapi.wm.ToolWindowFactory
import com.intellij.ui.JBColor
import com.intellij.ui.components.*
import com.intellij.ui.components.panels.VerticalLayout
import com.intellij.ui.content.ContentFactory
import com.intellij.util.ui.FormBuilder
import com.intellij.util.ui.JBUI
import kotlinx.coroutines.*
import java.awt.*
import javax.swing.*
import javax.swing.event.DocumentEvent
import javax.swing.event.DocumentListener
import javax.swing.event.ChangeEvent
import javax.swing.event.ChangeListener

// Public API for Disposer cleanup.
import com.intellij.openapi.util.Disposer

/**
 * Main Tool Window factory for the Agents Generator plugin.
 * It sets up the tabbed interface for AGENTS.md generation, Commit generation, and Settings.
 */
class AgentsGeneratorToolWindow : ToolWindowFactory {

    override fun createToolWindowContent(
        project: Project,
        toolWindow: com.intellij.openapi.wm.ToolWindow
    ) {
        val tabbedPane = JTabbedPane()

        // -------------------------
        // 🔹 Tab 1: AGENTS.md Generator
        // -------------------------
        val mainPanel = JPanel(BorderLayout(0, 12)).apply {
            border = JBUI.Borders.empty(20)
            // Define colors for the panel background
            background = JBColor(Color(250, 250, 250), Color(45, 45, 45))
        }

        val titleLabel = JBLabel("🐔🐔 AGENTS.md Generator").apply {
            font = JBUI.Fonts.label(20f)
            foreground = JBColor(Color(40, 40, 40), Color(255, 255, 255))
            horizontalAlignment = SwingConstants.CENTER
        }

        // Utility function to create a text field with a character limit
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

        // Configuration fields for the AGENTS.md prompt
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

        // Read API keys from persistent storage
        val properties = com.intellij.ide.util.PropertiesComponent.getInstance(project)
        val geminiKey = properties.getValue("gemini_api_key") ?: ""
        val groqKey = properties.getValue("groq_api_key") ?: ""

        val apiKeyField = JBPasswordField().apply {
            isEditable = false
            background = JBColor.PanelBackground
        }
        val apiKeyLabel = JBLabel("API Key")

        // Function to update the visibility and content of the obfuscated API key field
        fun updateApiKeyField() {
            val selected = aiSelect.selectedItem.toString()
            val key = when (selected) {
                "Groq" -> groqKey
                "Gemini" -> geminiKey
                else -> ""
            }
            apiKeyLabel.text = if (selected != "No AI") "$selected API Key" else ""
            apiKeyField.isVisible = selected != "No AI"
            apiKeyLabel.isVisible = selected != "No AI"
            apiKeyField.text = if (key.isNotEmpty()) "*".repeat(key.length) else ""
        }

        aiSelect.addActionListener { updateApiKeyField() }
        updateApiKeyField()

        // Build the form layout
        val formBuilderPanel = FormBuilder.createFormBuilder().apply {
            fieldDefinitions.forEach { (key, label) ->
                addLabeledComponent(JBLabel(label), textFields[key]!!)
            }
            addLabeledComponent(JBLabel("Additional Information"), additionalInfoScrollPane)
            addLabeledComponent(JBLabel("Select AI"), aiSelect)
            addLabeledComponent(apiKeyLabel, apiKeyField)
        }.panel

        val topStaticPanel = JPanel(VerticalLayout(12)).apply {
            add(titleLabel)
            add(formBuilderPanel)
        }

        mainPanel.add(topStaticPanel, BorderLayout.NORTH)

        // Log area for displaying generation process output
        val logArea = JTextArea().apply {
            isEditable = false
            lineWrap = true
            wrapStyleWord = true
        }
        val logScrollPane = JScrollPane(logArea).apply {
            preferredSize = JBUI.size(-1, 200)
        }

        // Progress bar for visual feedback during generation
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

        // Split pane to allow resizing between log area and controls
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
            val aiChoice = aiSelect.selectedItem.toString()
            val apiKey = when (aiChoice) {
                "Groq" -> groqKey
                "Gemini" -> geminiKey
                else -> ""
            }
            val technology = "Android"

            // API Key validation
            if (aiChoice != "No AI" && apiKey.isEmpty()) {
                Messages.showErrorDialog(
                    project,
                    "⚠️ Please set the API Key in Preferences for $aiChoice before generating AGENTS.md.",
                    "Missing API Key"
                )
                return@addActionListener
            }

            // Field validation for AI generation
            if (aiChoice != "No AI" && answers.any { it.key != Keys.ADDITIONAL_INFO && it.value.isEmpty() }) {
                Messages.showWarningDialog(project, "Please fill all fields for AI generation.", "Incomplete Fields")
                return@addActionListener
            }

            generateButton.isEnabled = false
            progressBar.isVisible = true
            progressBar.isIndeterminate = true

            // Coroutine scope for running API calls asynchronously
            CoroutineScope(Dispatchers.IO).launch {
                try {
                    val mdContent = when (aiChoice) {
                        "Groq" -> GroqService.generateAgentsMd(project, answers, apiKey, technology) { log ->
                            SwingUtilities.invokeLater { logArea.append("$log\n") }
                        }
                        "Gemini" -> GeminiService.generateAgentsMd(project, answers, apiKey, technology) { log ->
                            SwingUtilities.invokeLater { logArea.append("$log\n") }
                        }
                        else -> AutomaticService.generateAgentsMd(project, answers, technology)
                    }

                    // Prompt user to save the content (relevant for No AI or if AI service handles saving internally)
                    withContext(Dispatchers.Main) {
                        if (aiChoice == "No AI") {
                            val save = Messages.showYesNoDialog(project, "Save AGENTS.md?", "Confirm Save", null)
                            if (save == Messages.YES) {
                                val file = java.io.File(project.basePath, "AGENTS.md")
                                file.writeText(mdContent)
                                Messages.showInfoMessage(project, "✅ AGENTS.md saved successfully.", "Success")
                            }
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

        // -------------------------
        // 🔹 Additional tabs setup
        // -------------------------
        val commitsToolWindow = CommitsGeneratorToolWindow(project)
        val commitsPanel = commitsToolWindow.getPanel()
        val settingsWindow = SettingsToolWindow(project)
        val settingsPanel = settingsWindow.getPanel()

        // Listener to automatically save settings when switching away from the Settings tab
        tabbedPane.addChangeListener(object : ChangeListener {
            var lastIndex = 0
            override fun stateChanged(e: ChangeEvent?) {
                val newIndex = tabbedPane.selectedIndex
                if (lastIndex == 2) {
                    // Index 2 is the Settings tab
                    settingsWindow.saveSettings()
                }
                lastIndex = newIndex
            }
        })

        // Ensure settings are saved and the commits job is disposed when the tool window itself is closed.
        Disposer.register(toolWindow.disposable) {
            settingsWindow.saveSettings()
            commitsToolWindow.dispose()
        }

        tabbedPane.addTab("AGENTS.md", JScrollPane(mainPanel))
        tabbedPane.addTab("Commits", commitsPanel)
        tabbedPane.addTab("Settings", JScrollPane(settingsPanel))

        val content = ContentFactory.getInstance().createContent(tabbedPane, "", false)
        toolWindow.contentManager.addContent(content)
    }
}