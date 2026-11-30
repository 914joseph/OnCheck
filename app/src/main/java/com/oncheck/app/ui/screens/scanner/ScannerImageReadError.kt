package com.oncheck.app.ui.screens.scanner

import com.oncheck.app.R
import java.io.FileNotFoundException
import java.io.IOException

internal fun scannerImageReadErrorResource(exception: Exception): Int =
    when (exception) {
        is FileNotFoundException -> R.string.scanner_image_file_not_found
        is SecurityException -> R.string.scanner_image_access_denied
        is IOException -> R.string.scanner_image_invalid
        else -> R.string.scanner_image_read_failed
    }
