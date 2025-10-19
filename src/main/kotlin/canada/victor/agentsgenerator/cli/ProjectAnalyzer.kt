package canada.victor.agentsgenerator.cli

import com.google.gson.Gson
import com.intellij.openapi.project.Project
import javax.swing.JTextArea


object ProjectAnalyzer {

    // Define the exact prompt used for code analysis.
    // This prompt must be passed to the Gemini CLI executable.
    private const val GEMINI_ANALYSIS_PROMPT = """
        Analyze this software project IN DEPTH at the path: __PROJECT_PATH__. 
        For each feature, provide a brief description. 
        Return ONLY a valid JSON with the exact following structure:

        {
          "name": "<project name>",
          "summary": "<summary>",
          "features": ["<feature1>", ...],
          "language": "<language>",
          "language_description": "<brief description of language usage>",
          "code_style": "<style guide>",
          "code_style_description": "<brief description of code style>",
          "libraries": [{"name": "<library1>", "reason": "<why/what for>"}, ...],
          "architecture": "<architecture>",
          "architecture_description": "<brief description of the architectural approach>"
        }

        IMPORTANT: Return ONLY the valid JSON, with no additional text.
    """

    /**
     * Analyzes an existing project by running the Gemini CLI tool and parsing the JSON response.
     */
    fun analyzeExistingProject(project: Project, log: JTextArea): ProjectData? {
        val projectPath = project.basePath ?: return null

        // 1. Replace the path placeholder in the prompt
        val finalPrompt = GEMINI_ANALYSIS_PROMPT.replace("__PROJECT_PATH__", projectPath)

        // 2. Execute the Gemini command
        log.append("🔄 Launching code analysis with Gemini CLI...\n")

        // Arguments for the Gemini CLI command (assuming 'chat' or similar command)
        val geminiArgs = listOf(
            "chat",
            finalPrompt
        )

        // Execute the command with the project path as working directory
        val output = GeminiCliExecutor.executeCommand(
            args = geminiArgs,
            workingDir = projectPath
        )

        if (output.exitCode != 0) {
            log.append("❌ Gemini CLI Execution Error (Code ${output.exitCode}).\n")
            log.append("Stderr: ${output.stderr}\n")
            return null
        }

        val geminiResponse = output.stdout
        log.append("✅ Gemini analysis received. Parsing...\n")

        // 3. Parse the JSON response
        try {
            // Clean the response to ensure it only contains valid JSON
            val cleanJson = extractJsonFromResponse(geminiResponse)

            val gson = Gson()
            // Note: ProjectData class fields must be renamed to match the English JSON keys (e.g., 'name', 'libraries').
            // Assuming ProjectData is updated elsewhere to match the expected JSON structure.
            val analysisData = gson.fromJson(cleanJson, ProjectData::class.java)

            // Inject the real project path before returning
            return analysisData.copy(path = projectPath)
        } catch (e: Exception) {
            log.append("❌ Error parsing Gemini JSON: ${e.message}\n")
            log.append("Raw response: $geminiResponse\n")
            return null
        }
    }

    /**
     * Helper function to clean the Gemini output, which sometimes includes extra text.
     */
    private fun extractJsonFromResponse(response: String): String {
        // Find the first '{' and the last '}' to isolate the JSON block.
        val startIndex = response.indexOf('{')
        val endIndex = response.lastIndexOf('}')

        return if (startIndex != -1 && endIndex != -1 && endIndex > startIndex) {
            response.substring(startIndex, endIndex + 1)
        } else {
            // Return raw response if extraction fails; the parser will handle the failure downstream.
            response
        }
    }
}