// SPDX-License-Identifier: MIT
// Copyright (c) 2026 Test Data Services Pty. Ltd.
package au.com.testdataservices.opentds.smscapture

import java.net.URI
import java.net.URISyntaxException
import java.net.URL
import java.net.URLEncoder

/** Checks and tidies what is typed on the settings screen. Each throws [IllegalArgumentException] with a message to show. */
object Input {
    private const val RECEIVE_PATH = "/v1/sms/receive"

    /**
     * The full sms/receive address. Accepts the bare host, the /v1 base, or a complete address,
     * which is kept as it is so that a compatible service on another path also works.
     */
    fun endpoint(typed: String): String {
        val text = typed.trim()
        require(text.isNotEmpty()) { "Enter the endpoint." }
        val uri = try {
            URI(if ("://" in text) text else "https://$text")
        } catch (e: URISyntaxException) {
            throw IllegalArgumentException("The endpoint is not a valid web address.")
        }
        // The secret travels in a header, so it must never go over plain http.
        require(uri.scheme.equals("https", ignoreCase = true)) { "The endpoint must start with https://" }
        require(!uri.host.isNullOrEmpty() && uri.rawUserInfo == null && uri.rawFragment == null) {
            "The endpoint is not a valid web address."
        }
        val path = when (val p = uri.rawPath.orEmpty().trimEnd('/')) {
            "" -> RECEIVE_PATH
            "/v1" -> RECEIVE_PATH
            else -> p
        }
        val query = uri.rawQuery?.let { "?$it" }.orEmpty()
        return "https://${uri.rawAuthority}$path$query"
    }

    /** A phone number as digits with an optional leading +. */
    fun number(typed: String): String {
        val text = typed.filterNot { it.isWhitespace() || it in "-().\u2011" }
        require(Regex("\\+?[0-9]{8,15}").matches(text)) {
            "Enter the SIM's own number, 8 to 15 digits, e.g. +61400000000."
        }
        return text
    }

    /** A device key, under the same rule as the deployment: no spaces and no commas. */
    fun secret(typed: String): String {
        val text = typed.trim()
        require(text.isNotEmpty()) { "Enter the secret." }
        require(text.all { it in '!'..'~' && it != ',' }) {
            "The secret can't contain spaces, commas or accented characters."
        }
        return text
    }

    /** [endpoint] with number=[number], replacing any number already in it. */
    fun address(endpoint: String, number: String): URL {
        val base = endpoint.substringBefore('?')
        val others = endpoint.substringAfter('?', "").split('&')
            .filter { it.isNotEmpty() && !it.substringBefore('=').equals("number", ignoreCase = true) }
        val query = others + "number=${URLEncoder.encode(number, "UTF-8")}"
        return URL("$base?${query.joinToString("&")}")
    }
}
