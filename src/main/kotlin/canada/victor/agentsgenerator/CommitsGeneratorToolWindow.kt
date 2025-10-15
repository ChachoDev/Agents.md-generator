package canada.victor.agentsgenerator

import com.intellij.ide.util.PropertiesComponent
import com.intellij.openapi.Disposable
import com.intellij.openapi.project.Project
import com.intellij.ui.JBColor
import com.intellij.ui.components.*
import com.intellij.util.ui.FormBuilder
import com.intellij.util.ui.JBUI
import kotlinx.coroutines.*
import java.awt.*
import java.io.File
import javax.swing.*

/**
 * Tool window for generating commit messages using AI and managing staged Git files.
 * Implements Disposable to ensure proper cleanup of background coroutines.
 */
class CommitsGeneratorToolWindow(private val project: Project) : Disposable {

    data class GitFile(
        val name: String,
        val status: String,
        val staged: Boolean,
        var selected: Boolean = true
    )

    // Job responsible for periodically refreshing the list of modified files.
    private var autoRefreshJob: Job? = null
    private val properties = PropertiesComponent.getInstance(project)

    fun getPanel(): JPanel {
        val panel = JPanel(BorderLayout()).apply { border = JBUI.Borders.empty(20) }

        val fileListModel = DefaultListModel<GitFile>()
        val fileList = JBList(fileListModel).apply {
            // Custom renderer to show file status and selection checkbox
            cellRenderer = object : JCheckBox(), ListCellRenderer<GitFile> {
                override fun getListCellRendererComponent(
                    list: JList<out GitFile>,
                    value: GitFile,
                    index: Int,
                    isSelected: Boolean,
                    cellHasFocus: Boolean
                ): Component {
                    text = value.name
                    background = if (isSelected) JBColor.LIGHT_GRAY else JBColor.PanelBackground
                    // Color code files based on Git status
                    foreground = when {
                        value.status == "??" -> JBColor.RED // Untracked
                        value.status.contains("M") || value.status.contains("A") -> JBColor.GREEN // Modified/Added
                        value.status.contains("D") -> JBColor.BLUE // Deleted
                        else -> JBColor.GRAY
                    }
                    setSelected(value.selected)
                    return this
                }
            }

            // Toggle file selection on mouse click
            addMouseListener(object : java.awt.event.MouseAdapter() {
                override fun mouseClicked(e: java.awt.event.MouseEvent) {
                    val index = locationToIndex(e.point)
                    if (index >= 0) {
                        val file = fileListModel.get(index)
                        file.selected = !file.selected
                        repaint()
                    }
                }
            })
        }

        val aiMessageArea = JBTextArea().apply {
            lineWrap = true
            wrapStyleWord = true
            background = JBColor.PanelBackground
        }

        val apiKeyOptions = arrayOf("Gemini", "Groq")
        val apiKeySelect = JComboBox(apiKeyOptions).apply { selectedIndex = 0 }

        val apiKeyField = JBPasswordField().apply {
            isEditable = false
            background = JBColor.PanelBackground
        }

        val geminiKey = properties.getValue("gemini_api_key", "")
        val groqKey = properties.getValue("groq_api_key", "")

        // Updates the obfuscated API key display based on the selected service
        fun updateApiKeyField() {
            val selected = apiKeySelect.selectedItem?.toString()
            val key = when (selected) {
                "Gemini" -> geminiKey
                "Groq" -> groqKey
                else -> ""
            }
            apiKeyField.text = if (key.isNotEmpty()) "*".repeat(key.length) else ""
        }

        apiKeySelect.addActionListener { updateApiKeyField() }
        updateApiKeyField()

        val refreshButton = JButton("🔄 Refresh")
        val clearMessageButton = JButton("❌ Clear message")
        val regenerateButton = JButton("🧠 Generate message")
        val commitButton = JButton("✅ Commit")

        val topPanel = JPanel(BorderLayout()).apply {
            add(JBLabel("🔍 Files (red = untracked, green = modified/new, blue = deleted)"), BorderLayout.WEST)
            add(refreshButton, BorderLayout.EAST)
        }

        val buttonsPanel = JPanel(FlowLayout(FlowLayout.RIGHT, 10, 5)).apply {
            add(clearMessageButton)
            add(regenerateButton)
            add(commitButton)
        }

        val apiKeyControlPanel = JPanel(BorderLayout(5, 0)).apply {
            add(apiKeySelect, BorderLayout.WEST)
            add(apiKeyField, BorderLayout.CENTER)
            maximumSize = Dimension(Int.MAX_VALUE, apiKeySelect.preferredSize.height)
        }

        val aiForm = FormBuilder.createFormBuilder()
            .addLabeledComponent(JBLabel("💬 Commit Message:"), JScrollPane(aiMessageArea))
            .addLabeledComponent(JBLabel("API Key Source:"), apiKeyControlPanel)
            .panel

        val bottomPanel = JPanel(BorderLayout()).apply {
            add(aiForm, BorderLayout.CENTER)
            add(buttonsPanel, BorderLayout.SOUTH)
        }

        panel.add(topPanel, BorderLayout.NORTH)
        panel.add(JScrollPane(fileList), BorderLayout.CENTER)
        panel.add(bottomPanel, BorderLayout.SOUTH)

        /**
         * Executes a Git command in the project root directory.
         */
        fun runGitCommand(vararg args: String): String {
            return try {
                val process = ProcessBuilder(*args)
                    .directory(File(project.basePath ?: "."))
                    .redirectErrorStream(true)
                    .start()
                process.inputStream.bufferedReader().readText().trim()
            } catch (e: Exception) {
                "Error running git: ${e.message}"
            }
        }

        /**
         * Loads modified files using 'git status --porcelain' and updates the list model.
         */
        fun loadModifiedFiles() {
            fileListModel.clear()
            val statusOutput = runGitCommand("git", "status", "--porcelain")
            if (statusOutput.isEmpty()) {
                fileListModel.addElement(GitFile("✅ No modified files.", "", false, false))
                return
            }
            statusOutput.lines().forEach { line ->
                if (line.isNotBlank()) {
                    val statusCode = line.substring(0, 2)
                    val fileName = line.drop(3)
                    val staged = statusCode[0] != ' '
                    fileListModel.addElement(GitFile(fileName, statusCode, staged))
                }
            }
        }

        /**
         * Enables or disables all main UI components.
         */
        fun setUiEnabled(enabled: Boolean) {
            refreshButton.isEnabled = enabled
            clearMessageButton.isEnabled = enabled
            regenerateButton.isEnabled = enabled
            commitButton.isEnabled = enabled
            apiKeySelect.isEnabled = enabled
            fileList.isEnabled = enabled
            aiMessageArea.isEditable = enabled
        }

        /**
         * Suspended function to call the selected AI service for commit message generation.
         */
        suspend fun generateAiCommitMessage(): String {
            val selectedService = apiKeySelect.selectedItem?.toString() ?: return ""

            val key = when (selectedService) {
                "Gemini" -> geminiKey
                "Groq" -> groqKey
                else -> ""
            }

            val selectedFiles = (0 until fileListModel.size())
                .map { fileListModel.getElementAt(it) }
                .filter { it.selected && !it.name.startsWith("✅") }

            if (selectedFiles.isEmpty()) {
                withContext(Dispatchers.Main) {
                    JOptionPane.showMessageDialog(
                        panel,
                        "⚠️ No files selected to send to the AI.",
                        "Warning",
                        JOptionPane.WARNING_MESSAGE
                    )
                }
                return ""
            }

            val fileNames = selectedFiles.map { it.name }

            return if (selectedService == "Gemini") {
                GeminiService.generateCommitMessageFromFiles(project, key, fileNames)
            } else {
                GroqService.generateCommitMessageFromFiles(project, key, fileNames)
            }
        }

        refreshButton.addActionListener { loadModifiedFiles() }
        clearMessageButton.addActionListener { aiMessageArea.text = "" }

        regenerateButton.addActionListener {
            val selectedService = apiKeySelect.selectedItem?.toString()
            val apiKey = when (selectedService) {
                "Gemini" -> geminiKey
                "Groq" -> groqKey
                else -> ""
            }

            if (apiKey.isEmpty()) {
                JOptionPane.showMessageDialog(
                    panel,
                    "❌ API key not found for $selectedService. Please configure a valid key in Settings.",
                    "API Key Error",
                    JOptionPane.ERROR_MESSAGE
                )
                return@addActionListener
            }

            setUiEnabled(false)
            aiMessageArea.text = "⏳ Generating commit message with $selectedService..."

            // Start coroutine to run API call in background
            CoroutineScope(Dispatchers.IO).launch {
                var result = ""
                try {
                    result = generateAiCommitMessage()
                    withContext(Dispatchers.Main) {
                        aiMessageArea.text = result
                    }
                } catch (e: Exception) {
                    withContext(Dispatchers.Main) {
                        JOptionPane.showMessageDialog(
                            panel,
                            "❌ API Error: ${e.message}",
                            "Error",
                            JOptionPane.ERROR_MESSAGE
                        )
                        aiMessageArea.text = "Error: ${e.message}"
                    }
                } finally {
                    withContext(Dispatchers.Main) {
                        setUiEnabled(true)
                    }
                }
            }
        }

        commitButton.addActionListener {
            val commitMsg = aiMessageArea.text.trim()
            if (commitMsg.isEmpty()) {
                JOptionPane.showMessageDialog(panel, "⚠️ Commit message cannot be empty.", "Warning", JOptionPane.WARNING_MESSAGE)
                return@addActionListener
            }

            val selectedFiles = (0 until fileListModel.size())
                .map { fileListModel.getElementAt(it) }
                .filter { it.selected && !it.name.startsWith("✅") }

            if (selectedFiles.isEmpty()) {
                JOptionPane.showMessageDialog(panel, "⚠️ No files selected for commit.", "Warning", JOptionPane.WARNING_MESSAGE)
                return@addActionListener
            }

            val regexPattern = properties.getValue("commit_prefix_text", "").trim()
            val extraPrefixText = properties.getValue("commit_additional_prefix", "").trim()

            val branchName = runGitCommand("git", "rev-parse", "--abbrev-ref", "HEAD")

            val prefixFromBranch = if (regexPattern.isNotEmpty()) {
                Regex(regexPattern).find(branchName)?.value ?: ""
            } else ""

            // Construct the final commit message including configured prefixes
            val fullMessage = buildString {
                if (prefixFromBranch.isNotEmpty()) append("[$prefixFromBranch] ")
                if (extraPrefixText.isNotEmpty()) append("$extraPrefixText ")
                append(commitMsg)
            }

            val messageArea = JTextArea("Final Commit Message:\n\n$fullMessage").apply {
                isEditable = false
                lineWrap = true
                wrapStyleWord = true
                preferredSize = Dimension(450, 150)
            }

            val confirm = JOptionPane.showConfirmDialog(
                panel,
                JScrollPane(messageArea),
                "Confirm Commit",
                JOptionPane.YES_NO_OPTION
            )

            if (confirm == JOptionPane.YES_OPTION) {
                try {
                    // Stage selected files
                    selectedFiles.forEach { file ->
                        runGitCommand("git", "add", file.name)
                    }

                    // Perform commit
                    runGitCommand("git", "commit", "-m", fullMessage)
                    JOptionPane.showMessageDialog(panel, "✅ Commit created successfully.", "Success", JOptionPane.INFORMATION_MESSAGE)
                    loadModifiedFiles()
                } catch (e: Exception) {
                    JOptionPane.showMessageDialog(panel, "❌ Commit error: ${e.message}", "Error", JOptionPane.ERROR_MESSAGE)
                }
            }
        }

        // Initialize background refresh job
        autoRefreshJob = CoroutineScope(Dispatchers.IO).launch {
            while (isActive) {
                delay(10_000)
                withContext(Dispatchers.Main) { loadModifiedFiles() }
            }
        }

        loadModifiedFiles()
        return panel
    }

    /**
     * Implements the Disposable interface method.
     * Cancels the periodic refresh job to prevent resource leaks when the tool window is closed.
     */
    override fun dispose() {
        autoRefreshJob?.cancel()
    }
}