package org.dialectik.ark

/**
 * Pure storage-aware ranking and low-storage preflight for Kiwix offline packs.
 *
 * Keeps at least [KiwixStoragePlanner.RESERVE_BYTES] of headroom as a safety
 * margin for Android OS and ARK local state. Never claims a pack fits when
 * either its size or available device storage is unknown, and never silently
 * queues a download that exceeds available storage.
 */
enum class PackStorageFit(val label: String, val sortRank: Int) {
 FITS("Fits storage", 0),
 TIGHT("Tight fit · low headroom", 1),
 UNKNOWN("Storage fit unknown", 2),
 INSUFFICIENT("Not enough storage", 3)
}

data class KiwixStorageAssessment(
 val entry: KiwixCatalogEntry,
 val fit: PackStorageFit,
 val availableBytes: Long?,
 val requiredWithReserveBytes: Long?,
 val shortfallBytes: Long?,
 val detail: String
) {
 val canQueue: Boolean get() = fit != PackStorageFit.INSUFFICIENT
}

object KiwixStoragePlanner {
 /** Safety headroom kept free on device storage (256 MiB). */
 const val RESERVE_BYTES: Long = 256L * 1024L * 1024L

 fun assess(entry: KiwixCatalogEntry, availableBytes: Long?): KiwixStorageAssessment {
  val size = entry.bytes?.takeIf { it > 0L }
  val avail = availableBytes?.takeIf { it >= 0L }
  if (size == null || avail == null) {
   return KiwixStorageAssessment(
    entry = entry,
    fit = PackStorageFit.UNKNOWN,
    availableBytes = avail,
    requiredWithReserveBytes = size?.let { safeAdd(it, RESERVE_BYTES) },
    shortfallBytes = null,
    detail = "Storage fit is unknown because either pack size or free device storage could not be determined."
   )
  }
  val withReserve = safeAdd(size, RESERVE_BYTES)
  return when {
   avail >= withReserve -> KiwixStorageAssessment(
    entry = entry,
    fit = PackStorageFit.FITS,
    availableBytes = avail,
    requiredWithReserveBytes = withReserve,
    shortfallBytes = null,
    detail = "Fits available app storage with at least 256 MB safety headroom."
   )
   avail >= size -> KiwixStorageAssessment(
    entry = entry,
    fit = PackStorageFit.TIGHT,
    availableBytes = avail,
    requiredWithReserveBytes = withReserve,
    shortfallBytes = null,
    detail = "Tight fit: enough space for the file, but less than 256 MB headroom will remain. Free space or choose a smaller edition if possible."
   )
   else -> {
    val shortfall = (withReserve - avail).coerceAtLeast(size - avail)
    KiwixStorageAssessment(
     entry = entry,
     fit = PackStorageFit.INSUFFICIENT,
     availableBytes = avail,
     requiredWithReserveBytes = withReserve,
     shortfallBytes = shortfall,
     detail = "Not enough app storage is currently available. Your existing offline library remains usable; free space or choose a smaller edition."
    )
   }
  }
 }

 /**
  * Orders editions deterministically by storage fit (FITS, TIGHT, UNKNOWN,
  * INSUFFICIENT), then smallest byte size first, then title.
  */
 fun plan(entries: List<KiwixCatalogEntry>, availableBytes: Long?): List<KiwixStorageAssessment> =
  entries.map { assess(it, availableBytes) }
   .sortedWith(
    compareBy<KiwixStorageAssessment> { it.fit.sortRank }
     .thenBy { it.entry.bytes ?: Long.MAX_VALUE }
     .thenBy { it.entry.title.lowercase(java.util.Locale.ROOT) }
   )

 /** Finds the smallest edition from [entries] that fits (or tightly fits) available storage. */
 fun smallestFittingAlternative(
  entries: List<KiwixCatalogEntry>,
  availableBytes: Long?,
  excludeId: String
 ): KiwixCatalogEntry? =
  plan(entries.filterNot { it.id == excludeId }, availableBytes)
   .firstOrNull { it.fit == PackStorageFit.FITS || it.fit == PackStorageFit.TIGHT }
   ?.entry

 fun optionLabel(assessment: KiwixStorageAssessment, formatBytes: (Long?) -> String): String =
  assessment.entry.title + " • " + formatBytes(assessment.entry.bytes) + " · " + assessment.fit.label

 private fun safeAdd(a: Long, b: Long): Long =
  if (Long.MAX_VALUE - a < b) Long.MAX_VALUE else a + b
}
