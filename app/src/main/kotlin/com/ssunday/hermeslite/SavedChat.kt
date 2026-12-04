package com.ssunday.hermeslite

/** The open chat, as much as it takes to open it again after the process dies. Never holds a password or token. */
data class SavedChat(val profile: String, val storedId: String, val name: String?, val isBot: Boolean) {
    fun encode(): String = listOf(profile, storedId, if (isBot) "1" else "0", name.orEmpty()).joinToString(SEP)

    companion object {
        private const val SEP = "\u001f"

        /** Null when there is nothing worth restoring or the text is damaged. */
        fun decode(raw: String?): SavedChat? {
            val p = raw?.split(SEP, limit = 4) ?: return null
            if (p.size != 4 || p[0].isBlank() || p[1].isBlank() || p[2] !in setOf("0", "1")) return null
            return SavedChat(p[0], p[1], p[3].ifEmpty { null }, p[2] == "1")
        }
    }
}

/** Restore only when signed in, nothing is open yet, and a saved chat decodes. */
fun chatToRestore(raw: String?, alreadyOpen: Boolean): SavedChat? = if (alreadyOpen) null else SavedChat.decode(raw)
