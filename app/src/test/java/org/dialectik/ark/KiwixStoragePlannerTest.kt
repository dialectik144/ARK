package org.dialectik.ark

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class KiwixStoragePlannerTest {

 private fun entry(id: String, title: String, bytes: Long?): KiwixCatalogEntry =
  KiwixCatalogEntry(
   id = id,
   title = title,
   summary = "Summary for $title",
   bytes = bytes,
   downloadUrl = "https://download.kiwix.org/zim/$id.zim",
   checksumUrl = null
  )

 @Test
 fun assessDistinguishesFitsTightInsufficientAndUnknown() {
  val reserve = KiwixStoragePlanner.RESERVE_BYTES
  val halfGb = 500L * 1024L * 1024L

  val fits = KiwixStoragePlanner.assess(entry("a", "Pack A", halfGb), halfGb + reserve)
  assertEquals(PackStorageFit.FITS, fits.fit)
  assertTrue(fits.canQueue)
  assertNull(fits.shortfallBytes)

  val tight = KiwixStoragePlanner.assess(entry("b", "Pack B", halfGb), halfGb + 10L * 1024L * 1024L)
  assertEquals(PackStorageFit.TIGHT, tight.fit)
  assertTrue(tight.canQueue)
  assertNull(tight.shortfallBytes)

  val insufficient = KiwixStoragePlanner.assess(entry("c", "Pack C", halfGb), 100L * 1024L * 1024L)
  assertEquals(PackStorageFit.INSUFFICIENT, insufficient.fit)
  assertFalse(insufficient.canQueue)
  assertEquals(halfGb + reserve - 100L * 1024L * 1024L, insufficient.shortfallBytes)
  assertTrue(insufficient.detail.contains("Not enough app storage is currently available"))
  assertTrue(insufficient.detail.contains("existing offline library remains usable"))

  val unknownSize = KiwixStoragePlanner.assess(entry("d", "Pack D", null), 2_000_000_000L)
  assertEquals(PackStorageFit.UNKNOWN, unknownSize.fit)
  assertTrue(unknownSize.canQueue)

  val unknownFree = KiwixStoragePlanner.assess(entry("e", "Pack E", halfGb), null)
  assertEquals(PackStorageFit.UNKNOWN, unknownFree.fit)
  assertTrue(unknownFree.canQueue)
 }

 @Test
 fun planOrdersFittingSmallestFirstThenTightUnknownAndInsufficient() {
  val mb = 1024L * 1024L
  val available = 500L * mb
  val entries = listOf(
   entry("huge", "Wikipedia Full", 2000L * mb),
   entry("unknown", "Wikipedia Unknown", null),
   entry("tight", "Wikipedia Medium", 400L * mb),
   entry("small-b", "Wikipedia Small B", 120L * mb),
   entry("small-a", "Wikipedia Small A", 80L * mb)
  )

  val planned = KiwixStoragePlanner.plan(entries, available)
  assertEquals(
   listOf("small-a", "small-b", "tight", "unknown", "huge"),
   planned.map { it.entry.id }
  )
  assertEquals(
   listOf(PackStorageFit.FITS, PackStorageFit.FITS, PackStorageFit.TIGHT, PackStorageFit.UNKNOWN, PackStorageFit.INSUFFICIENT),
   planned.map { it.fit }
  )
 }

 @Test
 fun smallestFittingAlternativeSelectsSmallestUsableEditionOrNullWhenNoneFit() {
  val mb = 1024L * 1024L
  val entries = listOf(
   entry("huge", "Huge", 2000L * mb),
   entry("med", "Medium", 350L * mb),
   entry("small", "Small", 100L * mb)
  )

  val alt = KiwixStoragePlanner.smallestFittingAlternative(entries, 400L * mb, excludeId = "huge")
  assertNotNull(alt)
  assertEquals("small", alt!!.id)

  val none = KiwixStoragePlanner.smallestFittingAlternative(entries, 50L * mb, excludeId = "huge")
  assertNull(none)
 }
}
