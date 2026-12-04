package com.marklvii.android

import android.service.voice.VoiceInteractionSession
import android.view.Gravity
import android.view.View
import android.widget.TextView

class MarkVoiceInteractionSession(context: android.content.Context) :
    VoiceInteractionSession(context) {

    override fun onCreateContentView(): View {
        return TextView(context).apply {
            text = "J.A.R.V.I.S\nMARK LVII assistant is ready.\nVoice activation is the next development stage."
            textSize = 18f
            gravity = Gravity.CENTER
            setTextColor(android.graphics.Color.WHITE)
            setBackgroundColor(android.graphics.Color.rgb(2, 11, 18))
            setPadding(32, 32, 32, 32)
        }
    }
}
