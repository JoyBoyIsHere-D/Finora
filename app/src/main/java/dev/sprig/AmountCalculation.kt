package dev.sprig

import java.math.BigDecimal
import java.math.RoundingMode

internal const val OPERATORS = "+−×÷"
internal const val MAX_EXPRESSION_LENGTH = 100

internal fun appendAmountKey(expression: String, key: Char): String {
    if (key in OPERATORS) {
        if (expression.isEmpty()) return expression
        if (expression.last() in OPERATORS) return expression.dropLast(1) + key
        return if (expression.length + 2 <= MAX_EXPRESSION_LENGTH) expression + key else expression
    }
    val operand = expression.takeLastWhile { it !in OPERATORS }
    val next = when {
        key == '.' && '.' !in operand -> operand.ifEmpty { "0" } + "."
        key !in '0'..'9' -> return expression
        operand == "0" -> key.toString()
        else -> operand + key
    }
    if (parseAmount(next) == null) return expression
    val updated = expression.dropLast(operand.length) + next
    return if (updated.length <= MAX_EXPRESSION_LENGTH) updated else expression
}

internal data class Calculation(val paise: Long? = null, val error: String? = null) {
    val canApply: Boolean get() = error == null && paise != null && paise > 0
}

internal fun calculateAmount(expression: String): Calculation {
    if (expression.isEmpty()) return Calculation()
    if (expression.length > MAX_EXPRESSION_LENGTH) return Calculation(error = "Expression too long.")
    val incomplete = expression.last() in OPERATORS
    val input = if (incomplete) expression.dropLast(1) else expression

    // Keep the running total and each product as fractions. Round only the final rupee amount.
    var total = BigDecimal.ZERO
    var divisor = BigDecimal.ONE
    var term = BigDecimal.ZERO
    var denominator = BigDecimal.ONE
    var operator = '+'
    var start = 0
    for (end in 0..input.length) {
        if (end < input.length && input[end] !in OPERATORS) continue
        val operand = parseAmount(input.substring(start, end))
            ?: return Calculation(error = "Check the amount.")
        val number = BigDecimal.valueOf(operand, 2)
        when (operator) {
            '×' -> term *= number
            '÷' -> {
                if (operand == 0L) return Calculation(error = "Cannot divide by zero.")
                denominator *= number
            }
            else -> {
                total = total * denominator + term * divisor
                divisor *= denominator
                term = if (operator == '−') -number else number
                denominator = BigDecimal.ONE
            }
        }
        if (end < input.length) operator = input[end]
        start = end + 1
    }
    val result = (total * denominator + term * divisor).divide(divisor * denominator, 2, RoundingMode.HALF_UP)
    val paise = parseAmount(result.toPlainString()) ?: return Calculation(error = "Result exceeds the amount limit.")
    return when {
        incomplete -> Calculation(paise, "Enter the next number.")
        paise <= 0 -> Calculation(paise, "Enter a positive amount.")
        else -> Calculation(paise)
    }
}
