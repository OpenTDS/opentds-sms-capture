// SPDX-License-Identifier: MIT
// Copyright (c) 2026 Test Data Services Pty. Ltd.
package au.com.testdataservices.opentds.smscapture

import android.content.Context
import android.util.Log
import java.security.GeneralSecurityException
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** What the user set for one SIM. */
data class SimSetting(val enabled: Boolean, val number: String)

/** Everything the app keeps. SIM settings are filed by subscription id, so they follow the SIM, not the slot. */
class Settings(context: Context) {
    private val prefs = context.getSharedPreferences("settings", Context.MODE_PRIVATE)
    private val log = context.getSharedPreferences("activity", Context.MODE_PRIVATE)

    val endpoint: String get() = prefs.getString("endpoint", null).orEmpty()

    val hasSecret: Boolean get() = prefs.contains("secret")

    /** The secret, or null if none is saved or the phone can no longer decrypt it. */
    fun secret(): String? {
        val sealed = prefs.getString("secret", null) ?: return null
        return try {
            SecretBox.open(sealed)
        } catch (e: GeneralSecurityException) {
            Log.w(TAG, "The saved secret can't be decrypted", e)
            null
        }
    }

    fun sim(subscriptionId: Int) = SimSetting(
        prefs.getBoolean("sim.$subscriptionId.enabled", false),
        prefs.getString("sim.$subscriptionId.number", null).orEmpty()
    )

    /** Saves everything together. A null [newSecret] keeps the one already saved. */
    fun save(endpoint: String, newSecret: String?, sims: Map<Int, SimSetting>) {
        val edit = prefs.edit().putString("endpoint", endpoint)
        if (newSecret != null) edit.putString("secret", SecretBox.seal(newSecret))
        for ((id, sim) in sims) {
            edit.putBoolean("sim.$id.enabled", sim.enabled).putString("sim.$id.number", sim.number)
        }
        edit.apply()
    }

    /** Newest first. */
    fun activity(): List<String> =
        log.getString("lines", null)?.split('\n').orEmpty().filter { it.isNotEmpty() }

    /** Adds a line to the on-screen activity. Never pass the sender or the words of a text. */
    fun record(line: String) = synchronized(LOCK) {
        Log.i(TAG, line)
        val time = SimpleDateFormat("d MMM HH:mm:ss", Locale.getDefault()).format(Date())
        val lines = (listOf("$time  $line") + activity()).take(MAX_LINES)
        log.edit().putString("lines", lines.joinToString("\n")).apply()
    }

    companion object {
        const val TAG = "OpenTdsSmsCapture"
        private const val MAX_LINES = 50
        private val LOCK = Any()
    }
}
