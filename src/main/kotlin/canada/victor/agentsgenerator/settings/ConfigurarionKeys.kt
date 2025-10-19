package canada.victor.agentsgenerator.settings

/**
 * Centralizes all static keys used for storing form answers
 * and persistent configurations (API Keys, Git Prefixes) in PropertiesComponent.
 */
object ConfigurationKeys {
    // --- Form Response Keys (AGENTS.md) ---
    const val UI_TYPE = "UI Type"
    const val PRESENTATION_PATTERN = "Presentation Pattern"
    const val DI_LIBRARY = "DI Library"
    const val TEST_LIBRARY = "Test Library"
    const val GRADLE_TYPE = "Gradle Type"
    const val DATA_ARCHITECTURE = "Data Architecture"
    const val NAVIGATION_LIBRARY = "Navigation Library"
    const val STATE_MANAGEMENT = "State Management"
    const val ADDITIONAL_INFO = "Additional Information"

    // --- Persistent Configuration Keys (CommitsGeneratorToolWindow & SettingsToolWindow) ---
    const val GEMINI_API_KEY = "gemini_api_key"
    const val GROQ_API_KEY = "groq_api_key"

    // Stores the regular expression to extract the prefix from the branch name.
    const val COMMIT_PREFIX_REGEX = "commit_prefix_regex"

    // Stores an additional text prefix that is always added to the commit message.
    const val COMMIT_ADDITIONAL_PREFIX = "commit_additional_prefix"

    // Keys for CLI tool paths
    const val CLI_GIT_PATH = "agentsgenerator.cliGitPath"
    const val CLI_SHELL_PATH = "agentsgenerator.cliShellPath"

    // Keys for MCP Tokens
    const val GITHUB_TOKEN = "agentsgenerator.github_token"
    const val GITLAB_TOKEN = "agentsgenerator.gitlab_token"
    const val JIRA_TOKEN = "agentsgenerator.jira_token"
}