package org.dialectik.ark

/**
 * A related-title hit shown alongside exact search results.
 *
 * Presentation only: a related hit is never added to an evidence bundle and
 * makes no semantic coverage claim. [source] is the provenance-bearing
 * reference produced by reading the resolved content entry through the bound
 * archive, so its documentId remains the exact ZIM path used by Reader while
 * [displayTitle] is carried separately for headings, exactly as for exact
 * results. A hit exists only after that blob decoded as readable text, which
 * is what supports its "installed · readable" presentation.
 */
internal data class RelatedArticleHit(
    val archiveName:String,
    val source:SourceRef,
    val displayTitle:String,
    val excerpt:String
)

/** Related hits for one archive, plus problems kept distinct from a clean no-match. */
internal data class RelatedArchiveResult(
    val hits:List<RelatedArticleHit>,
    val problems:List<String>
)

internal object RelatedArticleSearch {
    internal const val MAX_EXCERPT_CHARS=240

    /**
     * Reads the bounded related-title entries from one already bound archive.
     *
     * [exactEntryIndex] is the resolved exact entry for the same query, when
     * one was found: it is never repeated as a related hit, even when the
     * exact match came from a path or redirect whose title differs from the
     * query variants. Per-entry read/decode failures are reported as problems
     * instead of failing the whole archive, and a title-index failure is
     * reported the same way, so an exact result from the same archive (for
     * example a path hit) is preserved while the related failure stays visible.
     */
    fun searchArchive(
        archiveName:String,
        source:RandomAccessSource,
        header:ZimHeader,
        packageId:String,
        revision:String,
        query:String,
        exactEntryIndex:Long?,
        progress:((Long,Long)->Unit)?=null
    ):RelatedArchiveResult {
        val entries=try {
            ZimDirectory.findRelatedByTitle(source,header,query,progress=progress)
        } catch(e:Exception) {
            return RelatedArchiveResult(emptyList(),listOf(archiveName+": "+(e.message ?: "Related title index could not be read.")))
        }
        val problems=mutableListOf<String>()
        val hits=mutableListOf<RelatedArticleHit>()
        for(entry in excludeExact(entries,exactEntryIndex)) {
            val read=try {
                ZimCluster.readBlobWithProvenance(source,header,entry,packageId,revision)
            } catch(e:Exception) {
                problems+=archiveName+": "+entry.title.ifBlank { entry.path }+": "+(e.message ?: "Related article could not be read.")
                continue
            }
            val text=QuestionRetriever.decodeReadableText(read.bytes)
            if(text.isNullOrBlank()) {
                problems+=archiveName+": "+entry.title.ifBlank { entry.path }+": content is not readable text."
                continue
            }
            hits+=RelatedArticleHit(
                archiveName,
                read.sourceRef,
                searchDisplayTitle(entry.title,entry.path),
                relatedExcerpt(text)
            )
        }
        return RelatedArchiveResult(hits,problems.distinct())
    }

    /** Drops the resolved exact entry and any duplicate resolved entries, preserving order. */
    internal fun excludeExact(entries:List<ZimEntry>,exactEntryIndex:Long?):List<ZimEntry> =
        entries.filter { it.index!=exactEntryIndex }.distinctBy { it.index }

    /** Bounded card excerpt; the ellipsis marks truncation and no surrogate pair is split. */
    internal fun relatedExcerpt(text:String):String =
        if(text.length<=MAX_EXCERPT_CHARS) text else text.takeUnicodeScalars(MAX_EXCERPT_CHARS)+"\u2026"
}
