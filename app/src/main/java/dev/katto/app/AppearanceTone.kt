package dev.katto.app

enum class AppearanceTone(val key: String, val label: String, internal val backupHex: String) {
    TINTED("tinted", "Tingida", "#F22F16"),
    ELEVATED("elevated", "Elevada", "#E2E7EA"),
    NEUTRAL("neutral", "Neutra", "#3F3F3F"),
    INVERSE("inverse", "Inversa", "#0A0A11");

    companion object {
        private val storedHex = Regex("#[0-9a-fA-F]{6}")
        private val previousOrder = listOf(TINTED, ELEVATED, NEUTRAL, INVERSE)
        internal const val MISSING_BACKUP_CARD_COLOR = "#235A43"

        fun isStoredValue(value: String): Boolean =
            entries.any { it.key == value } || storedHex.matches(value)

        fun fromStored(value: String?): AppearanceTone {
            if (value == null) return TINTED
            entries.firstOrNull { it.key == value }?.let { return it }

            // Interpret older records and backups exactly as they appeared before semantic choices.
            val hex = value.uppercase()
            entries.firstOrNull { it.backupHex == hex }?.let { return it }
            return when (hex) {
                "#04704E" -> TINTED
                "#FFF3C3" -> ELEVATED
                "#DEE9E3" -> NEUTRAL
                "#032F32" -> INVERSE
                else -> previousOrder[Math.floorMod(hex.hashCode(), previousOrder.size)]
            }
        }
    }
}
