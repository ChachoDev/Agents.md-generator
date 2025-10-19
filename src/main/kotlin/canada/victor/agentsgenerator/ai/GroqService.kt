package canada.victor.agentsgenerator.ai

import canada.victor.agentsgenerator.md.PromptBuilder
import com.intellij.openapi.diagnostic.Logger
import com.intellij.openapi.project.Project
import com.intellij.openapi.ui.Messages
import com.intellij.util.ui.UIUtil
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.File
import java.net.HttpURLConnection
import java.net.URI
import java.nio.charset.StandardCharsets

object GroqService {

    private val LOG = Logger.getInstance(GroqService::class.java)
    private val json = Json { prettyPrint = true; ignoreUnknownKeys = true }

    private const val PROMPT_SENT = "➡️ Prompt sent to Groq:\n"
    private const val RESPONSE_RECEIVED = "⬅️ Response received from Groq:\n"
    private const val JSON_REQUEST = "➡️ JSON request to Groq:\n"
    private const val API_ERROR = "Groq API error"
    private const val FILE_SAVED_MESSAGE = "AGENTS.md successfully generated in the project root."
    private const val SUCCESS_TITLE = "Success"
    private const val SYSTEM_INSTRUCTION = "You are an expert assistant in Android development and architectural documentation. Produce only Markdown content or concise Git commit messages depending on the prompt."
    private const val GROQ_MODEL = "llama-3.3-70b-versatile"

    // --- Data Classes for API interaction ---
    @Serializable
    data class Message(val role: String, val content: String)

    @Serializable
    data class GroqRequest(
        val model: String,
        val messages: List<Message>,
        val temperature: Double = 0.5,
        val max_tokens: Int = 4096,
        val top_p: Double = 1.0,
        val stream: Boolean = false
    )

    @Serializable
    data class Choice(val message: Message)

    @Serializable
    data class GroqResponse(val choices: List<Choice>)

    /**
     * Utility function to obfuscate the API key for logging purposes.
     */
    private fun obfuscateApiKey(key: String): String {
        return if (key.length > 8) {
            "${key.substring(0, 4)}...${key.substring(key.length - 4)}"
        } else {
            "***"
        }
    }

    /**
     * Main suspend function to generate the AGENTS.md file content.
     */
    suspend fun generateAgentsMd(
        project: Project,
        answers: Map<String, String>,
        apiKey: String,
        technology: String,
        logCallback: ((String) -> Unit)? = null
    ): String = withContext(Dispatchers.IO) {
        try {
            val prompt = PromptBuilder.build(answers, technology)
            logCallback?.invoke("🔗 Custom prompt merged successfully with AGENTS.md generator instructions.")

            LOG.info("$PROMPT_SENT$prompt")
            logCallback?.invoke("$PROMPT_SENT$prompt")

            val generatedContent = callGroqApi(prompt, apiKey, logCallback)

            LOG.info("$RESPONSE_RECEIVED$generatedContent")
            logCallback?.invoke("$RESPONSE_RECEIVED$generatedContent")

            writeToFile(project, generatedContent, logCallback)
            generatedContent
        } catch (e: Exception) {
            LOG.error("❌ Error generating AGENTS.md: ${e.message}", e)
            withContext(Dispatchers.Main) {
                Messages.showErrorDialog(
                    project,
                    "Error generating AGENTS.md: ${e.message}",
                    "Generation Error"
                )
            }
            throw e
        }
    }

    /**
     * Function to generate a concise Git commit message based on modified files (diffs).
     * @param files Contains a single element: the detailed prompt with all diffs.
     */
    suspend fun generateCommitMessageFromFiles(
        project: Project,
        apiKey: String,
        files: List<String>
    ): String = withContext(Dispatchers.IO) {
        try {
            // The prompt already comes pre-formatted with instructions and diffs.
            val diffPrompt =
                files.firstOrNull() ?: throw IllegalArgumentException("Diff prompt is empty.")

            LOG.info("$PROMPT_SENT$diffPrompt")

            val response = callGroqApi(diffPrompt, apiKey)

            LOG.info("$RESPONSE_RECEIVED$response")
            return@withContext response.trim()
        } catch (e: Exception) {
            LOG.error("❌ Error generating commit message: ${e.message}", e)
            withContext(Dispatchers.Main) {
                Messages.showErrorDialog(
                    project,
                    "Error generating commit message: ${e.message}",
                    "Commit Message Error"
                )
            }
            throw e
        }
    }

    /**
     * Suspend call to the Groq API to fetch content based on the prompt.
     */
    private suspend fun callGroqApi(
        prompt: String,
        apiKey: String,
        logCallback: ((String) -> Unit)? = null
    ): String = withContext(Dispatchers.IO) {
        val url = URI("https://api.groq.com/openai/v1/chat/completions").toURL()
        val connection = (url.openConnection() as HttpURLConnection).apply {
            requestMethod = "POST"
            doOutput = true
            setRequestProperty("Content-Type", "application/json")
            // Pass the API key in the Authorization header.
            setRequestProperty("Authorization", "Bearer $apiKey")
        }

        val request = GroqRequest(
            model = GROQ_MODEL,
            messages = listOf(
                Message("system", SYSTEM_INSTRUCTION),
                Message("user", prompt)
            )
        )

        val body = json.encodeToString(request)
        LOG.info("$JSON_REQUEST$body")
        logCallback?.invoke("$JSON_REQUEST$body")

        connection.connectTimeout = 90000
        connection.readTimeout = 90000
        connection.outputStream.use { os -> os.write(body.toByteArray(StandardCharsets.UTF_8)) }

        val responseCode = connection.responseCode
        if (responseCode != HttpURLConnection.HTTP_OK) {
            val errorMsg = connection.errorStream?.bufferedReader()?.use { it.readText() }
            val fullError = "$API_ERROR ($responseCode): ${errorMsg ?: "No details"}"

            LOG.error(fullError)
            logCallback?.invoke("❌ $fullError")
            throw Exception(fullError)
        }

        val responseText = connection.inputStream.bufferedReader().use { it.readText() }
        LOG.info("⬅️ Groq JSON response:\n$responseText")
        logCallback?.invoke("⬅️ Groq JSON response:\n$responseText")

        // Parse the JSON response structure to extract the text content
        val response = json.decodeFromString(GroqResponse.serializer(), responseText)
        response.choices.firstOrNull()?.message?.content ?: "Error: empty response"
    }

    /**
     * Writes the generated Markdown content to AGENTS.md in the project root.
     */
    private fun writeToFile(
        project: Project,
        content: String,
        logCallback: ((String) -> Unit)? = null
    ) {
        val file = File(project.basePath, "AGENTS.md")
        file.writeText(content)

        UIUtil.invokeLaterIfNeeded {
            Messages.showInfoMessage(project, FILE_SAVED_MESSAGE, SUCCESS_TITLE)
            logCallback?.invoke("✅ $FILE_SAVED_MESSAGE")
        }
    }
}