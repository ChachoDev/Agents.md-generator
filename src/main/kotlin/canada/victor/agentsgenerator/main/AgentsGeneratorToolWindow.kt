package canada.victor.agentsgenerator.main

import canada.victor.agentsgenerator.cli.AiInitToolWindow
import canada.victor.agentsgenerator.git.AutomaticService
import canada.victor.agentsgenerator.git.CommitsGeneratorToolWindow
import canada.victor.agentsgenerator.ai.GeminiService
import canada.victor.agentsgenerator.ai.GroqService
import canada.victor.agentsgenerator.md.PromptBuilder
import canada.victor.agentsgenerator.settings.SettingsToolWindow
import com.intellij.ide.util.PropertiesComponent
import com.intellij.openapi.project.Project
import com.intellij.openapi.ui.Messages
import com.intellij.openapi.util.Disposer
import com.intellij.openapi.wm.ToolWindow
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
import java.io.File
import javax.swing.JButton
import javax.swing.JComboBox
import javax.swing.JPanel
import javax.swing.JProgressBar
import javax.swing.JScrollPane
import javax.swing.JSplitPane
import javax.swing.JTabbedPane
import javax.swing.JTextArea
import javax.swing.SwingConstants
import javax.swing.SwingUtilities
import javax.swing.event.ChangeEvent
import javax.swing.event.ChangeListener
import javax.swing.event.DocumentEvent
import javax.swing.event.DocumentListener

/**
 * Main Tool Window factory for the Agents Generator plugin.
 * It sets up the tabbed interface for AGENTS.md generation, Commit generation, and Settings.
 */
class AgentsGeneratorToolWindow : ToolWindowFactory {

    override fun createToolWindowContent(
        project: Project,
        toolWindow: ToolWindow
    ) {
        val tabbedPane = JTabbedPane()

        // -------------------------
        // 🔹 Tab 1: AGENTS.md Generator (Existing documentation generation logic)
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
            PromptBuilder.Keys.UI_TYPE to "UI Type (XML, Compose)",
            PromptBuilder.Keys.PRESENTATION_PATTERN to "Presentation Pattern (MVP, MVI, MVVM, MVC)",
            PromptBuilder.Keys.DI_LIBRARY to "DI Library (Hilt, Koin, Dagger, Kodein)",
            PromptBuilder.Keys.TEST_LIBRARY to "Test Library (Mockito, MockK, Truth, Kotest)",
            PromptBuilder.Keys.GRADLE_TYPE to "Gradle Type (Groovy DSL, Kotlin DSL)",
            PromptBuilder.Keys.DATA_ARCHITECTURE to "Data Architecture (Clean, Hexagonal, Repository)",
            PromptBuilder.Keys.NAVIGATION_LIBRARY to "Navigation Library (Jetpack Navigation, Compose)",
            PromptBuilder.Keys.STATE_MANAGEMENT to "State Management (ViewModel, LiveData, StateFlow)"
        )

        val textFields = fieldDefinitions.keys.associateWith { limitedTextField(50) }

        val additionalInfoField = JBTextArea().apply { lineWrap = true; wrapStyleWord = true }
        val additionalInfoScrollPane = JScrollPane(additionalInfoField).apply {
            preferredSize = JBUI.size(-1, 50)
        }

        val aiOptions = arrayOf("Groq", "Gemini", "No AI")
        val aiSelect = JComboBox(aiOptions).apply { selectedItem = "Groq" }

        // Read API keys from persistent storage
        val properties = PropertiesComponent.getInstance(project)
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
        val resizableArea = JSplitPane(
            JSplitPane.VERTICAL_SPLIT,
            logScrollPane,
            bottomControlsPanel
        ).apply {
            resizeWeight = 1.0
            isContinuousLayout = true
            border = null
        }

        mainPanel.add(resizableArea, BorderLayout.CENTER)

        clearLogsButton.addActionListener { logArea.text = "" }

        generateButton.addActionListener {
            logArea.text = ""
            val answers = textFields.mapValues { it.value.text.trim() } +
                    (PromptBuilder.Keys.ADDITIONAL_INFO to additionalInfoField.text.trim())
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
                    "⚠️ Please set the API Key in Settings for $aiChoice before generating AGENTS.md.",
                    "Missing API Key"
                )
                return@addActionListener
            }

            // Field validation for AI generation
            if (aiChoice != "No AI" && answers.any { it.key != PromptBuilder.Keys.ADDITIONAL_INFO && it.value.isEmpty() }) {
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
                            val save = Messages.showYesNoDialog(
                                project,
                                "Do you want to save AGENTS.md?",
                                "Confirm Save",
                                null
                            )
                            if (save == Messages.YES) {
                                val file = File(project.basePath, "AGENTS.md")
                                file.writeText(mdContent)
                                Messages.showInfoMessage(
                                    project,
                                    "✅ AGENTS.md saved successfully.",
                                    "Success"
                                )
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

        // Instantiate the new tool windows
        val aiInitToolWindow = AiInitToolWindow(project)
        val aiInitPanel = aiInitToolWindow.getContent()

        // 🟢 MODIFICACIÓN CLAVE: Guardamos la instancia de CommitsGeneratorToolWindow
        val commitsToolWindow = CommitsGeneratorToolWindow(project)
        val commitsPanel = commitsToolWindow.getPanel()

        val settingsWindow = SettingsToolWindow(project)
        val settingsPanel = settingsWindow.getPanel()

        // ----------------------------------------------------------------------------------
        // 🟢 MODIFICACIÓN CLAVE: Listener para guardar settings Y refrescar la pestaña de Commits
        // ----------------------------------------------------------------------------------
        tabbedPane.addChangeListener(object : ChangeListener {
            private var lastIndex = 0
            private val settingsTabIndex = 3 // Index of Settings tab: 0=AGENTS.md, 1=Gemini AI Context, 2=Commits, 3=Settings
            private val commitsTabIndex = 2 // Index of Commits tab

            override fun stateChanged(e: ChangeEvent?) {
                val newIndex = tabbedPane.selectedIndex

                // 1. Logic to save settings when leaving the Settings tab
                if (lastIndex == settingsTabIndex) {
                    settingsWindow.saveSettings()
                }

                // 2. Logic to refresh the Commits tab when entering it
                if (newIndex == commitsTabIndex) {
                    commitsToolWindow.refreshOnTabSwitch()
                }

                lastIndex = newIndex
            }
        })

        // Ensure settings are saved and the commits job is disposed when the tool window itself is closed.
        Disposer.register(toolWindow.disposable) {
            settingsWindow.saveSettings()
            commitsToolWindow.dispose()
        }

        // -------------------------
        // 🔹 ADD ALL TABS TO JTabbedPane
        // -------------------------
        tabbedPane.addTab("AGENTS.md", JScrollPane(mainPanel))

        // Add the new SNG-INIT-AI tab
        tabbedPane.addTab("Gemini AI Context", JScrollPane(aiInitPanel))

        tabbedPane.addTab("Commits", commitsPanel) // Note: commitsPanel is already a JScrollPane internally if needed
        tabbedPane.addTab("Settings", JScrollPane(settingsPanel))


        val content = ContentFactory.getInstance().createContent(tabbedPane, "", false)
        toolWindow.contentManager.addContent(content)
    }
}