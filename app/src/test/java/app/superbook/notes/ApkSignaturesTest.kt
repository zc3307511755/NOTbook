package app.superbook.notes

import app.superbook.notes.update.ApkSignatures
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ApkSignaturesTest {
    @Test
    fun matchingSignerBytesAreAccepted() {
        val cert = byteArrayOf(1, 2, 3, 4)
        assertTrue(ApkSignatures.sameSigners(listOf(cert), listOf(cert.copyOf())))
    }

    @Test
    fun mismatchedOrMissingSignersAreRejected() {
        assertFalse(ApkSignatures.sameSigners(listOf(byteArrayOf(1)), listOf(byteArrayOf(2))))
        assertFalse(ApkSignatures.sameSigners(emptyList(), listOf(byteArrayOf(1))))
        assertFalse(ApkSignatures.sameSigners(listOf(byteArrayOf(1)), emptyList()))
    }
}
