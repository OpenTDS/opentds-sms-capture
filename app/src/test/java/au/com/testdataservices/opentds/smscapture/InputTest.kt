// SPDX-License-Identifier: MIT
// Copyright (c) 2026 Test Data Services Pty. Ltd.
package au.com.testdataservices.opentds.smscapture

import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test

class InputTest {
    private fun refused(block: () -> Unit) {
        assertThrows(IllegalArgumentException::class.java) { block() }
    }

    @Test fun endpointIsCompleted() {
        val full = "https://api.example.com/v1/sms/receive"
        for (typed in listOf(
            "api.example.com", " https://api.example.com/ ", "https://api.example.com/v1",
            "https://api.example.com/v1/", full, "$full/", "HTTPS://api.example.com"
        )) assertEquals(typed, full, Input.endpoint(typed))
    }

    @Test fun endpointKeepsAnotherPathPortAndQuery() {
        assertEquals("https://h.example:8443/hook?a=1", Input.endpoint("https://h.example:8443/hook?a=1"))
    }

    @Test fun endpointRefusals() {
        for (typed in listOf(
            "", "  ", "http://api.example.com", "ftp://api.example.com", "https://",
            "https://user:pw@api.example.com", "https://api.example.com/#x", "not a url"
        )) refused { Input.endpoint(typed) }
    }

    @Test fun numberIsTidied() {
        assertEquals("+61400000000", Input.number(" +61 400-000 000 "))
        assertEquals("0400000000", Input.number("(04) 0000 0000"))
        for (typed in listOf("", "1234567", "12345678901234567", "04000x0000", "0400+000000")) refused { Input.number(typed) }
    }

    @Test fun secretFollowsTheDeploymentsRule() {
        assertEquals("aB3_-~!", Input.secret(" aB3_-~!\n"))
        for (typed in listOf("", " ", "a b", "a,b", "a\nb", "clé")) refused { Input.secret(typed) }
    }

    @Test fun addressCarriesTheNumberOnce() {
        assertEquals(
            "https://h.example/r?number=%2B61400000000",
            Input.address("https://h.example/r", "+61400000000").toString()
        )
        assertEquals(
            "https://h.example/r?a=1&number=0400000000",
            Input.address("https://h.example/r?Number=9&a=1", "0400000000").toString()
        )
    }
}
