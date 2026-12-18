package org.dialectik.ark

/** Index lookup outcomes, not factual coverage or evidence. */
sealed class ArchiveLookupOutcome {
 abstract val archiveName:String
 data class Match(override val archiveName:String,val entry:ZimEntry):ArchiveLookupOutcome()
 data class NoMatch(override val archiveName:String):ArchiveLookupOutcome()
 data class Unavailable(override val archiveName:String,val reason:String):ArchiveLookupOutcome()
}

object ExactArticleSearch {
 fun lookup(archiveName:String,find:()->ZimEntry?):ArchiveLookupOutcome =
  try {
   val entry=find()
   when {
    entry==null -> ArchiveLookupOutcome.NoMatch(archiveName)
    entry.kind!=ZimEntryKind.CONTENT -> ArchiveLookupOutcome.Unavailable(archiveName,"Resolved entry is not content.")
    else -> ArchiveLookupOutcome.Match(archiveName,entry)
   }
  } catch(e:Exception) {
   ArchiveLookupOutcome.Unavailable(archiveName,e.message ?: "Archive index could not be read.")
  }
}
