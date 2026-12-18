package org.dialectik.ark

import java.io.ByteArrayInputStream
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class KiwixOpdsParserTest {
    @Test fun parsesHttpsAcquisitionEntry() {
        val xml="""<feed xmlns="http://www.w3.org/2005/Atom"><entry><id>zim-1</id><title>Wikipedia EN</title><summary>Reference</summary><link rel="http://opds-spec.org/acquisition/open-access" href="https://download.example.org/wiki.zim" length="123"/></entry></feed>"""
        val entries=KiwixOpdsParser.parse(ByteArrayInputStream(xml.toByteArray()))
        assertEquals(1,entries.size)
        assertEquals("Wikipedia EN",entries.single().title)
        assertEquals(123L,entries.single().bytes)
        assertTrue(entries.single().downloadUrl.startsWith("https://"))
    }
}
