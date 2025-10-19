            # 🧱 Tech Stack - agents-generator
            
            ## Summary
            An IntelliJ Platform Plugin for Android Studio that serves as a multi-tool to enhance productivity, offering automated documentation (AGENTS.md) and Git commit message generation using AI services like Gemini and Groq.
            
            ## Key Technologies
            * **Language**: Kotlin
            * **Framework**: N/A
            * **Build Tool**: N/A
            
            ## Architecture
            * **Overview**: An IntelliJ Platform Plugin for Android Studio that serves as a multi-tool to enhance productivity, offering automated documentation (AGENTS.md) and Git commit message generation using AI services like Gemini and Groq.
            * **Patterns**: N/A
            
            ### Components
            * **Actions**: Uses `AnAction` to integrate with the IDE's menus (e.g., Tools menu, context menus) and trigger plugin functionality.
* **ToolWindows**: Provides the main user interface within the IDE, with separate tabs for different features.
* **ProjectServices**: Manages project-level data and services, like `AiProjectService`.
* **Networking**: Makes direct HTTP requests to external AI APIs (Gemini, Groq) for content generation.

            ## Tools and Infrastructure
            * **Version Control**: N/A
            
            ## Libraries and Dependencies
            * **Kotlin Standard Library**: Core language support.
* **IntelliJ Platform SDK**: Core framework for developing IntelliJ plugins.
* **kotlinx-serialization-json**: To serialize and deserialize JSON data for communication with AI APIs.