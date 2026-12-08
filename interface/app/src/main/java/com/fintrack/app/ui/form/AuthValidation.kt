package com.fintrack.app.ui.form

const val MIN_PASSWORD_LENGTH = 12

private val EMAIL_PATTERN = Regex(
    "^[A-Za-z0-9._%+\\-]+@([A-Za-z0-9]([A-Za-z0-9\\-]*[A-Za-z0-9])?\\.)+[A-Za-z]{2,}$"
)

fun validateEmail(email: String): String? {
    val value = email.trim()
    return when {
        value.isEmpty() -> "Введіть адресу електронної пошти."
        !EMAIL_PATTERN.matches(value) -> "Введіть коректну адресу, наприклад name@example.com."
        else -> null
    }
}

fun validatePassword(password: String): String? = when {
    password.isEmpty() -> "Введіть пароль."
    password.length < MIN_PASSWORD_LENGTH ->
        "Пароль має містити щонайменше $MIN_PASSWORD_LENGTH символів (зараз ${password.length})."
    !password.any(Char::isUpperCase) ||
        !password.any(Char::isLowerCase) ||
        !password.any(Char::isDigit) ||
        password.none { !it.isLetterOrDigit() } ->
        "Додайте великі й малі літери, цифру та спеціальний символ."
    else -> null
}

fun validateConfirmPassword(password: String, confirmPassword: String): String? = when {
    confirmPassword.isEmpty() -> "Підтвердіть пароль."
    password != confirmPassword -> "Паролі не збігаються. Введіть однакові паролі."
    else -> null
}
