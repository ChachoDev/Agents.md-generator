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

object GroqService {

    private val LOG = Logger.getInstance(GroqService::class.java)
    private val json = Json { prettyPrint = true; ignoreUnknownKeys = true }

    private const val PROMPT_SENT = "➡️ Prompt sent to Groq:\n"
    private const val RESPONSE_RECEIVED = "⬅️ Response received from Groq:\n"
    private const val JSON_REQUEST = "➡️ JSON request to Groq:\n"
    private const val API_ERROR = "Groq API error"
    private const val FILE_SAVED = "✅ AGENTS.md successfully generated in the project root."
    private const val SUCCESS_TITLE = "Success"

    // --- Data Classes ---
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

    // --- Función principal suspend ---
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
                    "Error"
                )
            }
            throw e
        }
    }

    // --- Llamada suspend a la API de Groq ---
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
            setRequestProperty("Authorization", "Bearer $apiKey")
        }

        val request = GroqRequest(
            model = "llama-3.3-70b-versatile",
            messages = listOf(
                Message(
                    "system",
                    "You are an expert assistant in Android development and architectural documentation. Produce only Markdown content for AGENTS.md."
                ),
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

        val response = json.decodeFromString(GroqResponse.serializer(), responseText)
        response.choices.firstOrNull()?.message?.content ?: "Error: empty response"
    }

    // --- Escritura segura del archivo ---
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