package canada.victor.agentsgenerator

import com.intellij.ide.util.PropertiesComponent
import com.intellij.openapi.project.Project
import com.intellij.ui.components.JBLabel
import com.intellij.ui.components.JBPasswordField
import com.intellij.ui.components.JBTextField
import com.intellij.util.ui.FormBuilder
import com.intellij.util.ui.JBUI
import java.awt.*
import javax.swing.*
import javax.swing.text.AbstractDocument
import javax.swing.text.DocumentFilter
import javax.swing.event.DocumentEvent
import javax.swing.event.DocumentListener
import javax.swing.plaf.LayerUI
import javax.swing.JLayer
import javax.swing.text.AttributeSet

private const val MAX_CHARS = 100
private const val MAX_WIDTH_PX = 300

class SettingsToolWindow(private val project: Project) {

    private val properties = PropertiesComponent.getInstance(project)

    // JBPasswordField is used for UI obfuscation. Content is retrieved as String for storage.
    private val geminiField = JBPasswordField().apply { text = properties.getValue("gemini_api_key", "") }
    private val groqField = JBPasswordField().apply { text = properties.getValue("groq_api_key", "") }

    private val regexField = JBTextField(properties.getValue("commit_prefix_text", ""))

    private val extraPrefixField = JBTextField(properties.getValue("commit_additional_prefix", ""))

    init {
        setupFieldWithLimit(regexField)
        setupFieldWithLimit(extraPrefixField)
    }

    /**
     * Sets up DocumentFilter to limit text input and DocumentListener to repaint the counter.
     */
    private fun setupFieldWithLimit(field: JBTextField) {
        val doc = field.document as AbstractDocument

        // Listener to force JLayer repaint on every change (including deletion)
        val layerUpdater = object : DocumentListener {
            private fun updateLayer() {
                (field.parent as? JLayer<*>)?.view?.repaint()
            }
            override fun insertUpdate(e: DocumentEvent?) = updateLayer()
            override fun removeUpdate(e: DocumentEvent?) = updateLayer()
            override fun changedUpdate(e: DocumentEvent?) = updateLayer()
        }
        field.document.addDocumentListener(layerUpdater)

        // DocumentFilter to limit length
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

    /**
     * Creates a panel with width limitation for non-API fields (with counter).
     */
    private fun createFieldWithCounterAndClear(field: JBTextField): JPanel {
        val panel = JPanel(BorderLayout(5, 0))

        // JLayer to draw the character counter inside the field
        val layer = JLayer(field, object : LayerUI<JBTextField>() {
            override fun paint(g: Graphics, c: JComponent) {
                super.paint(g, c)

                val textField = (c as JLayer<*>).view as? JBTextField ?: return

                val text = textField.text
                val remaining = MAX_CHARS - text.length

                // Counter drawing configuration
                g.color = Color.GRAY
                g.font = g.font.deriveFont(10f)

                val fm = g.fontMetrics
                val str = "$remaining/$MAX_CHARS"

                // Calculate position (Right-aligned, near the bottom edge)
                val margin = 5
                val x = textField.width - fm.stringWidth(str) - margin
                val y = textField.height - fm.descent - 2

                g.drawString(str, x, y)
            }
        })

        // JLayer goes in the CENTER of the BorderLayout.
        panel.add(layer, BorderLayout.CENTER)

        // The clear button goes to the EAST, maintaining its fixed size.
        val clearButton = JButton("❌").apply {
            margin = JBUI.insets(0)
            preferredSize = Dimension(25, field.preferredSize.height)
            addActionListener { field.text = "" }
        }
        panel.add(clearButton, BorderLayout.EAST)

        // Apply size limitation (300px)
        val height = field.preferredSize.height
        val fixedSize = Dimension(MAX_WIDTH_PX, height)

        panel.preferredSize = fixedSize
        panel.maximumSize = fixedSize
        panel.alignmentX = Component.LEFT_ALIGNMENT

        return panel
    }

    /**
     * Creates a panel with width limitation for API Key fields (obfuscated and without a counter).
     */
    private fun createApiFieldWithClear(field: JBPasswordField): JPanel {
        val panel = JPanel(BorderLayout(5, 0))
        panel.add(field, BorderLayout.CENTER)

        // Get the height of the password field for the button
        val height = field.preferredSize.height

        val clearButton = JButton("❌").apply {
            margin = JBUI.insets(0)
            preferredSize = Dimension(25, height)
            addActionListener { field.text = "" }
        }
        panel.add(clearButton, BorderLayout.EAST)

        // Apply size limitation (300px)
        val fixedSize = Dimension(MAX_WIDTH_PX, height)

        panel.preferredSize = fixedSize
        panel.maximumSize = fixedSize
        panel.alignmentX = Component.LEFT_ALIGNMENT

        return panel
    }


    /**
     * Builds the main settings panel.
     */
    fun getPanel(): JPanel {
        // 1. Create the form builder.
        val formBuilder = FormBuilder.createFormBuilder()
            // Use createApiFieldWithClear for obfuscated fields (JBPasswordField)
            .addLabeledComponent(JBLabel("Gemini API Key:"), createApiFieldWithClear(geminiField), true)
            .addLabeledComponent(JBLabel("Groq API Key:"), createApiFieldWithClear(groqField), true)
            // Use createFieldWithCounterAndClear for fields with a counter (JBTextField)
            .addLabeledComponent(JBLabel("Regex prefix for commits:"), createFieldWithCounterAndClear(regexField), true)
            .addLabeledComponent(JBLabel("Add information at the beginning of commit:"), createFieldWithCounterAndClear(extraPrefixField), true)
            .panel.apply {
                // Ensure left alignment
                alignmentX = Component.LEFT_ALIGNMENT
            }

        // 2. Create the main panel with BorderLayout
        val mainPanel = JPanel(BorderLayout()).apply {
            border = JBUI.Borders.empty(10)

            // 3. Add the formPanel directly to the NORTH region of the BorderLayout.
            add(formBuilder, BorderLayout.NORTH)

            // 4. Add flexible space to the center to push content upwards.
            add(Box.createVerticalGlue(), BorderLayout.CENTER)
        }

        return mainPanel
    }

    fun saveSettings() {
        // Retrieve content as a Char array and convert to String for saving obfuscated fields
        properties.setValue("gemini_api_key", String(geminiField.password).trim())
        properties.setValue("groq_api_key", String(groqField.password).trim())

        properties.setValue("commit_prefix_text", regexField.text.trim())
        properties.setValue("commit_additional_prefix", extraPrefixField.text.trim())
    }
}