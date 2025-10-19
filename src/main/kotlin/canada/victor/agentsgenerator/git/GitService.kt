package canada.victor.agentsgenerator.git

import com.intellij.openapi.project.Project
import java.io.File
import java.io.IOException
import java.util.concurrent.TimeUnit

/**
 * Service dedicated to executing Git commands and parsing their output.
 */
object GitService {

    /**
     * Executes a Git command in the project root directory and captures the output.
     */
    private fun runGitCommand(project: Project, vararg args: String): String {
        return try {
            val process = ProcessBuilder("git", *args)
                .directory(File(project.basePath ?: "."))
                .redirectErrorStream(true)
                .start()

            // Wait a maximum of 5 seconds for non-interactive commands
            val finished = process.waitFor(5, TimeUnit.SECONDS)

            return if (finished) {
                process.inputStream.bufferedReader().readText().trim()
            } else {
                process.destroyForcibly()
                "Error running git: Timeout executing command."
            }
        } catch (e: IOException) {
            "Error running git: Git not found or command failed (${e.message})."
        }
    }

    /**
     * Loads modified files using 'git status --porcelain' and maps them to GitFile objects.
     */
    fun loadModifiedFiles(project: Project): List<GitFile> {
        val statusOutput = runGitCommand(project, "status", "--porcelain")

        if (statusOutput.startsWith("Error")) {
            return listOf(GitFile(statusOutput, "!!", false, false)) // Return the error
        }

        if (statusOutput.isEmpty()) {
            return emptyList()
        }

        return statusOutput.lines()
            .filter { it.isNotBlank() }
            .map { line ->
                val statusCode = line.substring(0, 2)
                val fileName = line.drop(3).trim()
                // Check if the file is staged (X != ' ' and X != '?')
                val staged = statusCode[0] != ' ' && statusCode[0] != '?'

                GitFile(fileName, statusCode, staged)
            }
    }

    /**
     * Gets the 'git diff' content for a selected file.
     * Uses 'git show' if staged, otherwise uses 'git diff'.
     */
    fun getFileDiffContent(project: Project, file: GitFile): String {
        // For untracked files ('??'), there's no Git diff, so we just read the content.
        if (file.status.trim() == "??") {
            return try {
                // Limit content for safety
                File(project.basePath, file.name).readText().take(2000)
            } catch (e: Exception) {
                "Error: Could not read untracked file content."
            }
        }

        // For files in staging (Git index) or modified but not staged (working tree)
        val command = if (file.staged) {
            // Content in staging (already added)
            arrayOf("show", ":${file.name}")
        } else {
            // Modified content but not staged
            arrayOf("diff", "--", file.name)
        }

        val diff = runGitCommand(project, *command)

        if (diff.startsWith("Error")) {
            return "Error: Failed to get Git diff: $diff"
        }

        // Clean up the diff header to avoid wasting tokens on irrelevant metadata
        return diff.lines()
            .dropWhile { it.startsWith("diff") || it.startsWith("index") || it.startsWith("---") || it.startsWith("+++") }
            .joinToString("\n")
            .take(5000) // Limit the total length of the diff
    }

    /**
     * Executes 'git rev-parse --abbrev-ref HEAD' to get the current branch name.
     */
    fun getBranchName(project: Project): String =
        runGitCommand(project, "rev-parse", "--abbrev-ref", "HEAD")

    /**
     * Adds a file to the staging area.
     */
    fun stageFile(project: Project, fileName: String): String =
        runGitCommand(project, "add", fileName)

    /**
     * Performs a commit with the given message.
     */
    fun performCommit(project: Project, message: String): String =
        runGitCommand(project, "commit", "-m", message)
}