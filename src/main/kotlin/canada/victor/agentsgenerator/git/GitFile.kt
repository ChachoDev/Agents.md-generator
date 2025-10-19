package canada.victor.agentsgenerator.git

/**
 * Data model to represent a modified Git file.
 *
 * @param name The file name with relative path.
 * @param status The Git status code (e.g., ' M', '??', 'A ').
 * @param staged True if the file is in the staging area.
 * @param selected True if the user has selected it for commit/AI analysis.
 * @param diffContent The content of 'git diff' or 'git show' for this file.
 */
data class GitFile(
    val name: String,
    val status: String,
    val staged: Boolean,
    var selected: Boolean = true,
    var diffContent: String? = null
) {
    /**
     * Returns a human-readable representation for the UI.
     */
    override fun toString(): String = name
}