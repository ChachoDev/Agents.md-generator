package canada.victor.agentsgenerator.cli

import canada.victor.agentsgenerator.settings.ConfigurationKeys
import com.intellij.ide.util.PropertiesComponent
import com.intellij.openapi.fileChooser.FileChooser
import com.intellij.openapi.fileChooser.FileChooserDescriptor
import com.intellij.openapi.project.Project
import com.intellij.openapi.vfs.VirtualFile
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonPrimitive
import java.io.File

/**
 * Service responsible for managing the AI-driven project analysis workflow
 * by executing the globally installed Gemini CLI binary using its absolute path.
 */
class AiProjectService(private val project: Project) {

    private val jsonParser = Json { ignoreUnknownKeys = true; isLenient = true; prettyPrint = false }
    private val properties = PropertiesComponent.getInstance(project)

    private val geminiCliCommand: String
        get() = properties.getValue(ConfigurationKeys.CLI_GIT_PATH, "/opt/homebrew/bin/gemini")

    private val gcaProject: String
        get() = properties.getValue(ConfigurationKeys.CLI_SHELL_PATH, "license-gemini-code-assist-tds")

    private val useGca = "true"


    companion object {
        fun getInstance(project: Project): AiProjectService = project.getService(AiProjectService::class.java)
    }

    /**
     * Opens the file chooser dialog for the user to select the project directory.
     * Uses withContext(Dispatchers.Main) to ensure the FileChooser runs
     * synchronously on IntelliJ's Event Dispatch Thread (EDT).
     */
    suspend fun chooseProjectPath(logger: LogConsumer): String? {
        // We run the FileChooser call on the main UI Dispatcher (EDT).
        return withContext(Dispatchers.Main) {
            try {
                val descriptor = FileChooserDescriptor(
                    false, true, false, false, false, false
                ).apply {
                    title = "Select Project Directory"
                    description = "Choose the folder where documentation files will be generated."
                }
                // FileChooser.chooseFile runs safely and synchronously on the EDT.
                val chosenDir: VirtualFile? = FileChooser.chooseFile(descriptor, project, null)
                chosenDir?.path
            } catch (e: Exception) {
                // The logger works correctly here.
                logger("❌ Error opening file chooser: ${e.message}\n")
                null
            }
        }
    }

    private fun checkCliExistence(logger: LogConsumer): Boolean {
        logger("🛠️ Verifying 'gemini' binary accessibility at absolute path: $geminiCliCommand...\n")

        val geminiFile = File(geminiCliCommand)
        if (!geminiFile.exists() || !geminiFile.canExecute()) {
            logger("Error: 'gemini' binary not found or not executable at $geminiCliCommand.\n")
            return false
        }

        return try {
            val process = ProcessBuilder(geminiCliCommand, "--version")
                .redirectErrorStream(true)
                .start()
            val output = process.inputStream.bufferedReader().use { it.readText() }
            process.waitFor()
            if (process.exitValue() == 0) {
                logger("✅ 'gemini' binary verified. Detected version:\n$output\n")
                true
            } else {
                logger("Error: 'gemini' command failed to execute (code ${process.exitValue()}).\n")
                logger("Error Output:\n$output\n")
                false
            }
        } catch (e: Exception) {
            logger("Fatal error attempting to execute 'gemini': ${e.message}\n")
            false
        }
    }

    /**
     * Creates the .gemini/settings.json file if any MCP token is configured.
     */
    private fun createMcpSettingsFile(projectPath: String, logger: LogConsumer) {
        val githubToken = properties.getValue(ConfigurationKeys.GITHUB_TOKEN, "")
        val gitlabToken = properties.getValue(ConfigurationKeys.GITLAB_TOKEN, "")
        val jiraToken = properties.getValue(ConfigurationKeys.JIRA_TOKEN, "")

        if (githubToken.isBlank() && gitlabToken.isBlank() && jiraToken.isBlank()) {
            return // No tokens configured, so no file is needed.
        }

        val mcpServers = mutableListOf<String>()

        if (githubToken.isNotBlank()) {
            mcpServers.add("""
            "github": {
                "command": "npx",
                "args": ["-y", "@modelcontextprotocol/server-github"],
                "env": { "GITHUB_TOKEN": "$githubToken" }
            }
        """.trimIndent())
        }
        if (gitlabToken.isNotBlank()) {
            mcpServers.add("""
            "gitlab": {
                "command": "npx",
                "args": ["-y", "gitlab-mcp"],
                "env": { "GITLAB_TOKEN": "$gitlabToken" }
            }
        """.trimIndent())
        }
        if (jiraToken.isNotBlank()) {
            // Note: Jira token for MCP is typically the API Token.
            mcpServers.add("""
            "jira": {
                "command": "npx",
                "args": ["-y", "mcp-atlassian"],
                "env": { "ATLASSIAN_API_TOKEN": "$jiraToken" }
            }
        """.trimIndent())
        }

        val jsonContent = """
        {
            "mcpServers": {
                ${mcpServers.joinToString(",\n            ")}
            }
        }
        """.trimIndent()

        try {
            val geminiDir = File(projectPath, ".gemini")
            if (!geminiDir.exists()) {
                geminiDir.mkdir()
            }
            val settingsFile = File(geminiDir, "settings.json")
            settingsFile.writeText(jsonContent)
            logger("✅ MCP settings file created at: ${settingsFile.absolutePath}\n")
        } catch (e: Exception) {
            logger("❌ Error creating MCP settings file: ${e.message}\n")
        }
    }

    suspend fun startWorkflow(projectPath: String, name: String, summary: String, logger: LogConsumer) {
        logger("Starting SNG-INIT-AI workflow using Gemini CLI for project: $projectPath\n")

        if (!checkCliExistence(logger)) {
            logger("❌ Workflow aborted due to failed CLI check.\n")
            return
        }

        logger("Mode: Custom Path. Analyzing code with Gemini CLI...\n")

        val cliData: CliData? = analyzeProjectWithCli(projectPath, logger)

        if (cliData != null) {
            val isModular = cliData.architecture.contains("modular", ignoreCase = true)
            val inferredFramework = cliData.framework ?: cliData.libraries.find { it.contains("Compose", ignoreCase = true) }
                ?.let { "Jetpack Compose" }
            ?: if (cliData.architecture.contains("Android", ignoreCase = true)) "Android SDK" else null
            val improvedModulesPattern = Regex("module structure \\(([^)]+)\\)")
            val inferredModules = improvedModulesPattern.find(cliData.description)?.groupValues?.getOrNull(1)
                ?.split(',')
                ?.map { it.trim() }
                ?.filter { it.isNotEmpty() } ?: emptyList()

            val projectData = ProjectData(
                name = name,
                summary = summary,
                path = projectPath,
                language = cliData.language,
                framework = inferredFramework,
                architecture = ArchitectureData(
                    pattern = cliData.architecture,
                    is_modular = isModular,
                    modules = inferredModules
                ),
                libraries = cliData.libraries.map { descriptiveString ->
                    val parts = descriptiveString.split("(", limit = 2)
                    val name = parts[0].trim()
                    val description = if (parts.size > 1) parts[1].removeSuffix(")").trim() else null
                    Library(name = name, description = description)
                },
                buildTool = cliData.build_tool,
                versionControl = cliData.tools.find { it.contains("Git", ignoreCase = true) }
                    ?: cliData.tools.find { it.contains("version control", ignoreCase = true) },
                analyzedDescription = cliData.description
            )

            logger("✅ Project data collected. Generating files in $projectPath...\n")
            DocumentGenerator(logger).generate(projectData)
            createMcpSettingsFile(projectPath, logger) // Generate MCP file if tokens are set

            logger("✨ **Workflow completed successfully (Gemini CLI Used).** Data captured for: ${projectData.name}.\n")
        } else {
            logger("❌ Data collection or CLI analysis failed. Aborting generation.\n")
        }
    }

    private suspend fun analyzeProjectWithCli(projectPath: String, logger: LogConsumer): CliData? {
        val analysisPrompt = "Analyze the project structure at $projectPath (Kotlin/Android). Provide output strictly as a clean JSON object matching the CliData structure (language, architecture, libraries, build_tool, tools, description). Do not include any text outside the JSON block."
        val command = listOf(
            geminiCliCommand,
            analysisPrompt,
            "--model", "gemini-1.5-flash",
            "--output-format", "json"
        )

        logger("Executing command: ${command.joinToString(" ")}...\n")
        logger("Using GCA authentication with project: $gcaProject...\n")

        val processBuilder = ProcessBuilder(command)
            .directory(File(projectPath))
            .redirectErrorStream(true)
        processBuilder.environment()["GOOGLE_CLOUD_PROJECT"] = gcaProject
        processBuilder.environment()["GOOGLE_GENAI_USE_GCA"] = useGca

        val process = try {
            processBuilder.start()
        } catch (e: Exception) {
            logger("❌ Process Execution Error: ${e.message}\n")
            return null
        }

        val output = withContext(Dispatchers.IO) {
            process.inputStream.bufferedReader().use { it.readText() }
        }
        process.waitFor()

        if (process.exitValue() != 0) {
            logger("❌ Gemini CLI failed (Exit Code ${process.exitValue()}). Output:\n$output\n")
            return null
        }

        logger("✅ Gemini CLI executed successfully. Starting JSON deserialization...\n")

        val startIndex = output.indexOf('{')
        val endIndex = output.lastIndexOf('}')
        if (startIndex == -1 || endIndex == -1 || endIndex <= startIndex) {
            logger("❌ JSON Extraction Failure: Could not isolate a valid JSON block.")
            logger("Raw CLI Output (full):\n$output\n")
            return null
        }

        val rawOuterJsonString = output.substring(startIndex, endIndex + 1).trim()

        val resultCliData = runCatching {
            val outerJsonObject = jsonParser.decodeFromString<JsonObject>(rawOuterJsonString)
            val responseString = outerJsonObject["response"]?.jsonPrimitive?.content
                ?: throw IllegalStateException("Key 'response' not found or is null in CLI output.")
            val cleanJsonString = responseString
                .removePrefix("```json\n")
                .removeSuffix("\n```")
                .trim()
            logger("Clean CLI Data JSON extracted:\n$cleanJsonString\n")
            jsonParser.decodeFromString<CliData>(cleanJsonString)
        }.onFailure { e ->
            logger("❌ Final Deserialization/Extraction Error: ${e.message}\n")
            logger("Outer JSON String being processed:\n$rawOuterJsonString\n")
        }.getOrNull()

        if (resultCliData == null) {
            logger("❌ Critical: Data extraction or final deserialization failed. Aborting analysis.")
            return null
        }

        return resultCliData
    }
}