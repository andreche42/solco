package io.github.andreche42.solco.data

object Barcode {
    /** The digits of a code, or null when they can't be an EAN or UPC: a wrong check digit means a misread. */
    fun clean(raw: String): String? {
        val digits = raw.filter { it.isDigit() }
        if (digits.length !in setOf(8, 12, 13)) return null
        // Weights alternate 3 and 1 starting from the digit next to the check digit.
        val sum = digits.dropLast(1).reversed().mapIndexed { i, c -> (c - '0') * if (i % 2 == 0) 3 else 1 }.sum()
        return digits.takeIf { (10 - sum % 10) % 10 == it.last() - '0' }
    }

    /** American codes have 12 digits; scanners and archives may write them with a zero in front. */
    fun variants(code: String): List<String> = when {
        code.length == 12 -> listOf(code, "0$code")
        code.length == 13 && code.startsWith("0") -> listOf(code, code.drop(1))
        else -> listOf(code)
    }
}
