package org.dialectik.ark

import java.io.ByteArrayInputStream
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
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

    @Test fun directKiwixLinkResolvesBesideFileMetalicDescriptor() {
        // OPDS may advertise the .zim directly (no meta4 link, no checksum);
        // the publisher descriptor beside the file carries exact size+SHA-256.
        val xml="""<feed xmlns="http://www.w3.org/2005/Atom"><entry><id>zim-2</id><title>Nollywood</title><link rel="http://opds-spec.org/acquisition/open-access" href="https://lb.download.kiwix.org/zim/wikipedia/wikipedia_en_nollywood_maxi_2026-10.zim" length="22470069"/></entry></feed>"""
        val entry=KiwixOpdsParser.parse(ByteArrayInputStream(xml.toByteArray())).single()
        assertEquals("https://lb.download.kiwix.org/zim/wikipedia/wikipedia_en_nollywood_maxi_2026-10.zim",entry.downloadUrl)
        assertEquals(entry.downloadUrl+".meta4",entry.metalinkUrl)
    }

    @Test fun directNonKiwixLinkGetsNoSynthesizedDescriptor() {
        val xml="""<feed xmlns="http://www.w3.org/2005/Atom"><entry><id>zim-3</id><title>Mirror</title><link rel="http://opds-spec.org/acquisition/open-access" href="https://mirror.example.org/wiki.zim" length="123"/></entry></feed>"""
        val entry=KiwixOpdsParser.parse(ByteArrayInputStream(xml.toByteArray())).single()
        assertNull(entry.metalinkUrl)
    }

    @Test fun explicitMetalicLinkIsPreserved() {
        val xml="""<feed xmlns="http://www.w3.org/2005/Atom"><entry><id>zim-4</id><title>Direct</title><link rel="http://opds-spec.org/acquisition/open-access" href="https://download.kiwix.org/zim/wikipedia/wiki_en_all_nopic_2026-01.zim.meta4" length="123"/></entry></feed>"""
        val entry=KiwixOpdsParser.parse(ByteArrayInputStream(xml.toByteArray())).single()
        assertEquals("https://download.kiwix.org/zim/wikipedia/wiki_en_all_nopic_2026-01.zim.meta4",entry.metalinkUrl)
        assertEquals("https://download.kiwix.org/zim/wikipedia/wiki_en_all_nopic_2026-01.zim",entry.downloadUrl)
    }
}
