package app.pwhs.blockads.data.callblock

/**
 * Brings Vietnamese numbers to one national form, so `+84 24 1234 5678`,
 * `0084241234 5678` and `024 1234 5678` all become `02412345678`.
 * Numbers from other countries keep a leading `+`.
 */
object PhoneNumberNormalizer {

    private const val VN_COUNTRY_CODE = "84"
    private val SEPARATORS = setOf(' ', '-', '.', '(', ')', '/', '\u00A0')

    /** Returns the normalized number, or an empty string when [raw] has no digits. */
    fun normalize(raw: String?): String {
        if (raw.isNullOrBlank()) return ""
        val hasPlus = raw.trimStart().startsWith("+")
        val digits = raw.filter { it.isDigit() }
        if (digits.isEmpty()) return ""
        return normalizeBody(digits, hasPlus, allowBareCountryCode = true)
    }

    /**
     * Shared by numbers and rule patterns: [body] holds digits and, for
     * patterns, wildcard characters. [hasPlus] says the input started with `+`.
     */
    internal fun normalizeBody(body: String, hasPlus: Boolean, allowBareCountryCode: Boolean): String = when {
        hasPlus && body.startsWith(VN_COUNTRY_CODE) -> "0" + body.removePrefix(VN_COUNTRY_CODE)
        hasPlus -> "+$body"
        body.startsWith("00$VN_COUNTRY_CODE") -> "0" + body.removePrefix("00$VN_COUNTRY_CODE")
        body.startsWith("00") -> "+" + body.removePrefix("00")
        // National numbers start with 0, so 11-12 characters starting with 84 can only be the country code.
        allowBareCountryCode && body.startsWith(VN_COUNTRY_CODE) && body.length in 11..12 ->
            "0" + body.removePrefix(VN_COUNTRY_CODE)
        else -> body
    }

    internal fun isSeparator(c: Char): Boolean = c in SEPARATORS
}
