package com.peteyf.topdf.convert

import android.net.Uri

class ConversionException(message: String, val hint: String? = null) : Exception(message)

sealed class ConversionOutcome {
    data class Success(
        val outputUri: Uri,
        val warnings: List<String>,
        val sizeBytes: Long
    ) : ConversionOutcome()

    data class Failure(val message: String, val hint: String? = null) : ConversionOutcome()
}
