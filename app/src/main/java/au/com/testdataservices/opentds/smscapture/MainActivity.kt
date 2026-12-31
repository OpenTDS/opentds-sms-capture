// SPDX-License-Identifier: MIT
// Copyright (c) 2026 Test Data Services Pty. Ltd.
package au.com.testdataservices.opentds.smscapture

import android.Manifest
import android.app.Activity
import android.content.Intent
import android.content.SharedPreferences
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings.ACTION_APPLICATION_DETAILS_SETTINGS
import android.view.View
import android.widget.Button
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.Switch
import android.widget.TextView
import kotlin.concurrent.thread

/** The one screen: endpoint, secret, which SIMs to capture, and what has happened lately. */
class MainActivity : Activity() {

    private class Row(val sim: Sim, val enabled: Switch, val number: EditText)

    private lateinit var settings: Settings
    private var rows: List<Row> = emptyList()

    // Held in a field: SharedPreferences keeps only a weak reference to its listeners.
    private val onActivity = SharedPreferences.OnSharedPreferenceChangeListener { _, _ -> showActivity() }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)
        settings = Settings(this)
        findViewById<EditText>(R.id.endpoint).setText(settings.endpoint)
        findViewById<Button>(R.id.grant).setOnClickListener { requestPermissions(PERMISSIONS, 0) }
        findViewById<Button>(R.id.app_settings).setOnClickListener {
            startActivity(Intent(ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", packageName, null)))
        }
        findViewById<Button>(R.id.save).setOnClickListener { saveAndCheck() }
    }

    override fun onResume() {
        super.onResume()
        showPermissions()
        showSims()
        showSecretHint()
        showActivity()
        getSharedPreferences("activity", MODE_PRIVATE).registerOnSharedPreferenceChangeListener(onActivity)
    }

    override fun onPause() {
        getSharedPreferences("activity", MODE_PRIVATE).unregisterOnSharedPreferenceChangeListener(onActivity)
        super.onPause()
    }

    // The permission dialog pauses the activity, so onResume redraws after it.

    private fun showPermissions() {
        val missing = PERMISSIONS.any { checkSelfPermission(it) != PackageManager.PERMISSION_GRANTED }
        val mayExpire = Build.VERSION.SDK_INT >= 30 && !packageManager.isAutoRevokeWhitelisted
        val notice = findViewById<TextView>(R.id.notice)
        when {
            missing -> notice.setText(R.string.need_permissions)
            mayExpire -> notice.setText(R.string.unused_warning)
        }
        notice.show(missing || mayExpire)
        findViewById<View>(R.id.grant).show(missing)
        findViewById<View>(R.id.app_settings).show(missing || mayExpire)
    }

    private fun showSims() {
        val sims = Sims.active(this)
        val box = findViewById<LinearLayout>(R.id.sims)
        // Redraw only when the SIMs change, so half-typed numbers survive switching apps.
        if (sims.isNotEmpty() && sims.map { it.subscriptionId } == rows.map { it.sim.subscriptionId }) return
        box.removeAllViews()
        rows = sims.map { sim ->
            val view = layoutInflater.inflate(R.layout.row_sim, box, false)
            box.addView(view)
            val saved = settings.sim(sim.subscriptionId)
            val row = Row(sim, view.findViewById(R.id.enabled), view.findViewById(R.id.number))
            row.enabled.text = sim.label
            row.enabled.isChecked = saved.enabled
            row.number.setText(saved.number.ifEmpty { sim.suggestedNumber })
            row
        }
        if (sims.isEmpty() && Sims.allowed(this)) {
            box.addView(TextView(this).apply { setText(R.string.no_sims) })
        }
    }

    private fun showSecretHint() {
        findViewById<EditText>(R.id.secret).setHint(
            if (settings.hasSecret) R.string.secret_hint_saved else R.string.secret_hint_new
        )
    }

    private fun showActivity() {
        findViewById<TextView>(R.id.log).text =
            settings.activity().joinToString("\n").ifEmpty { getString(R.string.no_activity) }
    }

    private fun saveAndCheck() {
        val endpointBox = findViewById<EditText>(R.id.endpoint)
        val secretBox = findViewById<EditText>(R.id.secret)
        val result = findViewById<TextView>(R.id.result)

        val sims: Map<Int, SimSetting>
        try {
            val endpoint = Input.endpoint(endpointBox.text.toString())
            val typed = secretBox.text.toString()
            val newSecret = if (typed.isBlank() && settings.hasSecret) null else Input.secret(typed)
            sims = rows.associate { row ->
                val number = row.number.text.toString()
                // A SIM that is off may have no number, but one that is on must.
                val clean = if (row.enabled.isChecked || number.isNotBlank()) {
                    try {
                        Input.number(number)
                    } catch (e: IllegalArgumentException) {
                        throw IllegalArgumentException("${row.sim.label}: ${e.message}")
                    }
                } else {
                    ""
                }
                row.sim.subscriptionId to SimSetting(row.enabled.isChecked, clean)
            }
            settings.save(endpoint, newSecret, sims)
            endpointBox.setText(endpoint)
            secretBox.text.clear()
            showSecretHint()
        } catch (e: IllegalArgumentException) {
            result.text = getString(R.string.not_saved, e.message)
            return
        }

        val number = sims.values.firstOrNull { it.enabled }?.number
        if (number == null) {
            result.setText(R.string.saved_none_on)
            return
        }
        val save = findViewById<Button>(R.id.save)
        save.isEnabled = false
        result.setText(R.string.checking)
        thread(name = "check") {
            val secret = settings.secret()
            val outcome = if (secret == null) {
                Outcome(false, "the secret can't be read back, enter it again")
            } else {
                ReceiveClient.check(Input.address(settings.endpoint, number), secret)
            }
            runOnUiThread {
                save.isEnabled = true
                result.text = getString(if (outcome.ok) R.string.saved_ok else R.string.saved_problem, outcome.text)
            }
        }
    }

    private fun View.show(visible: Boolean) {
        visibility = if (visible) View.VISIBLE else View.GONE
    }

    private companion object {
        val PERMISSIONS = arrayOf(
            Manifest.permission.RECEIVE_SMS,
            Manifest.permission.READ_PHONE_STATE,
            Manifest.permission.READ_PHONE_NUMBERS
        )
    }
}
