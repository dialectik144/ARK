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

 @Test fun modelDownloadPinsTheRevisionAndRequiresTheActualModelFormat() {
  val revision="c".repeat(40)
  assertEquals("https://huggingface.co/repo/name/resolve/"+revision+"/model.litertlm?download=true",
   modelDownloadUrl("repo/name",revision,"model.litertlm"))
  assertNull(modelDownloadUrl("repo/name","main","model.litertlm"))
  assertNull(modelDownloadUrl("repo/name",revision,"model.gguf"))
 }

 @Test fun aVerifiedHashMakesTheMeasuredSizeExact() {
  val estimate=KiwixDownloadTask(1,"kiwix.pack","Title",1024,"https://example.org/x.sha256",null,null,false,"https://example.org/x.zim")
  assertFalse(estimate.verified)
  assertEquals(DownloadSizeState.UNKNOWN,downloadSizeState(estimate.expectedBytes.takeIf { estimate.bytesExact },1000))
  val verified=estimate.copy(verifiedSha256="a".repeat(64),expectedBytes=1000,bytesExact=true)
  assertEquals(ArchiveFingerprint(1000,"a".repeat(64)),verified.verifiedFingerprint)
  assertEquals(DownloadSizeState.MISMATCH,downloadSizeState(verified.expectedBytes,999))
 }

 @Test fun opdsMetalinkResolvesToBinaryDownloadInsteadOfDescriptorOrWebPage() {
  val feed="""<feed xmlns="http://www.w3.org/2005/Atom"><entry>
   <id>id</id><title>Wikipedia</title><name>wikipedia_en_all</name>
   <link rel="http://opds-spec.org/acquisition/open-access" href="https://browse.library.kiwix.org/page"/>
   <link rel="http://opds-spec.org/acquisition/open-access" type="application/x-zim"
     href="https://lbo.download.kiwix.org/zim/wikipedia/sample.zim.meta4" length="1234"/>
   </entry></feed>"""
  val entry=KiwixOpdsParser.parse(feed.byteInputStream()).single()
  assertEquals("https://lbo.download.kiwix.org/zim/wikipedia/sample.zim",entry.downloadUrl)
  assertEquals(entry.downloadUrl+".meta4",entry.metalinkUrl)
  assertEquals(1234L,entry.bytes)
  assertEquals("kiwix.sample",entry.packageId)
  assertNull(entry.expectedSha256)
 }

 @Test fun distinctArchivesReceiveDistinctPackageIdentitiesEvenWhenKiwixReusesName() {
  val feed="""<feed xmlns="http://www.w3.org/2005/Atom">
   <entry><id>a</id><title>Wikipedia no pictures</title><name>wikipedia_en_all</name>
    <link rel="http://opds-spec.org/acquisition/open-access" href="https://download.kiwix.org/zim/wikipedia/wikipedia_en_all_nopic_2026-06.zim" length="10"/></entry>
   <entry><id>b</id><title>Wikipedia maxi</title><name>wikipedia_en_all</name>
    <link rel="http://opds-spec.org/acquisition/open-access" href="https://download.kiwix.org/zim/wikipedia/wikipedia_en_all_maxi_2026-08.zim" length="10"/></entry>
   <entry><id>c</id><title>Wiktionary in Simple English</title><name>wiktionary_en-simple_all</name>
    <link rel="http://opds-spec.org/acquisition/open-access" href="https://download.kiwix.org/zim/wiktionary/wiktionary_en-simple_all_maxi_2026-09.zim" length="10"/></entry>
   <entry><id>d</id><title>Unsafe name fallback</title><name>unsafe name</name>
    <link rel="http://opds-spec.org/acquisition/open-access" href="https://download.kiwix.org/zim/other/unsafe name.zim" length="10"/></entry>
  </feed>"""
  val entries=KiwixOpdsParser.parse(feed.byteInputStream())
  assertEquals(listOf("kiwix.wikipedia_en_all_nopic_2026-06","kiwix.wikipedia_en_all_maxi_2026-08",
   "kiwix.wiktionary_en-simple_all_maxi_2026-09"),entries.map { it.packageId })
  assertEquals(3,entries.map { it.packageId }.distinct().size)
 }

 @Test fun metalinkUsesOnlyWholeFileHashForExactFilename() {
  val whole="a".repeat(64)
  val piece="b".repeat(64)
  val metadata="""<metalink xmlns="urn:ietf:params:xml:ns:metalink">
   <file name="sample.zim"><size>1234</size><pieces type="sha-256"><hash>$piece</hash></pieces>
   <hash type="sha-256">$whole</hash></file></metalink>"""
  val info=KiwixMetalinkParser.parse(metadata.byteInputStream(),"sample.zim")
  assertEquals(1234L,info.bytes)
  assertEquals(whole,info.sha256)
  assertThrows(IllegalStateException::class.java) {
   KiwixMetalinkParser.parse(metadata.byteInputStream(),"other.zim")
  }
 }

 @Test fun catalogueSizeCanBeRoundedButDownloadedSizeMustComeFromExactMetadata() {
  val listed=22470656L
  assertTrue(kiwixCatalogueSizeMatches(listed,listed))
  assertTrue(kiwixCatalogueSizeMatches(listed,listed-731))
  assertTrue(kiwixCatalogueSizeMatches(listed,listed+731))
  assertFalse(kiwixCatalogueSizeMatches(listed,listed+1024))
  assertFalse(kiwixCatalogueSizeMatches(listed+7,listed))
  assertFalse(kiwixCatalogueSizeMatches(listed,0))
 }

 @Test fun checksumParserReadsPlainPublisherHashAndRejectsMissingHash() {
  val digest="A".repeat(64)
  assertEquals(digest.lowercase(),KiwixChecksumClient.parse(digest+"  sample.zim\n"))
  assertThrows(IllegalStateException::class.java) { KiwixChecksumClient.parse("no checksum here") }
 }

 @Test fun catalogueRejectsUnsupportedCategoryLanguageAndCountBeforeAnyRequest() {
  assertThrows(IllegalArgumentException::class.java) { KiwixCatalogClient.entries("wikipedia","english") }
  assertThrows(IllegalArgumentException::class.java) { KiwixCatalogClient.entries("Wikipedia","eng") }
  assertThrows(IllegalArgumentException::class.java) { KiwixCatalogClient.entries("wikipedia","eng",0) }
 }

 @Test fun nonZimLinksAreNotDownloadOptions() {
  val feed="""<feed><entry><id>id</id><title>Website</title>
   <link rel="http://opds-spec.org/acquisition/open-access" href="https://example.org/file.html"/>
   </entry></feed>"""
  assertTrue(KiwixOpdsParser.parse(feed.byteInputStream()).isEmpty())
 }

 @Test fun answerCheckingReadinessRequiresOneReconstructedAuthorityAndMatchingRevision() {
  val root=java.nio.file.Files.createTempDirectory("ark-readiness-test").toFile()
  try {
   val revision="a".repeat(64)
   val bytes="""{"schemaVersion":1,"rules":[{"ruleId":"r","propositionId":"p","evidenceId":"e","source":{"packageId":"knowledge.pack","documentId":"doc","revision":"$revision","spanId":null},"support":"SUPPORTS"}]}""".toByteArray()
   val digest=java.security.MessageDigest.getInstance("SHA-256").digest(bytes).joinToString(""){"%02x".format(it)}
   val manifest=PackageManifest("rules.pack","1","Rules","Test","https://example.org/rules.json","json",bytes.size.toLong(),digest,"test-only",false,listOf("en"),emptyList(),emptyList(),payloadType=PackagePayloadType.RULESET)
   val authority=RulesetAuthorityPipeline.authorize(manifest,bytes,RulesetApprovalStore.approveExact(root,manifest,bytes))
   assertTrue(authority is RulesetAuthorityPipelineResult.Authorized)
   val knowledge=setOf(InstalledKnowledgeIdentity("knowledge.pack",revision))
   assertEquals(AnswerCheckingStatus.MISSING,answerCheckingStatus(emptyList(),knowledge))
   assertEquals(AnswerCheckingStatus.UNAVAILABLE,answerCheckingStatus(listOf(RulesetAuthorityPipelineResult.Rejected("rejected")),knowledge))
   assertEquals(AnswerCheckingStatus.UNAVAILABLE,answerCheckingStatus(listOf(authority,authority),knowledge))
   assertEquals(AnswerCheckingStatus.DIFFERENT_KNOWLEDGE,answerCheckingStatus(listOf(authority),setOf(InstalledKnowledgeIdentity("knowledge.pack","b".repeat(64)))))
   assertEquals(AnswerCheckingStatus.DIFFERENT_KNOWLEDGE,answerCheckingStatus(listOf(authority),emptySet()))
   assertEquals(AnswerCheckingStatus.AVAILABLE,answerCheckingStatus(listOf(authority),knowledge))
  } finally { root.deleteRecursively() }
 }
}
