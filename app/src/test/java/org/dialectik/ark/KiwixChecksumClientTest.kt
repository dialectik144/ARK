package org.dialectik.ark

import org.junit.Assert.assertEquals
import org.junit.Test

class KiwixChecksumClientTest {
    @Test fun extractsChecksumFromPublisherFile() {
        val hash="0123456789abcdef0123456789abcdef0123456789abcdef0123456789abcdef"
        assertEquals(hash,KiwixChecksumClient.parse(hash+"  wikipedia.zim"))
    }
    @Test(expected=IllegalStateException::class) fun rejectsMissingChecksum() {
        KiwixChecksumClient.parse("not a checksum")
    }
}
