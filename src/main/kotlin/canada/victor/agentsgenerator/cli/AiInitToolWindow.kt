package canada.victor.agentsgenerator.cli

import com.intellij.openapi.fileChooser.FileChooserDescriptorFactory
import com.intellij.openapi.project.Project
import com.intellij.openapi.ui.TextBrowseFolderListener
import com.intellij.openapi.ui.TextFieldWithBrowseButton
import com.intellij.ui.components.JBPanel
import com.intellij.ui.components.JBScrollPane
import com.intellij.util.ui.JBUI
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.awt.BorderLayout
import java.awt.GridBagConstraints
import java.awt.GridBagLayout
import javax.swing.JButton
import javax.swing.JComponent
import javax.swing.JPanel
import javax.swing.JTextArea
import javax.swing.SwingUtilities

class AiInitToolWindow(private val project: Project) {

    private val ioScope = CoroutineScope(Dispatchers.IO)

    private val contentPanel: JPanel = JBPanel<JBPanel<*>>(BorderLayout())
    private val pathField: TextFieldWithBrowseButton
    private val startAnalysisButton: JButton = JButton("Start Analysis/Configuration 🚀")
    private val resultsArea: JTextArea = JTextArea("Results and Console...")

    private fun appendLog(message: String) {
        SwingUtilities.invokeLater {
            resultsArea.append(message)
            resultsArea.caretPosition = resultsArea.document.length
        }
    }

    init {
        resultsArea.isEditable = false
        val scrollPane = JBScrollPane(resultsArea)

        pathField = TextFieldWithBrowseButton().apply {
            text = project.basePath ?: ""
            addBrowseFolderListener(
                TextBrowseFolderListener(
                    FileChooserDescriptorFactory.createSingleFolderDescriptor()
                        .withTitle("Select Project Folder")
                )
            )
        }

        val settingsPanel = JBPanel<JBPanel<*>>(GridBagLayout())
        val gbc = GridBagConstraints()
        gbc.insets = JBUI.insets(4)

        gbc.gridx = 0; gbc.gridy = 0; gbc.gridwidth = 3; gbc.weightx = 1.0; gbc.fill = GridBagConstraints.HORIZONTAL
        settingsPanel.add(pathField, gbc)

        gbc.gridx = 0; gbc.gridy = 1; gbc.gridwidth = 3; gbc.weightx = 0.0; gbc.fill = GridBagConstraints.HORIZONTAL
        settingsPanel.add(startAnalysisButton, gbc)

        contentPanel.add(settingsPanel, BorderLayout.NORTH)
        contentPanel.add(scrollPane, BorderLayout.CENTER)

        startAnalysisButton.addActionListener {
            startAnalysisButton.isEnabled = false
            resultsArea.text = "Starting analysis workflow...\n"

            val currentPath = pathField.text
            val name = project.name
            val summary = ""

            if (currentPath.isBlank()) {
                appendLog("❌ Error: Please select a valid project folder before starting the analysis.\n")
                startAnalysisButton.isEnabled = true
                return@addActionListener
            }

            ioScope.launch {
                try {
                    AiProjectService.getInstance(project).startWorkflow(
                        currentPath,
                        name,
                        summary
                    ) { message -> appendLog(message) }
                } catch (e: Exception) {
                    withContext(Dispatchers.Main) {
                        appendLog("\n❌ CRITICAL ERROR: ${e.message}\n")
                    }
                } finally {
                    withContext(Dispatchers.Main) {
                        startAnalysisButton.isEnabled = true
                        appendLog("\n✅ Workflow completed.\n")
                    }
                }
            }
        }
    }

    fun getContent(): JComponent = contentPanel
}