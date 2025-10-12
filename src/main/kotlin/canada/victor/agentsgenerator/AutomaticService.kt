package canada.victor.agentsgenerator

import com.intellij.openapi.project.Project

object AutomaticService {

    suspend fun generateAgentsMd(
        project: Project,
        answers: Map<String, String>,
        apiKey: String?,
        technology: String,
        logCallback: ((String) -> Unit)? = null
    ): String {
        val sb = StringBuilder()
        sb.append("Language: English\n")
        sb.append(
            "Main Stack: " +
                    "${answers["DI Library (Hilt Koin Dagger Kodein)"]} (DI), " +
                    "${answers["UI Type (XML Compose)"]} (UI), " +
                    "${answers["Presentation Pattern (MVP MVI MVVM MVC)"]} (presentation), " +
                    "${answers["Test Library (Mockito MockK Truth Kotest Robolectric)"]} (tests).\n"
        )
        sb.append("Coding conventions: classes in CamelCase, packages in lowercase, constants in SNAKE_CASE, test names using backticks.\n\n")

        sb.append("1. Executive summary\nThis document defines the architectural decisions, libraries, and coding rules required for the Android project.\n\n")

        sb.append("2. Core dependencies\n")
        sb.append(
            "DI: ${answers["DI Library (Hilt Koin Dagger Kodein)"]}\n" +
                    "UI: ${answers["UI Type (XML Compose)"]}\n" +
                    "Presentation pattern: ${answers["Presentation Pattern (MVP MVI MVVM MVC)"]}\n" +
                    "Unit tests: ${answers["Test Library (Mockito MockK Truth Kotest Robolectric)"]}\n"
        )
        sb.append(
            "State management / data flow: ${answers["State Management (Jetpack ViewModel LiveData StateFlow ReKotlin)"]}\n" +
                    "Navigation: ${answers["Navigation Library (Jetpack Navigation Component Navigation Compose)"]}\n"
        )
        val dataArch =
            answers["Data Architecture (Clean Architecture Hexagonal Architecture Repository Pattern)"]
        if (!dataArch.isNullOrBlank() && dataArch.lowercase() != "none") {
            sb.append("Data architecture: $dataArch\n")
        }
        sb.append("Gradle files: ${answers["Gradle Type (Groovy DSL Kotlin DSL)"]}\n\n")

        sb.append("3. Unit testing guidelines\n- @Before fun setup() and @After fun teardown() methods\n- Test functions using backticks\n\n")

        sb.append("4. Coding standards and best practices\n- SOLID, YAGNI, DRY, KISS\n- Use if for different API levels\n- Always use the latest stable library versions\n- Good Git practices\n")
        sb.append("- Always consult official Android documentation, Compose guides, or library docs.\n")

        logCallback?.invoke("✅ AutomaticService: AGENTS.md content generated successfully.")
        return sb.toString()
    }
}
