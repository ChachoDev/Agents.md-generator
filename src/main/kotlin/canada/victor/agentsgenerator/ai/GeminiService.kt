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

object GeminiService {

    private val LOG = Logger.getInstance(GeminiService::class.java)
    private val json = Json { prettyPrint = true; ignoreUnknownKeys = true }

    private const val MODEL_NAME = "gemini-2.5-flash"
    private const val API_BASE_URL =
        "https://generativelanguage.googleapis.com/v1beta/models/$MODEL_NAME:generateContent"

    private const val PROMPT_SENT = "➡️ Prompt sent to Gemini:\n"
    private const val RESPONSE_RECEIVED = "⬅️ Response received from Gemini:\n"
    private const val FILE_SAVED_MESSAGE = "AGENTS.md successfully generated in the project root."
    private const val SUCCESS_TITLE = "Success"
    private const val JSON_REQUEST = "➡️ JSON request to Gemini:\n"
    private const val SYSTEM_INSTRUCTION_TEXT =
        "You are an expert assistant in Android development and architectural documentation. Your response must be purely the Markdown content for the AGENTS.md file, without any conversational preamble or surrounding JSON structure. For commit message generation, provide only the final commit message text."

    // --- Data Classes for API interaction ---
    @Serializable
    data class Part(val text: String)

    @Serializable
    data class Message(val role: String, val parts: List<Part>)

    @Serializable
    data class SystemInstruction(val parts: List<Part>)

    @Serializable
    data class GenerationConfig(val responseMimeType: String = "text/plain")

    @Serializable
    data class GeminiRequest(
        val contents: List<Message>,
        val systemInstruction: SystemInstruction,
        val generationConfig: GenerationConfig
    )

    @Serializable
    data class GeminiResponse(val candidates: List<Candidate>) {
        @Serializable
        data class Candidate(val content: Content) {
            @Serializable
            data class Content(val parts: List<Part>)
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

            val generatedContent = callGeminiApi(prompt, apiKey, logCallback)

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
     * Function to generate a concise Git commit message based on file diffs.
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

            val response = callGeminiApi(diffPrompt, apiKey)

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
     * Suspend call to the Gemini API to fetch content based on the prompt.
     */
    private suspend fun callGeminiApi(
        prompt: String,
        apiKey: String,
        logCallback: ((String) -> Unit)? = null
    ): String = withContext(Dispatchers.IO) {
        val url = URI("$API_BASE_URL?key=$apiKey").toURL()
        val connection = (url.openConnection() as HttpURLConnection).apply {
            requestMethod = "POST"
            doOutput = true
            setRequestProperty("Content-Type", "application/json")
        }

        // Use the general system instruction for the AI's role.
        val systemInstruction = SystemInstruction(parts = listOf(Part(SYSTEM_INSTRUCTION_TEXT)))
        val userMessage = Message(role = "user", parts = listOf(Part(prompt)))
        val request = GeminiRequest(
            contents = listOf(userMessage),
            systemInstruction = systemInstruction,
            generationConfig = GenerationConfig()
        )

        val body = json.encodeToString(request)
        LOG.info("$JSON_REQUEST$body")
        logCallback?.invoke("$JSON_REQUEST$body")

        connection.connectTimeout = 90000
        connection.readTimeout = 90000
        connection.outputStream.use { it.write(body.toByteArray(StandardCharsets.UTF_8)) }

        val responseCode = connection.responseCode
        if (responseCode != HttpURLConnection.HTTP_OK) {
            val errorMsg = connection.errorStream?.bufferedReader()?.use { it.readText() }
            val apiError = "Gemini API error ($responseCode): ${errorMsg ?: "No details"}"
            LOG.error(apiError)
            logCallback?.invoke("❌ $apiError")
            throw Exception(apiError)
        }

        val responseText = connection.inputStream.bufferedReader().use { it.readText() }
        LOG.info("⬅️ Gemini JSON response:\n$responseText")
        logCallback?.invoke("⬅️ Gemini JSON response:\n$responseText")

        // Parse the JSON response structure to extract the text content
        val response = json.decodeFromString(GeminiResponse.serializer(), responseText)
        response.candidates.firstOrNull()?.content?.parts?.joinToString("") { it.text }
            ?: "Error: empty response"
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