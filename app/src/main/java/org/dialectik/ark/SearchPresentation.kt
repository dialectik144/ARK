package org.dialectik.ark

/**
 * Presentation-only display titles for exact search results.
 *
 * A title never replaces [SourceRef.documentId]: the documentId remains the
 * exact ZIM path used for Reader navigation and evidence identity. Titles are
 * keyed by the full source reference, so a title cannot leak across packages,
 * revisions or spans, and a new search replaces the whole map.
 */
internal fun searchDisplayTitle(articleTitle: String?, documentId: String): String =
 articleTitle?.trim()?.takeIf { it.isNotEmpty() } ?: documentId

internal class SearchDisplayTitles {
 private val titlesBySource = mutableMapOf<SourceRef, String?>()

 fun replace(titles: Map<SourceRef, String?>) {
  titlesBySource.clear()
  titlesBySource.putAll(titles)
 }

 fun clear() {
  titlesBySource.clear()
 }

 fun titleFor(source: SourceRef): String =
  searchDisplayTitle(titlesBySource[source], source.documentId)
}
