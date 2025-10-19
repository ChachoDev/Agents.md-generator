package canada.victor.agentsgenerator.settings

import com.intellij.ide.util.PropertiesComponent
import com.intellij.openapi.fileChooser.FileChooserDescriptorFactory
import com.intellij.openapi.project.Project
import com.intellij.openapi.ui.TextBrowseFolderListener
import com.intellij.openapi.ui.TextFieldWithBrowseButton
import com.intellij.ui.components.JBLabel
import com.intellij.ui.components.JBPasswordField
import com.intellij.ui.components.JBTextField
import com.intellij.util.ui.FormBuilder
import com.intellij.util.ui.JBUI
import java.awt.*
import javax.swing.*
import javax.swing.event.DocumentEvent
import javax.swing.event.DocumentListener
import javax.swing.plaf.LayerUI
import javax.swing.text.AbstractDocument
import javax.swing.text.AttributeSet
import javax.swing.text.DocumentFilter

private const val MAX_CHARS = 100
private const val MAX_WIDTH_PX = 300

class SettingsToolWindow(private val project: Project) {

    private val properties = PropertiesComponent.getInstance(project)

    private val geminiField = JBPasswordField().apply {
        text = properties.getValue(ConfigurationKeys.GEMINI_API_KEY, "")
    }
    private val groqField = JBPasswordField().apply {
        text = properties.getValue(ConfigurationKeys.GROQ_API_KEY, "")
    }

    private val regexField = JBTextField(properties.getValue(ConfigurationKeys.COMMIT_PREFIX_REGEX, ""))
    private val extraPrefixField = JBTextField(properties.getValue(ConfigurationKeys.COMMIT_ADDITIONAL_PREFIX, ""))

    private val geminiCliPathField = createToolPathField(
        ConfigurationKeys.CLI_GIT_PATH,
        if (System.getProperty("os.name").lowercase().contains("win")) "gemini.exe" else "/usr/local/bin/gemini"
    )
    private val gcaProjectField = JBTextField(
        properties.getValue(ConfigurationKeys.CLI_SHELL_PATH, "license-gemini-code-assist-tds")
    )

    // MCP Fields
    private val githubTokenField = JBPasswordField().apply {
        text = properties.getValue(ConfigurationKeys.GITHUB_TOKEN, "")
    }
    private val gitlabTokenField = JBPasswordField().apply {
        text = properties.getValue(ConfigurationKeys.GITLAB_TOKEN, "")
    }
    private val jiraTokenField = JBPasswordField().apply {
        text = properties.getValue(ConfigurationKeys.JIRA_TOKEN, "")
    }

    init {
        setupFieldWithLimit(regexField)
        setupFieldWithLimit(extraPrefixField)
        setupFieldWithLimit(gcaProjectField)
    }

    private fun createToolPathField(key: String, defaultValue: String): TextFieldWithBrowseButton {
        val initialPath = properties.getValue(key, defaultValue)

        val field = TextFieldWithBrowseButton().apply {
            text = initialPath
            addBrowseFolderListener(
                TextBrowseFolderListener(
                    FileChooserDescriptorFactory.createSingleFileNoJarsDescriptor().withTitle("Select CLI Tool")
                )
            )
        }
        return field
    }

    private fun setupFieldWithLimit(field: JBTextField) {
        val doc = field.document as AbstractDocument

        val layerUpdater = object : DocumentListener {
            private fun updateLayer() {
                (field.parent as? JLayer<*>)?.view?.repaint()
            }
            override fun insertUpdate(e: DocumentEvent?) = updateLayer()
            override fun removeUpdate(e: DocumentEvent?) = updateLayer()
            override fun changedUpdate(e: DocumentEvent?) = updateLayer()
        }
        field.document.addDocumentListener(layerUpdater)

        doc.documentFilter = object : DocumentFilter() {
            override fun insertString(fb: FilterBypass, offset: Int, string: String?, attr: AttributeSet?) {
                val allowed = string?.take(MAX_CHARS - fb.document.length) ?: ""
                super.insertString(fb, offset, allowed, attr)
            }

            override fun replace(fb: FilterBypass, offset: Int, length: Int, text: String?, attrs: AttributeSet?) {
                val allowed = text?.take(MAX_CHARS - (fb.document.length - length)) ?: ""
                super.replace(fb, offset, length, allowed, attrs)
            }
        }
    }

    private fun createFieldWithCounterAndClear(field: JBTextField): JPanel {
        val panel = JPanel(BorderLayout(5, 0))

        val layer = JLayer(field, object : LayerUI<JBTextField>() {
            override fun paint(g: Graphics, c: JComponent) {
                super.paint(g, c)

                val textField = (c as JLayer<*>).view as? JBTextField ?: return

                val text = textField.text
                val remaining = MAX_CHARS - text.length

                g.color = Color.GRAY
                g.font = g.font.deriveFont(10f)

                val fm = g.fontMetrics
                val str = "$remaining/$MAX_CHARS"

                val margin = 5
                val x = textField.width - fm.stringWidth(str) - margin
                val y = textField.height - fm.descent - 2

                g.drawString(str, x, y)
            }
        })

        panel.add(layer, BorderLayout.CENTER)

        val clearButton = JButton("❌").apply {
            margin = JBUI.insets(0)
            preferredSize = Dimension(25, field.preferredSize.height)
            addActionListener { field.text = "" }
        }
        panel.add(clearButton, BorderLayout.EAST)

        val height = field.preferredSize.height
        val fixedSize = Dimension(MAX_WIDTH_PX, height)

        panel.preferredSize = fixedSize
        panel.maximumSize = fixedSize
        panel.alignmentX = Component.LEFT_ALIGNMENT

        return panel
    }

    private fun createApiFieldWithClear(field: JBPasswordField): JPanel {
        val panel = JPanel(BorderLayout(5, 0))
        panel.add(field, BorderLayout.CENTER)

        val height = field.preferredSize.height

        val clearButton = JButton("❌").apply {
            margin = JBUI.insets(0)
            preferredSize = Dimension(25, height)
            addActionListener { field.text = "" }
        }
        panel.add(clearButton, BorderLayout.EAST)

        val fixedSize = Dimension(MAX_WIDTH_PX, height)

        panel.preferredSize = fixedSize
        panel.maximumSize = fixedSize
        panel.alignmentX = Component.LEFT_ALIGNMENT

        return panel
    }


    fun getPanel(): JPanel {
        val builder = FormBuilder.createFormBuilder()

        val verticalGap = 10

        builder.addComponent(JBLabel("AI Services Configuration"))
        builder.addVerticalGap(JBUI.scale(5))

        builder.addLabeledComponent(JBLabel("Gemini API Key:"), createApiFieldWithClear(geminiField))
        builder.addLabeledComponent(JBLabel("Groq API Key:"), createApiFieldWithClear(groqField))

        builder.addSeparator()
        builder.addVerticalGap(JBUI.scale(verticalGap))

        builder.addComponent(JBLabel("Commit Message Configuration"))
        builder.addVerticalGap(JBUI.scale(5))

        builder.addLabeledComponent(JBLabel("Commit prefix Regex:"), createFieldWithCounterAndClear(regexField))
        builder.addLabeledComponent(JBLabel("Additional prefix text for commit:"), createFieldWithCounterAndClear(extraPrefixField))

        builder.addSeparator()
        builder.addVerticalGap(JBUI.scale(verticalGap))

        builder.addComponent(JBLabel("Gemini CLI Configuration"))
        builder.addVerticalGap(JBUI.scale(5))

        builder.addLabeledComponent(JBLabel("Gemini Executable Path:"), geminiCliPathField)
        builder.addLabeledComponent(JBLabel("GCA Project ID:"), createFieldWithCounterAndClear(gcaProjectField))

        builder.addSeparator()
        builder.addVerticalGap(JBUI.scale(verticalGap))

        builder.addComponent(JBLabel("MCP (Model Context Protocol) Configuration"))
        builder.addVerticalGap(JBUI.scale(5))

        builder.addLabeledComponent(JBLabel("GitHub Token:"), createApiFieldWithClear(githubTokenField))
        builder.addLabeledComponent(JBLabel("GitLab Token:"), createApiFieldWithClear(gitlabTokenField))
        builder.addLabeledComponent(JBLabel("Jira Token:"), createApiFieldWithClear(jiraTokenField))

        val formPanel = builder.panel

        val mainPanel = JPanel(BorderLayout()).apply {
            border = JBUI.Borders.empty(10)
            add(formPanel, BorderLayout.NORTH)
            add(Box.createVerticalGlue(), BorderLayout.CENTER)
            alignmentX = Component.LEFT_ALIGNMENT
        }

        return mainPanel
    }

    fun saveSettings() {
        properties.setValue(ConfigurationKeys.GEMINI_API_KEY, String(geminiField.password).trim())
        properties.setValue(ConfigurationKeys.GROQ_API_KEY, String(groqField.password).trim())

        properties.setValue(ConfigurationKeys.COMMIT_PREFIX_REGEX, regexField.text.trim())
        properties.setValue(ConfigurationKeys.COMMIT_ADDITIONAL_PREFIX, extraPrefixField.text.trim())

        properties.setValue(ConfigurationKeys.CLI_GIT_PATH, geminiCliPathField.text.trim())
        properties.setValue(ConfigurationKeys.CLI_SHELL_PATH, gcaProjectField.text.trim())

        properties.setValue(ConfigurationKeys.GITHUB_TOKEN, String(githubTokenField.password).trim())
        properties.setValue(ConfigurationKeys.GITLAB_TOKEN, String(gitlabTokenField.password).trim())
        properties.setValue(ConfigurationKeys.JIRA_TOKEN, String(jiraTokenField.password).trim())
    }
}