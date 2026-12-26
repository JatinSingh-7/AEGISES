package com.aegises.app.service.sms

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import com.aegises.app.MainActivity

/**
 * Required Default SMS App activity handling `sms:`, `smsto:`, `mms:`, and `mmsto:` intents.
 * Routes directly into AEGISES's Compose SMS screen inside MainActivity.
 */
class ComposeSmsActivity : ComponentActivity() {
    companion object {
        const val EXTRA_SMS_RECIPIENT = "extra_sms_recipient"
        const val EXTRA_SMS_BODY = "extra_sms_body"
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val recipient = intent?.data?.schemeSpecificPart?.substringBefore('?')?.trim().orEmpty()
        val body = intent?.getStringExtra(Intent.EXTRA_TEXT)
            ?: intent?.getStringExtra("sms_body")
            ?: ""

        val forward = Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
            putExtra(EXTRA_SMS_RECIPIENT, recipient)
            putExtra(EXTRA_SMS_BODY, body)
        }
        startActivity(forward)
        finish()
    }
}
