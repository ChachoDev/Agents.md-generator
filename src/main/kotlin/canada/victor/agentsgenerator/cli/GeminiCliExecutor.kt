package canada.victor.agentsgenerator.cli

import com.intellij.execution.ExecutionException
import com.intellij.execution.configurations.GeneralCommandLine
import com.intellij.execution.process.ProcessOutput
import com.intellij.execution.util.ExecUtil
import java.nio.charset.StandardCharsets

/**
 * Utility object for executing external commands related to the Gemini CLI.
 */
object GeminiCliExecutor {

    // The stable path for the Homebrew-installed 'gemini' executable.
    private const val CLI_EXECUTABLE_PATH = "/opt/homebrew/bin/gemini"

    /**
     * Executes a command using the 'gemini' CLI tool.
     */
    fun executeCommand(
        args: List<String>,
        workingDir: String? = null,
        logger: LogConsumer? = null
    ): ProcessOutput {
        val TIMEOUT_MS = 60000 // 60 seconds

        val fullCommand = listOf(CLI_EXECUTABLE_PATH) + args

        logger?.invoke("-> Executing command: ${fullCommand.joinToString(" ")}\n")

        try {
            val commandLine = GeneralCommandLine(CLI_EXECUTABLE_PATH).apply {
                // Injects the environment variable to force the CLI to use gcloud credentials (GCA).
                environment["GOOGLE_GENAI_USE_GCA"] = "true"

                addParameters(args)
                if (workingDir != null) {
                    setWorkDirectory(workingDir)
                }
                charset = StandardCharsets.UTF_8
            }

            val output = ExecUtil.execAndGetOutput(commandLine, TIMEOUT_MS)

            logger?.invoke("<- Command Output (STDOUT):\n${output.stdout.trim()}\n")
            if (output.exitCode != 0 || output.stderr.isNotEmpty()) {
                logger?.invoke("<- Command Error (STDERR/Exit Code ${output.exitCode}):\n${output.stderr.trim()}\n")
            }

            return output
        } catch (e: ExecutionException) {
            // Suggest installation via Homebrew if execution fails.
            val installCommand = "brew install gemini-cli"
            val errorMsg = """
                |❌ EXECUTION ERROR: Could not run the Gemini CLI tool. 
                |Please ensure the 'gemini-cli' tool is installed and accessible.
                |
                |Suggested command to install (macOS/Homebrew): 
                |    $installCommand
                |
                |Detailed technical error: ${e.message}
            """.trimMargin()

            logger?.invoke(errorMsg)
            return ProcessOutput(-1).apply {
                appendStderr(errorMsg)
            }
        }
    }
}