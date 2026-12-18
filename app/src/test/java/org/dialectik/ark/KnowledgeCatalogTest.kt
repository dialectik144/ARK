package org.dialectik.ark
import org.junit.Test
import org.junit.Assert.*
class KnowledgeCatalogTest {
 @Test fun uniqueIds() { assertEquals(KnowledgeCatalog.sources.size,KnowledgeCatalog.sources.map { it.id }.distinct().size) }
 @Test fun searchesTags() { assertTrue(KnowledgeCatalog.search("WATER").any { it.id=="who" }) }
 @Test fun unknownReturnsEmpty() { assertTrue(KnowledgeCatalog.search("zzzzunknown").isEmpty()) }
 @Test fun blankReturnsAll() { assertEquals(KnowledgeCatalog.sources,KnowledgeCatalog.search(" ")) }
}
