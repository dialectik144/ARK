package org.dialectik.ark

import org.junit.Assert.*
import org.junit.Test

class AcquisitionPresentationTest {
 @Test fun acquireCopyDoesNotImplyEveryAddedPackIsPublisherVerified() {
  val copies=listOf(AcquisitionPresentation.acquireGuidance,AcquisitionPresentation.collectionsGuidance)
  copies.forEach { copy ->
   assertFalse("Acquire copy must not imply verification is required for addition: $copy",
    copy.contains("only added after verification"))
   assertFalse("Acquire copy must not imply verification is required for addition: $copy",
    copy.contains("verified before a pack is added"))
   assertFalse("Acquire copy must not imply verification is required for addition: $copy",
    copy.contains("checksums are verified before"))
   assertTrue("Acquire copy must state verification depends on publisher metadata: $copy",
    copy.contains("only when") && copy.contains("publisher") && copy.contains("metadata"))
   assertTrue("Acquire copy must state no-checksum packs can still be added as publisher-unverified: $copy",
    copy.contains("can still be added") && copy.contains("publisher-unverified"))
  }
 }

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
  val verified=estimate.recordVerifiedHash("a".repeat(64),1000)
  assertEquals(1000L,verified.expectedBytes)
  assertTrue(verified.bytesExact)
  assertEquals(ArchiveFingerprint(1000,"a".repeat(64)),verified.verifiedFingerprint)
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
   val authority=RulesetAuthorityPipeline.authorize(manifest,bytes,RulesetApprovalStore.approveExact(root,manifest,bytes,RulesetApprovalStore.beginConfirmation(manifest,bytes).confirm()))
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

 @Test fun pendingIsQueuedWithoutPercentEvenWhenTotalIsKnown() {
  // DownloadManager STATUS_PENDING=1
  val p=kiwixDownloadProgress(1,0,500,1000)
  assertEquals(KiwixDownloadState.PENDING,p.state)
  assertEquals("Download queued.",p.label)
  assertNull(p.percent)
  assertTrue(p.active); assertFalse(p.complete); assertFalse(p.failed)
 }

 @Test fun runningPercentOnlyForKnownTotalAndClamped() {
  // DownloadManager STATUS_RUNNING=2
  assertEquals(25,kiwixDownloadProgress(2,0,50,200).percent)
  assertEquals("Downloading 25%.",kiwixDownloadProgress(2,0,50,200).label)
  assertEquals(0,kiwixDownloadProgress(2,0,0,200).percent)
  assertEquals(100,kiwixDownloadProgress(2,0,999,200).percent)
  assertEquals(0,kiwixDownloadProgress(2,0,-5,200).percent)
  assertEquals(50,kiwixDownloadProgress(2,0,Long.MAX_VALUE/2,Long.MAX_VALUE-1).percent)
  val unknown=kiwixDownloadProgress(2,0,50,0)
  assertEquals(KiwixDownloadState.RUNNING,unknown.state)
  assertNull(unknown.percent)
  assertEquals("Downloading\u2026",unknown.label)
  assertNull(kiwixDownloadProgress(2,0,50,-1).percent)
 }

 @Test fun pausedReasonsStayHonestWithoutPercent() {
  // STATUS_PAUSED=4; PAUSED_WAITING_TO_RETRY=1, PAUSED_WAITING_FOR_NETWORK=2, PAUSED_QUEUED_FOR_WIFI=3
  assertEquals("Connection interrupted \u00b7 waiting to retry.",kiwixDownloadProgress(4,1,50,200).label)
  assertEquals("Waiting for a network connection.",kiwixDownloadProgress(4,2,50,200).label)
  assertEquals("Waiting for Wi-Fi.",kiwixDownloadProgress(4,3,50,200).label)
  assertEquals("Download paused by Android.",kiwixDownloadProgress(4,4,50,200).label)
  val paused=kiwixDownloadProgress(4,3,50,200)
  assertEquals(KiwixDownloadState.PAUSED,paused.state)
  assertNull(paused.percent)
  assertTrue(paused.active)
 }

 @Test fun successFailureAndUnavailableAreTerminalAndHonest() {
  // STATUS_SUCCESSFUL=8, STATUS_FAILED=16; ERROR_INSUFFICIENT_SPACE=1006
  val done=kiwixDownloadProgress(8,0,200,200)
  assertTrue(done.complete); assertFalse(done.failed); assertFalse(done.active)
  assertEquals("Downloaded.",done.label); assertNull(done.percent)
  val space=kiwixDownloadProgress(16,1006,0,0)
  assertTrue(space.failed)
  assertEquals("Download failed \u00b7 free up storage and try again.",space.label)
  assertEquals("Download failed \u00b7 publisher returned HTTP 404.",kiwixDownloadProgress(16,4404,0,0).label)
  assertEquals("Download failed \u00b7 publisher returned HTTP 404.",kiwixDownloadProgress(16,404,0,0).label)
  assertEquals("Download failed (Android code 1000).",kiwixDownloadProgress(16,1000,0,0).label)
  val unavailable=KiwixDownloadProgress.unavailable()
  assertEquals(KiwixDownloadState.UNAVAILABLE,unavailable.state)
  assertEquals("Download record is unavailable.",unavailable.label)
  assertTrue(unavailable.failed); assertFalse(unavailable.complete); assertFalse(unavailable.active)
  val unknownStatus=kiwixDownloadProgress(0,0,0,0)
  assertEquals(KiwixDownloadState.UNAVAILABLE,unknownStatus.state)
  assertEquals("Download record is unavailable.",unknownStatus.label)
 }
}
