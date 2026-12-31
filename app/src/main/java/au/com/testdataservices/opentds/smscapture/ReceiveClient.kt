// SPDX-License-Identifier: MIT
// Copyright (c) 2026 Test Data Services Pty. Ltd.
package au.com.testdataservices.opentds.smscapture

import org.json.JSONObject
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL

/** What happened to a request: [text] is short, and safe to show and keep. */
data class Outcome(val ok: Boolean, val text: String)

/** Talks to the OpenTDS sms/receive action. Blocking: call it off the main thread. */
object ReceiveClient {
    private const val CONNECT_TIMEOUT_MS = 5_000
    private const val READ_TIMEOUT_MS = 10_000

    private class Reply(val status: Int, val body: String)

    /** Sends one text. Tried once: a repeat after a lost reply would store the text twice. */
    fun send(address: URL, secret: String, sender: String?, body: String, timeMs: Long): Outcome =
        attempt {
            val json = JSONObject()
                .put("sender", sender ?: "unknown")
                .put("time", timeMs)
                .put("body", body)
            val reply = post(address, secret, json.toString())
            if (reply.status in 200..299) Outcome(true, "sent (${reply.status})") else problem(reply)
        }

    /**
     * Checks the address, secret and number without storing anything. sms/receive checks the
     * secret, then the number, then the text, so an empty object with everything else right
     * gets "400 No message text".
     */
    fun check(address: URL, secret: String): Outcome =
        attempt {
            val reply = post(address, secret, "{}")
            when {
                reply.status == 400 && "No message text" in reply.body ->
                    Outcome(true, "endpoint and secret accepted")
                reply.status in 200..299 ->
                    Outcome(false, "the address answered, but not as an OpenTDS sms/receive endpoint")
                else -> problem(reply)
            }
        }

    private fun attempt(request: () -> Outcome): Outcome =
        try {
            request()
        } catch (e: IOException) {
            Outcome(false, "no reply: ${e.javaClass.simpleName}")
        }

    private fun problem(reply: Reply): Outcome {
        val why = when (reply.status) {
            401 -> "the secret is wrong"
            403 -> if ("sms/receive is disabled" in reply.body) {
                "sms/receive is switched off: the deployment has no device keys"
            } else {
                "refused: check the endpoint address"
            }
            404 -> "nothing at that address: check the endpoint"
            429 -> "too many requests"
            in 300..399 -> "the address redirects elsewhere: enter the final address"
            in 500..599 -> "the service had an error"
            else -> "not accepted"
        }
        return Outcome(false, "$why (${reply.status})")
    }

    private fun post(address: URL, secret: String, json: String): Reply {
        val connection = address.openConnection() as HttpURLConnection
        try {
            connection.requestMethod = "POST"
            connection.connectTimeout = CONNECT_TIMEOUT_MS
            connection.readTimeout = READ_TIMEOUT_MS
            // Following a redirect would hand the secret to whichever host it names.
            connection.instanceFollowRedirects = false
            connection.useCaches = false
            connection.setRequestProperty("Content-Type", "application/json; charset=utf-8")
            connection.setRequestProperty("X-Device-Key", secret)
            val bytes = json.toByteArray(Charsets.UTF_8)
            connection.doOutput = true
            connection.setFixedLengthStreamingMode(bytes.size)
            connection.outputStream.use { it.write(bytes) }
            val status = connection.responseCode
            val stream = if (status >= 400) connection.errorStream else connection.inputStream
            return Reply(status, stream?.use { it.readBytes().toString(Charsets.UTF_8) }.orEmpty())
        } finally {
            connection.disconnect()
        }
    }
}
