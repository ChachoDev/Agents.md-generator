package canada.victor.agentsgenerator.git

import canada.victor.agentsgenerator.settings.ConfigurationKeys
import canada.victor.agentsgenerator.ai.GeminiService
import canada.victor.agentsgenerator.ai.GroqService
import com.intellij.ide.util.PropertiesComponent
import com.intellij.openapi.Disposable
import com.intellij.openapi.project.Project
import com.intellij.ui.JBColor
import com.intellij.ui.components.JBLabel
import com.intellij.ui.components.JBList
import com.intellij.ui.components.JBPasswordField
import com.intellij.ui.components.JBTextArea
import com.intellij.util.ui.FormBuilder
import com.intellij.util.ui.JBUI
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.awt.BorderLayout
import java.awt.Component
import java.awt.Dimension
import java.awt.FlowLayout
import java.awt.event.MouseAdapter
import java.awt.event.MouseEvent
import javax.swing.DefaultListModel
import javax.swing.JButton
import javax.swing.JCheckBox
import javax.swing.JComboBox
import javax.swing.JList
import javax.swing.JOptionPane
import javax.swing.JPanel
import javax.swing.JScrollPane
import javax.swing.JTextArea
import javax.swing.ListCellRenderer

/**
 * Tool window for generating commit messages using AI and managing staged Git files.
 * Implements Disposable to ensure proper cleanup of background coroutines.
 */
class CommitsGeneratorToolWindow(private val project: Project) : Disposable {

    // --- Properties and Constants ---
    private val properties = PropertiesComponent.getInstance(project)
    // The scope is maintained for asynchronous operations (Commit, AI Generation)
    private val scope = CoroutineScope(Dispatchers.IO + SupervisorJob())
    private var isAllSelected = true

    // --- UI Components and Models ---
    private val fileListModel = DefaultListModel<GitFile>()
    private val fileList = JBList(fileListModel)
    private val aiMessageArea = JBTextArea().apply { lineWrap = true; wrapStyleWord = true; background = JBColor.PanelBackground }
    private val apiKeySelect = JComboBox(arrayOf("Gemini", "Groq")).apply { selectedIndex = 0 }
    private val apiKeyField = JBPasswordField().apply { isEditable = false; background = JBColor.PanelBackground }
    private val refreshButton = JButton("🔄 Refresh")
    private val clearMessageButton = JButton("❌ Clear message")
    private val regenerateButton = JButton("🧠 Generate message")
    private val commitButton = JButton("✅ Commit")
    // Toggle selection button
    private val toggleSelectAllButton = JButton("☑️ Deselect All")

    // --- API Key Getters using ConfigurationKeys ---
    private val geminiKey: String get() = properties.getValue(ConfigurationKeys.GEMINI_API_KEY, "")
    private val groqKey: String get() = properties.getValue(ConfigurationKeys.GROQ_API_KEY, "")

    init {
        setupFileListRenderer()
        setupListeners()
        // Initial files load will happen when 'getPanel()' is first called.
    }

    // --- NEW REFRESH MECHANISM ---

    /**
     * Public method to be called by the ToolWindowFactory when this tab is selected.
     * Guarantees that Git files are reloaded every time the user enters the tab.
     */
    fun refreshOnTabSwitch() {
        // Launch the refresh operation on the IO dispatcher
        scope.launch {
            // Update UI to show loading on the Event Dispatch Thread (EDT)
            withContext(Dispatchers.Main) {
                fileListModel.clear()
                fileListModel.addElement(GitFile("🔄 Loading files from Git...", "", false, false))
                updateApiKeyField()
            }
            // Execute the main refresh logic, which contains heavy Git operations
            loadModifiedFiles()
        }
    }


    /**
     * Sets up the custom renderer for the file list.
     */
    private fun setupFileListRenderer() {
        fileList.apply {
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
                    foreground = when (value.status.trim()) {
                        "??" -> JBColor.RED // Untracked
                        "M", "A", "AM", "MM" -> JBColor.GREEN // Modified/Added
                        "D" -> JBColor.BLUE // Deleted
                        else -> JBColor.GRAY
                    }
                    setSelected(value.selected)
                    return this
                }
            }

            // Toggle file selection on mouse click
            addMouseListener(object : MouseAdapter() {
                override fun mouseClicked(e: MouseEvent) {
                    val index = locationToIndex(e.point)
                    if (index >= 0) {
                        val file = fileListModel.getElementAt(index)
                        file.selected = !file.selected
                        // Update the state of the global selection button
                        updateToggleSelectAllButtonState()
                        repaint()
                    }
                }
            })
        }
    }

    /**
     * Sets up ActionListeners for the controls.
     */
    private fun setupListeners() {
        apiKeySelect.addActionListener { updateApiKeyField() }
        // Maintained for manual refresh
        refreshButton.addActionListener { refreshOnTabSwitch() } // Use the new public method
        clearMessageButton.addActionListener { aiMessageArea.text = "" }
        regenerateButton.addActionListener { handleRegenerateAction() }
        commitButton.addActionListener { handleCommitAction() }
        // Listener for the toggle button
        toggleSelectAllButton.addActionListener { handleToggleSelectAllAction() }
    }

    /**
     * Logic to select/deselect all files.
     */
    private fun handleToggleSelectAllAction() {
        val newState = !isAllSelected
        isAllSelected = newState

        for (i in 0 until fileListModel.size) {
            val file = fileListModel.getElementAt(i)
            // Skip the "No modified files" message
            if (!file.name.startsWith("✅")) {
                file.selected = newState
            }
        }

        updateToggleSelectAllButtonText()
        fileList.repaint()
    }

    /**
     * Updates the text of the global selection button.
     */
    private fun updateToggleSelectAllButtonText() {
        if (isAllSelected) {
            toggleSelectAllButton.text = "☑️ Deselect All"
        } else {
            toggleSelectAllButton.text = "✅ Select All"
        }
    }

    /**
     * Checks if all real files are selected and updates the state.
     */
    private fun updateToggleSelectAllButtonState() {
        val realFiles = fileListModel.elements().asSequence()
            .filter { !it.name.startsWith("✅") }
            .toList()

        isAllSelected = realFiles.all { it.selected }

        if (realFiles.isNotEmpty()) {
            updateToggleSelectAllButtonText()
        } else {
            toggleSelectAllButton.text = "✅ Select All"
            isAllSelected = false
        }
    }

    /**
     * Loads modified files and updates the list.
     * IMPORTANT: This method must be called from a Coroutine/Background thread (Dispatchers.IO).
     */
    private suspend fun loadModifiedFiles() {
        // Save the selection state of existing files
        val selectedNames = fileListModel.elements().asSequence().filter { it.selected }.map { it.name }.toSet()
        // Clear happens on Main thread in refreshOnTabSwitch

        // Perform the heavy I/O operation
        val newFiles = GitService.loadModifiedFiles(project)

        // Update the UI on the Event Dispatch Thread (EDT)
        withContext(Dispatchers.Main) {
            fileListModel.clear()

            if (newFiles.isEmpty()) {
                fileListModel.addElement(GitFile("✅ No modified files.", "", false, false))
                isAllSelected = false
            } else {
                isAllSelected = true
            }

            newFiles.forEach { file ->
                // Restore selection state if the file was previously selected
                file.selected = selectedNames.contains(file.name)
                fileListModel.addElement(file)
            }
            updateApiKeyField()
            updateToggleSelectAllButtonState()
        }
    }

    /**
     * Updates the visibility and content of the obfuscated API key field.
     */
    private fun updateApiKeyField() {
        val selected = apiKeySelect.selectedItem?.toString()
        val key = when (selected) {
            "Gemini" -> geminiKey
            "Groq" -> groqKey
            else -> ""
        }
        apiKeyField.text = if (key.isNotEmpty()) "*".repeat(key.length) else ""
    }

    /**
     * Enables or disables all main UI components.
     */
    private fun setUiEnabled(enabled: Boolean) {
        refreshButton.isEnabled = enabled
        clearMessageButton.isEnabled = enabled
        regenerateButton.isEnabled = enabled
        commitButton.isEnabled = enabled
        apiKeySelect.isEnabled = enabled
        fileList.isEnabled = enabled
        aiMessageArea.isEditable = enabled
        toggleSelectAllButton.isEnabled = enabled
    }

    /**
     * Creates a detailed prompt with the diffs of the selected files for the AI.
     */
    private fun createDiffPrompt(selectedFiles: List<GitFile>): String {
        return buildString {
            appendLine("You are an expert developer. Analyze the following code changes (diffs) from multiple files and generate a single, concise, and high-quality Git commit message following the Conventional Commits format when applicable.")
            appendLine("The message must not exceed 100 words.")
            appendLine("\n--- CODE CHANGES ---\n")

            selectedFiles.forEach { file ->
                // Obtaining the diff/content here is crucial and potentially costly
                file.diffContent = GitService.getFileDiffContent(project, file)

                appendLine("File: ${file.name} (Status: ${file.status.trim()})")
                appendLine("```diff")
                appendLine(file.diffContent)
                appendLine("```")
                appendLine("\n---\n")
            }
            appendLine("\n--- END OF CHANGES ---")
            appendLine("Generate the final commit message based ONLY on the changes provided.")
        }
    }

    /**
     * Calls the AI service with the diff prompt.
     */
    private suspend fun generateAiCommitMessage(): String {
        val selectedService = apiKeySelect.selectedItem?.toString() ?: return ""
        val key = if (selectedService == "Gemini") geminiKey else groqKey

        val selectedFiles = fileListModel.elements().asSequence()
            .filter { it.selected && !it.name.startsWith("✅") }
            .toList()

        if (selectedFiles.isEmpty()) {
            withContext(Dispatchers.Main) {
                JOptionPane.showMessageDialog(
                    fileList,
                    "⚠️ No files selected to send to the AI.",
                    "Warning",
                    JOptionPane.WARNING_MESSAGE
                )
            }
            return ""
        }

        val prompt = createDiffPrompt(selectedFiles)

        // Pass the complete prompt to the AI service
        return if (selectedService == "Gemini") {
            GeminiService.generateCommitMessageFromFiles(project, key, listOf(prompt))
        } else {
            GroqService.generateCommitMessageFromFiles(project, key, listOf(prompt))
        }
    }

    /**
     * Handles the "Generate message" button action.
     */
    private fun handleRegenerateAction() {
        val selectedService = apiKeySelect.selectedItem?.toString()
        val apiKey = if (selectedService == "Gemini") geminiKey else groqKey

        if (apiKey.isEmpty()) {
            JOptionPane.showMessageDialog(
                fileList,
                "❌ API key not found for $selectedService. Please configure a valid key in Settings.",
                "API Key Error",
                JOptionPane.ERROR_MESSAGE
            )
            return
        }

        setUiEnabled(false)
        aiMessageArea.text = "⏳ Generating commit message with $selectedService (analyzing diffs)..."

        scope.launch {
            try {
                val result = generateAiCommitMessage()
                withContext(Dispatchers.Main) { aiMessageArea.text = result.trim() }
            } catch (e: Exception) {
                withContext(Dispatchers.Main) {
                    JOptionPane.showMessageDialog(
                        fileList,
                        "❌ API Error: ${e.message}",
                        "Error",
                        JOptionPane.ERROR_MESSAGE
                    )
                    aiMessageArea.text = "Error: ${e.message}"
                }
            } finally {
                withContext(Dispatchers.Main) { setUiEnabled(true) }
            }
        }
    }

    /**
     * Handles the "Commit" button action.
     */
    private fun handleCommitAction() {
        val commitMsg = aiMessageArea.text.trim()
        if (commitMsg.isEmpty()) {
            JOptionPane.showMessageDialog(fileList, "⚠️ Commit message cannot be empty.", "Warning", JOptionPane.WARNING_MESSAGE)
            return
        }

        val selectedFiles = fileListModel.elements().asSequence()
            .filter { it.selected && !it.name.startsWith("✅") }
            .toList()

        // This validation ensures the user selects at least one file to provide
        // context for the AI message, even if only selected files are staged.
        if (selectedFiles.isEmpty()) {
            JOptionPane.showMessageDialog(fileList, "⚠️ No files selected to base the commit message on.", "Warning", JOptionPane.WARNING_MESSAGE)
            return
        }

        // 1. Build the final message with prefixes
        val branchName = GitService.getBranchName(project)
        val fullMessage = CommitMessageBuilder.build(properties, branchName, commitMsg)

        // 2. Display confirmation dialog
        val messageArea = JTextArea("Final Commit Message:\n\n$fullMessage").apply {
            isEditable = false
            lineWrap = true
            wrapStyleWord = true
            preferredSize = Dimension(450, 150)
        }

        val confirm = JOptionPane.showConfirmDialog(
            fileList,
            JScrollPane(messageArea),
            "Confirm Commit (Stage Selected)",
            JOptionPane.YES_NO_OPTION
        )

        if (confirm == JOptionPane.YES_OPTION) {
            scope.launch {
                try {
                    // Stage selected files only (git add <file1> <file2>...)
                    selectedFiles.forEach { file ->
                        GitService.stageFile(project, file.name)
                    }

                    // Perform commit
                    GitService.performCommit(project, fullMessage)

                    withContext(Dispatchers.Main) {
                        JOptionPane.showMessageDialog(
                            fileList,
                            "✅ Commit created successfully. Selected files were staged.",
                            "Success",
                            JOptionPane.INFORMATION_MESSAGE
                        )
                        refreshOnTabSwitch() // Refresh after successful commit
                    }
                } catch (e: Exception) {
                    withContext(Dispatchers.Main) {
                        JOptionPane.showMessageDialog(
                            fileList,
                            "❌ Commit error: ${e.message}",
                            "Error",
                            JOptionPane.ERROR_MESSAGE
                        )
                    }
                }
            }
        }
    }

    /**
     * Builds the main panel of the tool window.
     */
    fun getPanel(): JPanel {
        val topPanel = JPanel(BorderLayout()).apply {
            val leftPanel = JPanel(FlowLayout(FlowLayout.LEFT, 0, 0)).apply {
                add(JBLabel("🔍 Files (red = untracked, green = modified/new, blue = deleted)"))
            }

            val rightPanel = JPanel(FlowLayout(FlowLayout.RIGHT, 5, 0)).apply {
                add(toggleSelectAllButton)
                add(refreshButton)
            }

            add(leftPanel, BorderLayout.WEST)
            add(rightPanel, BorderLayout.EAST)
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

        // Initial load. This runs only once when the panel is first requested/built.
        refreshOnTabSwitch()

        return JPanel(BorderLayout()).apply {
            border = JBUI.Borders.empty(20)
            add(topPanel, BorderLayout.NORTH)
            add(JScrollPane(fileList), BorderLayout.CENTER)
            add(bottomPanel, BorderLayout.SOUTH)
        }
    }

    /**
     * Implements the Disposable interface method.
     */
    override fun dispose() {
        scope.cancel() // Cancels all jobs associated with this scope
    }
}