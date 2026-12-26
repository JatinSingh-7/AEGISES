package com.aegises.app.service.sms

import android.app.Service
import android.content.Intent
import android.os.IBinder
import android.telephony.TelephonyManager
import dagger.hilt.android.AndroidEntryPoint
import javax.inject.Inject

/**
 * Required Default SMS App component for "Respond via message" when declining incoming phone calls.
 */
@AndroidEntryPoint
class HeadlessSmsSendService : Service() {

    @Inject lateinit var smsHelper: SmsManagerHelper

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == TelephonyManager.ACTION_RESPOND_VIA_MESSAGE) {
            val recipients = intent.data?.schemeSpecificPart
                ?.substringBefore('?')
                ?.split(',', ';')
                ?.map { it.trim() }
                ?.filter { it.isNotEmpty() }
                .orEmpty()
            val message = intent.getStringExtra(Intent.EXTRA_TEXT).orEmpty()
            if (message.isNotBlank()) {
                for (dest in recipients) {
                    smsHelper.sendSms(dest, message)
                }
            }
        }
        stopSelf(startId)
        return START_NOT_STICKY
    }
}
