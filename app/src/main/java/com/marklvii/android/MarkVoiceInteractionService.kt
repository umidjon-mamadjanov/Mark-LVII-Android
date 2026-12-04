package com.marklvii.android

import android.service.voice.VoiceInteractionService
import android.util.Log

class MarkVoiceInteractionService : VoiceInteractionService() {
    override fun onReady() {
        super.onReady()
        Log.i(TAG, "MARK LVII VoiceInteractionService ready")
    }

    companion object {
        private const val TAG = "MARK_LVII_VOICE"
    }
}
