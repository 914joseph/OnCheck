package com.oncheck.app.ui.screens.scanner

import android.content.Context
import android.content.pm.ApplicationInfo
import com.oncheck.app.domain.receipt.ExtractionMode
import com.oncheck.app.domain.receipt.ReceiptAnalysisCoordinator
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class DebugExtractionMode
    @Inject
    constructor(
        @ApplicationContext context: Context,
    ) {
        val isEnabled = context.applicationInfo.flags and ApplicationInfo.FLAG_DEBUGGABLE != 0

        @Volatile
        private var selectedMode = ReceiptAnalysisCoordinator.DEFAULT_EXTRACTION_MODE

        val current: ExtractionMode
            get() = selectedMode

        fun advance(): ExtractionMode {
            if (!isEnabled) return selectedMode
            selectedMode =
                when (selectedMode) {
                    ExtractionMode.IMAGE_AND_TEXT -> ExtractionMode.IMAGE_ONLY
                    ExtractionMode.IMAGE_ONLY -> ExtractionMode.TEXT_ONLY
                    ExtractionMode.TEXT_ONLY -> ExtractionMode.IMAGE_AND_TEXT
                }
            return selectedMode
        }
    }
