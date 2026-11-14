package com.main.mybackend.utils

fun extractDbColumnNameFromDuplicateKeyErrorMessage(message: String?): String? {
    var errorMessage = message

    val dbKeyConstraintPattern = Regex("""\"\w+_\w+_\w+\"""")
    val result = dbKeyConstraintPattern.find(errorMessage ?: "")?.value ?: ""
    val splitText = result.split("_")

    if (splitText.isNotEmpty() && splitText.count() >= 2) {
        val columnName = splitText[1]
        errorMessage = "$columnName already exists"
    }

    return errorMessage
}
