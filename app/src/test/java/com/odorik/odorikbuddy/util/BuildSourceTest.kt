package com.odorik.odorikbuddy.util

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class BuildSourceTest {

    @Test
    fun `sha256Hex gives lowercase hex of the digest`() {
        assertEquals(
            "ba7816bf8f01cfea414140de5dae2223b00361a396177a9cb410ff61f20015ad",
            BuildSource.sha256Hex("abc".toByteArray())
        )
    }

    @Test
    fun `own certificate digest is a lowercase SHA-256 hex string`() {
        // It is compared with sha256Hex output, so the format must match exactly.
        assertTrue(BuildSource.OWN_CERT_SHA256.matches(Regex("[0-9a-f]{64}")))
    }
}
