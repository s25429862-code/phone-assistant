package com.example.assistant

import android.app.Activity
import android.content.ActivityNotFoundException
import android.content.Intent
import android.os.Bundle
import android.speech.RecognizerIntent
import android.widget.Toast

/** Invisible screen that only listens, then hands the command to the service. */
class VoiceActivity : Activity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (savedInstanceState != null) return
        val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH)
            .putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
        try {
            startActivityForResult(intent, 1)
        } catch (e: ActivityNotFoundException) {
            Toast.makeText(this, "No voice input app found.", Toast.LENGTH_LONG).show()
            finish()
        }
    }

    @Deprecated("Simple way to get the speech result")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        val heard = data?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS)?.firstOrNull()
        finish()
        if (resultCode != RESULT_OK || heard == null) return
        val key = getSharedPreferences("settings", MODE_PRIVATE).getString("key", "") ?: ""
        if (key.isEmpty()) {
            Toast.makeText(this, "Open My Assistant and add your key first.", Toast.LENGTH_LONG).show()
        } else {
            AssistantService.instance?.run(key, heard)
        }
    }
}
