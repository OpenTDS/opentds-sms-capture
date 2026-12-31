// SPDX-License-Identifier: MIT
// Copyright (c) 2026 Test Data Services Pty. Ltd.
package au.com.testdataservices.opentds.smscapture

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.telephony.SubscriptionManager

/** An active SIM. [suggestedNumber] is empty when the SIM doesn't know its own number, which is common. */
data class Sim(val subscriptionId: Int, val label: String, val suggestedNumber: String)

object Sims {
    fun allowed(context: Context) =
        granted(context, Manifest.permission.READ_PHONE_STATE) &&
            granted(context, Manifest.permission.READ_PHONE_NUMBERS)

    /** The active SIMs in slot order; empty without the Phone permission. */
    @SuppressLint("MissingPermission") // allowed() checks them
    fun active(context: Context): List<Sim> {
        if (!allowed(context)) return emptyList()
        val manager = context.getSystemService(SubscriptionManager::class.java) ?: return emptyList()
        return manager.activeSubscriptionInfoList.orEmpty()
            .sortedBy { it.simSlotIndex }
            .map { info ->
                @Suppress("DEPRECATION") // the replacement needs Android 13
                val number = if (Build.VERSION.SDK_INT >= 33) {
                    manager.getPhoneNumber(info.subscriptionId)
                } else {
                    info.number
                }
                Sim(
                    info.subscriptionId,
                    "SIM ${info.simSlotIndex + 1} (${info.displayName ?: info.carrierName})",
                    number.orEmpty()
                )
            }
    }

    /** The SIM a received text came in on, or null if the phone doesn't say and there is more than one. */
    fun receiving(context: Context, intent: Intent): Int? {
        // Newer Android versions use the first name; the second is the older one.
        for (name in listOf(SubscriptionManager.EXTRA_SUBSCRIPTION_INDEX, "subscription")) {
            val id = intent.getIntExtra(name, SubscriptionManager.INVALID_SUBSCRIPTION_ID)
            if (id != SubscriptionManager.INVALID_SUBSCRIPTION_ID) return id
        }
        return active(context).singleOrNull()?.subscriptionId
    }

    private fun granted(context: Context, permission: String) =
        context.checkSelfPermission(permission) == PackageManager.PERMISSION_GRANTED
}
