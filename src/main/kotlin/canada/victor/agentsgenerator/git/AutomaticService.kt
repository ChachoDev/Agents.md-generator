package canada.victor.agentsgenerator.git

import canada.victor.agentsgenerator.md.PromptBuilder
import com.intellij.openapi.project.Project

object AutomaticService {

    /**
     * Generates the content for the AGENTS.md file using a professional and complete template.
     * This is the "No AI" option, which creates the final document directly.
     */
    fun generateAgentsMd(
        project: Project,
        answers: Map<String, String>,
        technology: String,
        logCallback: ((String) -> Unit)? = null
    ): String {
        logCallback?.invoke("✅ AutomaticService: Generating AGENTS.md content from an enhanced template.")

        val content = """
        # 🐔 AGENTS.md - Architecture Guide for $technology

        This document is the source of truth for architectural decisions, libraries, and coding conventions for this project. Its goal is to ensure code consistency, quality, and maintainability.

        ---

        ## 🏛️ Core Philosophy and Principles

        We adhere to proven software engineering principles to guide our development:

        - **SOLID:** Our design aims for single responsibility, extensibility, and dependency inversion to create robust and decoupled software.
        - **KISS (Keep It Simple, Stupid):** We prioritize simple and clear solutions, avoiding unnecessary complexity.
        - **YAGNI (You Ain't Gonna Need It):** We do not implement features that are not strictly necessary, preventing over-engineering.
        - **DRY (Don't Repeat Yourself):** We abstract and reuse logic to avoid code duplication.

        ---

        ## 🏗️ General Architecture: ${answers[PromptBuilder.Keys.DATA_ARCHITECTURE]}

        The project follows a layered architecture to separate concerns, improve testability, and maintain a unidirectional data flow.

        - **Presentation Layer (UI):** Responsible for displaying data on the screen and handling user interaction. It contains Views (${answers[PromptBuilder.Keys.UI_TYPE]}) and presentation logic (${answers[PromptBuilder.Keys.PRESENTATION_PATTERN]}).
        - **Domain Layer (Optional but Recommended):** Contains the core business logic and domain rules (UseCases/Interactors). It is framework-independent.
        - **Data Layer:** Manages the data origin (remote API, local database) through the Repository pattern. It abstracts the complexity of data retrieval.

        ---

        ## 🛠️ Core Technology Stack

        - **User Interface (UI):** ${answers[PromptBuilder.Keys.UI_TYPE]}
        - **Presentation Pattern:** ${answers[PromptBuilder.Keys.PRESENTATION_PATTERN]}
        - **Dependency Injection (DI):** ${answers[PromptBuilder.Keys.DI_LIBRARY]}
        - **Unit Testing Library:** ${answers[PromptBuilder.Keys.TEST_LIBRARY]}
        - **State Management:** ${answers[PromptBuilder.Keys.STATE_MANAGEMENT]}
        - **Navigation:** ${answers[PromptBuilder.Keys.NAVIGATION_LIBRARY]}
        - **Gradle Scripts:** ${answers[PromptBuilder.Keys.GRADLE_TYPE]}

        ---

        ## ✅ Testing Strategy

        Testing is crucial to ensure quality. Our strategy is divided into:

        - **Unit Tests:** Are performed with **${answers[PromptBuilder.Keys.TEST_LIBRARY]}** to validate logic in the Domain and Data layers (UseCases, Repositories) and in the Presentation logic (ViewModels/Presenters).
        - **Integration Tests:** Verify the interaction between different components (e.g., ViewModel with Repository).
        - **UI Tests (End-to-End):** Use Espresso or the Compose testing framework to simulate user interaction and validate complete flows.

        ---

        ## 🌿 Version Control (Git)

        We follow a simplified workflow based on **GitFlow**:

        - **`main`:** Contains stable production code. Merges only from `develop` when releasing a new version.
        - **`develop`:** Is the main development branch. It contains the latest integrated features.
        - **`feature/feature-name`:** Each new feature is developed in its own branch, which is created from `develop` and merged back into it via a Pull Request.
        - **`fix/fix-name`:** For hotfixes on `main`.

        """.trimIndent()

        val additionalInfo = answers[PromptBuilder.Keys.ADDITIONAL_INFO]
        // Check if there is additional information to append
        val finalContent = if (!additionalInfo.isNullOrBlank()) {
            content + """

            ---

            ## 📝 Additional Information

            ${additionalInfo}
            """.trimIndent()
        } else {
            content
        }

        return finalContent
    }
}