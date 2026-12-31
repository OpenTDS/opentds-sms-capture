// SPDX-License-Identifier: MIT
// Copyright (c) 2026 Test Data Services Pty. Ltd.
package au.com.testdataservices.opentds.smscapture

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.provider.Telephony
import kotlin.concurrent.thread

/** Receives each text, whether or not the app is open, and sends it on for the SIM it arrived on. */
class SmsReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != Telephony.Sms.Intents.SMS_RECEIVED_ACTION) return
        // A long text arrives as several parts in one broadcast.
        val parts = Telephony.Sms.Intents.getMessagesFromIntent(intent).orEmpty().filterNotNull()
        if (parts.isEmpty()) return
        val sender = parts[0].displayOriginatingAddress
        val timeMs = parts[0].timestampMillis
        val body = parts.joinToString("") { it.messageBody.orEmpty() }

        val app = context.applicationContext
        val pending = goAsync()
        thread(name = "send-sms") {
            try {
                forward(app, Sims.receiving(app, intent), sender, body, timeMs)
            } finally {
                pending.finish()
            }
        }
    }

    private fun forward(context: Context, subscriptionId: Int?, sender: String?, body: String, timeMs: Long) {
        val settings = Settings(context)
        // Never guess: a text filed under the wrong number would mislead a test.
        if (subscriptionId == null) {
            settings.record("Text not sent: the phone didn't say which SIM received it")
            return
        }
        val name = Sims.active(context).find { it.subscriptionId == subscriptionId }?.label ?: "Unknown SIM"
        val sim = settings.sim(subscriptionId)
        if (!sim.enabled) {
            settings.record("$name: text not sent, this SIM is switched off here")
            return
        }
        val secret = settings.secret()
        if (secret == null) {
            settings.record("$name: text not sent, enter the secret again")
            return
        }
        val address = Input.address(settings.endpoint, sim.number)
        val outcome = ReceiveClient.send(address, secret, sender, body, timeMs)
        settings.record("$name, ${sim.number}: text ${if (outcome.ok) "" else "NOT sent, "}${outcome.text}")
    }
}
