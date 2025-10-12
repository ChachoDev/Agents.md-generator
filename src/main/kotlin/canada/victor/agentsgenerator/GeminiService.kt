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
    data class GenerationConfig(val responseMimeType: String = "application/json")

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
            val prompt = buildPrompt(answers, technology)

            if (prompt.isNotBlank()) {
                LOG.info("🔗 Custom prompt merged successfully with AGENTS.md generator instructions.")
                logCallback?.invoke("🔗 Custom prompt merged successfully with AGENTS.md generator instructions.")
            }

            LOG.info("$PROMPT_SENT$prompt")
            logCallback?.invoke("$PROMPT_SENT$prompt")

            val generatedContent = callGeminiApi(prompt, apiKey, logCallback)

            LOG.info("$RESPONSE_RECEIVED$generatedContent")
            logCallback?.invoke("$RESPONSE_RECEIVED$generatedContent")

            // Añadir información adicional si existe
            val additionalInfo =
                answers["Additional Information"] ?: answers["Información Adicional"]
            val finalContent = if (!additionalInfo.isNullOrBlank()) {
                "$generatedContent\n\n## Additional Information\n$additionalInfo"
            } else generatedContent

            writeToFile(project, finalContent, logCallback)
            finalContent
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

    // --- Construcción del prompt ---
    private fun buildPrompt(answers: Map<String, String>, technology: String): String {
        val dataArchitecture =
            answers["Data Architecture (Clean Architecture Hexagonal Architecture Repository Pattern)"]
                ?: "Not specified"

        return """
🐔🐔 AGENTS.md Generator 🐔🐔

Language: English
Technology: $technology
Main Stack: ${answers["DI Library (Hilt Koin Dagger Kodein)"]} (DI), ${answers["UI Type (XML Compose)"]} (UI), ${answers["Presentation Pattern (MVP MVI MVVM MVC)"]} (presentation), ${answers["Test Library (Mockito MockK Truth Kotest Robolectric)"]} (tests)

Instructions for AI:
Generate a comprehensive AGENTS.md file in Markdown for an Android project.
Include all necessary sections with clear subtitles, explanations, and Kotlin code examples.
The AGENTS.md must reflect **best practices** in Android development, including architecture, design patterns, testing, state management, navigation, and Gradle setup.
- Follow principles such as **SOLID**, **KISS**, **YAGNI**, and modular, maintainable code.
- Include guidance for handling multiple API levels using **if** or **when** statements where appropriate.
- Ensure all libraries used are the **latest stable versions** and reference official documentation, Compose guides, and trusted sites like StackOverflow.
- Provide recommendations for code readability, scalability, and performance.
- Include examples of common Android components: ViewModels, LiveData/StateFlow, Navigation Compose, DI usage, and unit testing with MockK.
- Suggest when to use repository pattern, clean architecture layers, and how to structure packages effectively.
- Explain key concepts, trade-offs, and potential pitfalls for junior and senior developers.
- Include a companion object example at the end of the file if needed.

Dependencies:
DI: ${answers["DI Library (Hilt Koin Dagger Kodein)"]}
UI: ${answers["UI Type (XML Compose)"]}
Presentation pattern: ${answers["Presentation Pattern (MVP MVI MVVM MVC)"]}
Unit tests: ${answers["Test Library (Mockito MockK Truth Kotest Robolectric)"]}
State management: ${answers["State Management (Jetpack ViewModel LiveData StateFlow ReKotlin)"]}
Navigation: ${answers["Navigation Library (Jetpack Navigation Component Navigation Compose)"]}
Data architecture: $dataArchitecture
Gradle files: ${answers["Gradle Type (Groovy DSL Kotlin DSL)"]}

Metadata:
Automatically generated by AGENTS.md Generator

Generate a complete AGENTS.md file for an Android project using these answers:

UI Type: ${answers["UI Type (XML Compose)"]}
Presentation Pattern: ${answers["Presentation Pattern (MVP MVI MVVM MVC)"]}
DI Library: ${answers["DI Library (Hilt Koin Dagger Kodein)"]}
Test Library: ${answers["Test Library (Mockito MockK Truth Kotest Robolectric)"]}
Gradle Type: ${answers["Gradle Type (Groovy DSL Kotlin DSL)"]}
Data Architecture: ${answers["Data Architecture (Clean Architecture Hexagonal Architecture Repository Pattern)"]}
Navigation Library: ${answers["Navigation Library (Jetpack Navigation Component Navigation Compose)"]}
State Management: ${answers["State Management (Jetpack ViewModel LiveData StateFlow ReKotlin)"]}
Additional Information: ${answers["Información Adicional"] ?: ""}

Requirements:
- Include all sections with clear subtitles and Kotlin code examples.
- Use SOLID, KISS, YAGNI, and modular, maintainable code.
- Show examples with if/when for different API levels.
- Always use the latest stable version of libraries, referencing official docs, Compose guides, and StackOverflow.
- Include examples for ViewModels, LiveData/StateFlow, Navigation Compose, DI, and unit testing with MockK.
- Recommend package structure, repository pattern, clean architecture layers.
- Include companion object at the end if needed.

You are an expert assistant in Android development and architectural documentation. Produce only Markdown content for AGENTS.md.
""".trimIndent()
    }

    // --- Llamada suspend a la API ---
    private suspend fun callGeminiApi(
        prompt: String,
        apiKey: String,
        logCallback: ((String) -> Unit)? = null
    ): String = withContext(Dispatchers.IO) {
        val url = URI(API_BASE_URL).toURL()
        val connection = (url.openConnection() as HttpURLConnection).apply {
            requestMethod = "POST"
            doOutput = true
            setRequestProperty("Content-Type", "application/json")
            setRequestProperty("x-goog-api-key", apiKey)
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
        response.candidates.firstOrNull()?.content?.parts?.joinToString("\n") { it.text }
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
