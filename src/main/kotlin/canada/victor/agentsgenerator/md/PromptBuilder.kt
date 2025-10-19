package canada.victor.agentsgenerator.md

object PromptBuilder {

    object Keys {
        const val UI_TYPE = "UI Type"
        const val PRESENTATION_PATTERN = "Presentation Pattern"
        const val DI_LIBRARY = "DI Library"
        const val TEST_LIBRARY = "Test Library"
        const val GRADLE_TYPE = "Gradle Type"
        const val DATA_ARCHITECTURE = "Data Architecture"
        const val NAVIGATION_LIBRARY = "Navigation Library"
        const val STATE_MANAGEMENT = "State Management"
        const val ADDITIONAL_INFO = "Additional Information"
    }

    fun build(answers: Map<String, String>, technology: String): String {
        // Build a detailed prompt based on user's answers for the AI model to generate AGENTS.md.
        return """
        🐔🐔 AGENTS.md Generator 🐔🐔

        **Objective:** Generate a comprehensive AGENTS.md file in Markdown for a **$technology** project.

        **Core Instructions:**
        - The file must reflect best practices in modern application development (architecture, design patterns, testing, etc.).
        - Follow principles like **SOLID**, **KISS**, and **YAGNI**.
        - All generated code examples must be in **Kotlin**.
        - Include detailed sections for architecture, testing strategy, Gradle setup, and state management.
        - **Include a mandatory section for Version Control (Git) explaining a simplified GitFlow workflow (main, develop, feature/*, fix/* branches).**
        - Use the latest stable versions for all mentioned libraries.
        - Explain key concepts, trade-offs, and potential pitfalls.

        **Project Specifications:**
        - **Technology:** $technology
        - **UI:** ${answers[Keys.UI_TYPE]}
        - **Presentation Pattern:** ${answers[Keys.PRESENTATION_PATTERN]}
        - **Dependency Injection:** ${answers[Keys.DI_LIBRARY]}
        - **Unit Tests:** ${answers[Keys.TEST_LIBRARY]}
        - **State Management:** ${answers[Keys.STATE_MANAGEMENT]}
        - **Navigation:** ${answers[Keys.NAVIGATION_LIBRARY]}
        - **Data Architecture:** ${answers[Keys.DATA_ARCHITECTURE]}
        - **Gradle Files:** ${answers[Keys.GRADLE_TYPE]}
        - **Additional Information:** ${answers[Keys.ADDITIONAL_INFO]}

        ---
        **Final Requirement:** You are an expert assistant in **$technology** development and architectural documentation. Produce only the raw Markdown content for the AGENTS.md file based on the specifications above. Do not include any conversational preamble or explanations about your response.
        """.trimIndent()
    }
}