package com.young.nfctools.emv

/** Luhn check used to reject partial or garbled card numbers. */
object Luhn {

    fun isValid(digits: String): Boolean {
        if (digits.length < 12 || digits.length > 19 || !digits.all(Char::isDigit)) return false
        var sum = 0
        var double = false
        for (index in digits.indices.reversed()) {
            var value = digits[index] - '0'
            if (double) {
                value *= 2
                if (value > 9) value -= 9
            }
            sum += value
            double = !double
        }
        return sum % 10 == 0
    }
}
