package com.example.data.local

object SensitiveDataGuard {
    private val sensitiveKeywords = listOf(
        "password", "passcode", "passphrase", "otp", "one time password",
        "pin", "atm pin", "upi pin", "mpin", "cvv", "cvc",
        "bank account", "account number", "ifsc", "credit card", "debit card",
        "netbanking", "aadhaar", "aadhar", "pan card", "secret key", "api key"
    )

    private val cardOrLongDigitPattern = Regex("\\b(?:\\d[ -]*?){12,19}\\b")
    private val otpLikePattern = Regex("\\b(?:otp|pin|cvv|code)\\s*(?:is|hai|:|=)?\\s*\\d{3,8}\\b", RegexOption.IGNORE_CASE)

    fun isSensitive(text: String): Boolean {
        val lower = text.lowercase()
        if (sensitiveKeywords.any { keyword ->
                Regex("\\b${Regex.escape(keyword)}\\b").containsMatchIn(lower)
            }
        ) {
            return true
        }
        if (cardOrLongDigitPattern.containsMatchIn(text)) return true
        if (otpLikePattern.containsMatchIn(text)) return true
        return false
    }
}
