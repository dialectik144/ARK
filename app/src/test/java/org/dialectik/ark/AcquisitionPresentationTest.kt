package org.dialectik.ark

import org.junit.Assert.*
import org.junit.Test

class AcquisitionPresentationTest {
 @Test fun modelCatalogEntryCarriesExactInstallIdentity() {
  val e=ModelCatalogEntry("id","Balanced","desc","repo","model.litertlm",123,"a".repeat(64),"https://huggingface.co/repo/resolve/main/model.litertlm",true)
  assertTrue(e.filename.endsWith(".litertlm"))
  assertEquals(123,e.bytes)
  assertEquals(64,e.sha256.length)
  assertTrue(e.recommended)
 }
}
