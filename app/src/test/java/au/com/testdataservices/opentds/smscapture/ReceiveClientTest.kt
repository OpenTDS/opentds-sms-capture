// SPDX-License-Identifier: MIT
// Copyright (c) 2026 Test Data Services Pty. Ltd.
package au.com.testdataservices.opentds.smscapture

import org.json.JSONObject
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.io.IOException
import java.net.InetAddress
import java.net.ServerSocket
import java.net.Socket
import java.net.URL
import kotlin.concurrent.thread

/** Runs the real client against a small server that answers as sms/receive does. */
class ReceiveClientTest {
    private lateinit var server: ServerSocket
    private var status = 200
    private var answer = "{}"
    private var location: String? = null
    private val paths = mutableListOf<String>()
    private var key: String? = null
    private var body = ""

    @Before fun start() {
        server = ServerSocket(0, 50, InetAddress.getByName("127.0.0.1"))
        thread(isDaemon = true) {
            while (true) {
                val socket = try { server.accept() } catch (e: IOException) { break }
                socket.use { serve(it) }
            }
        }
    }

    @After fun stop() = server.close()

    private fun serve(socket: Socket) {
        // ISO 8859-1 keeps one character per byte, so Content-Length counts characters here.
        val input = socket.getInputStream().bufferedReader(Charsets.ISO_8859_1)
        paths += input.readLine().split(' ')[1]
        val headers = generateSequence { input.readLine() }.takeWhile { it.isNotEmpty() }
            .associate { it.substringBefore(':').lowercase() to it.substringAfter(':').trim() }
        key = headers["x-device-key"]
        val received = CharArray(headers.getValue("content-length").toInt())
        var count = 0
        while (count < received.size) count += input.read(received, count, received.size - count)
        body = String(received).toByteArray(Charsets.ISO_8859_1).toString(Charsets.UTF_8)
        val more = location?.let { "Location: $it\r\n" }.orEmpty()
        socket.getOutputStream().write(
            ("HTTP/1.1 $status Test\r\nContent-Length: ${answer.length}\r\n${more}Connection: close\r\n\r\n$answer").toByteArray()
        )
    }

    private fun url() = URL("http://127.0.0.1:${server.localPort}/v1/sms/receive?number=%2B61400000000")

    private fun send() = ReceiveClient.send(url(), "k3y", "+61499999999", "Code \"123456\"\nok 👍", 1735689600000)

    @Test fun sendsTheTextTheSecretAndTheNumber() {
        assertEquals(Outcome(true, "sent (200)"), send())
        assertEquals("k3y", key)
        assertEquals(listOf("/v1/sms/receive?number=%2B61400000000"), paths)
        val json = JSONObject(body)
        assertEquals("+61499999999", json.getString("sender"))
        assertEquals("Code \"123456\"\nok 👍", json.getString("body"))
        assertEquals(1735689600000, json.getLong("time"))
    }

    @Test fun refusalsAreFailures() {
        for (code in listOf(400, 401, 403, 404, 429, 500, 503)) {
            status = code
            val outcome = send()
            assertFalse("$code", outcome.ok)
            assertTrue(outcome.text, "($code)" in outcome.text)
        }
    }

    @Test fun redirectIsNotFollowed() {
        status = 302
        location = "/elsewhere"
        assertFalse(send().ok)
        assertEquals("the secret must not go to a second address", 1, paths.size)
    }

    @Test fun noServerIsAFailureNotACrash() {
        val url = url()
        server.close()
        assertFalse(ReceiveClient.send(url, "k", "s", "b", 1).ok)
    }

    @Test fun checkPassesOnlyOnTheAnswerToAnEmptyText() {
        status = 400
        answer = """{"error": "No message text in the request body."}"""
        assertTrue(ReceiveClient.check(url(), "k3y").ok)
        assertEquals("{}", body)
        answer = """{"error": "'number' must contain digits."}"""
        assertFalse(ReceiveClient.check(url(), "k3y").ok)
        status = 200
        assertFalse(ReceiveClient.check(url(), "k3y").ok)
        status = 401
        assertFalse(ReceiveClient.check(url(), "k3y").ok)
    }
}
