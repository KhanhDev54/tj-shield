package app.pwhs.blockads.data.callblock

enum class CallRuleType {
    /** One number only. */
    EXACT,

    /** Every number that starts with the fixed digits, e.g. `024*`. */
    PREFIX,

    /** Same length, `x` matches any one digit, e.g. `0909xxxxxx`. */
    PATTERN,
}

enum class CallRuleError {
    EMPTY,
    INVALID_CHARACTERS,
    TOO_FEW_FIXED_DIGITS,
}

/**
 * A parsed rule. [pattern] is canonical: Vietnamese numbers in national form,
 * `*` only at the end of a [CallRuleType.PREFIX], and `x` for one digit.
 */
data class CallRulePattern(val pattern: String, val type: CallRuleType) {

    fun matches(normalizedNumber: String): Boolean {
        if (normalizedNumber.isEmpty()) return false
        return when (type) {
            CallRuleType.EXACT -> normalizedNumber == pattern
            CallRuleType.PREFIX -> normalizedNumber.startsWith(pattern.dropLast(1))
            CallRuleType.PATTERN -> matchesFixedLength(normalizedNumber)
        }
    }

    private fun matchesFixedLength(number: String): Boolean {
        if (number.length != pattern.length) return false
        return pattern.indices.all { i ->
            val p = pattern[i]
            if (p == WILDCARD_DIGIT) number[i].isDigit() else number[i] == p
        }
    }

    companion object {
        const val WILDCARD_DIGIT = 'x'
        const val WILDCARD_REST = '*'

        /** Leading digits a prefix or pattern must fix, so one rule cannot block almost every call. */
        const val MIN_FIXED_DIGITS = 3

        /**
         * Accepts what a person types: `024*`, `+8424*`, `0909xxx***`,
         * `0909 123 456`. One trailing `*` means "starts with"; `x`, `?` or
         * several `*` each stand for exactly one digit.
         */
        fun parse(input: String): Result<CallRulePattern> {
            val trimmed = input.trim()
            if (trimmed.isEmpty()) return failure(CallRuleError.EMPTY)
            val hasPlus = trimmed.startsWith("+")
            val body = StringBuilder()
            for (c in trimmed.removePrefix("+")) {
                when {
                    PhoneNumberNormalizer.isSeparator(c) -> Unit
                    c.isDigit() -> body.append(c)
                    c == 'x' || c == 'X' || c == '?' -> body.append(WILDCARD_DIGIT)
                    c == WILDCARD_REST -> body.append(WILDCARD_REST)
                    else -> return failure(CallRuleError.INVALID_CHARACTERS)
                }
            }
            if (body.isEmpty()) return failure(CallRuleError.EMPTY)

            val raw = body.toString()
            val type = typeOf(raw)
            val canonicalBody = if (type == CallRuleType.PATTERN) {
                raw.replace(WILDCARD_REST, WILDCARD_DIGIT)
            } else {
                raw
            }
            val normalized = PhoneNumberNormalizer.normalizeBody(
                canonicalBody,
                hasPlus,
                allowBareCountryCode = type != CallRuleType.PREFIX,
            )
            if (fixedLeadingDigits(normalized) < MIN_FIXED_DIGITS) {
                return failure(CallRuleError.TOO_FEW_FIXED_DIGITS)
            }
            return Result.success(CallRulePattern(normalized, type))
        }

        private fun typeOf(body: String): CallRuleType {
            val wildcards = body.count { it == WILDCARD_DIGIT || it == WILDCARD_REST }
            return when {
                wildcards == 0 -> CallRuleType.EXACT
                wildcards == 1 && body.last() == WILDCARD_REST -> CallRuleType.PREFIX
                else -> CallRuleType.PATTERN
            }
        }

        private fun fixedLeadingDigits(pattern: String): Int =
            pattern.removePrefix("+").takeWhile { it.isDigit() }.length

        private fun failure(error: CallRuleError): Result<CallRulePattern> =
            Result.failure(InvalidCallRuleException(error))
    }
}

class InvalidCallRuleException(val error: CallRuleError) : IllegalArgumentException(error.name)
