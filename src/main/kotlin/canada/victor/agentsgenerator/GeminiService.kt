package canada.victor.agentsgenerator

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
    private const val FILE_SAVED = "✅ AGENTS.md successfully generated in the project root."
    private const val SUCCESS_TITLE = "Success"
    private const val JSON_REQUEST = "➡️ JSON request to Gemini:\n"
    private const val API_ERROR = "Gemini API error"
    private const val SYSTEM_INSTRUCTION_TEXT =
        "You are an expert assistant in Android development and architectural documentation. Your response must be purely the Markdown content for the AGENTS.md file, without any conversational preamble or surrounding JSON structure."

    // --- Data Classes ---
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

    // --- Función principal (suspend) ---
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
                    "Error"
                )
            }
            throw e
        }
    }

    // --- Llamada suspend a la API ---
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
            val fullError = "$API_ERROR ($responseCode): ${errorMsg ?: "No details"}"
            LOG.error(fullError)
            logCallback?.invoke("❌ $fullError")
            throw Exception(fullError)
        }

        val responseText = connection.inputStream.bufferedReader().use { it.readText() }
        LOG.info("⬅️ Gemini JSON response:\n$responseText")
        logCallback?.invoke("⬅️ Gemini JSON response:\n$responseText")

        val response = json.decodeFromString(GeminiResponse.serializer(), responseText)
        response.candidates.firstOrNull()?.content?.parts?.joinToString("") { it.text }
            ?: "Error: empty response"
    }

    // --- Guardado en archivo ---
    private fun writeToFile(
        project: Project,
        content: String,
        logCallback: ((String) -> Unit)? = null
    ) {
        val file = File(project.basePath, "AGENTS.md")
        file.writeText(content)

        UIUtil.invokeLaterIfNeeded {
            Messages.showInfoMessage(project, FILE_SAVED, SUCCESS_TITLE)
            logCallback?.invoke(FILE_SAVED)
        }
    }
}