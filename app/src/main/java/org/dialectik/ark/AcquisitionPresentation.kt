package org.dialectik.ark

/**
 * Copy for the Acquire screen. Publisher checksum verification is an
 * option only when publisher checksum metadata exists; a download
 * without one can still be added and remains publisher-unverified.
 */
internal object AcquisitionPresentation {
 const val acquireGuidance: String =
  "Download a knowledge file directly in ARK, then add it to your library. " +
   "Publisher checksum verification is available only when the publisher provides checksum metadata. " +
   "If no publisher checksum is available, the download can still be added, but it remains publisher-unverified."
 const val collectionsGuidance: String =
  "Collections: Wikipedia, Wikibooks, Wikivoyage, Wiktionary, Wikiversity, Wikisource, Wikinews, Wikiquote, Project Gutenberg, Stack Exchange, TED, PhET and more. " +
   "Publisher checksum verification is available only when publisher checksum metadata exists; " +
   "without one, a pack can still be added as publisher-unverified."
}
