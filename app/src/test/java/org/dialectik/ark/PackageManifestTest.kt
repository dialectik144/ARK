package org.dialectik.ark
import org.junit.Test
import org.junit.Assert.*
class PackageManifestTest {
 private val sample=PackageManifest("test.pack","1","Test","Fixture","https://example.org/test.zim","zim",80,"a".repeat(64),"test-only",false,listOf("en"),emptyList(),emptyList())
 @Test fun validFixture() { assertTrue(sample.problems().isEmpty()) }
 @Test fun rejectsUnsafeSource() { assertTrue(sample.copy(sourceUrl="file:///tmp/a").problems().isNotEmpty()) }
 @Test fun rejectsBadHash() { assertTrue(sample.copy(sha256="bad").problems().isNotEmpty()) }
 @Test fun rejectsExecutable() { assertTrue(sample.copy(format="apk").problems().isNotEmpty()) }
 @Test fun rejectsSelfDependency() { assertTrue(sample.copy(dependencies=listOf(sample.id)).problems().isNotEmpty()) }
 @Test fun cannotSkipTrust() { assertFalse(PackageLifecycle.allows(PackageState.ACQUIRING,PackageState.AVAILABLE)) }
 @Test fun permitsResume() { assertTrue(PackageLifecycle.allows(PackageState.INTERRUPTED,PackageState.ACQUIRING)) }
 @Test fun modelUsesSameLifecycleButTypedPayload() {
  val model=sample.copy(id="model.local",format="gguf",payloadType=PackagePayloadType.MODEL)
  assertTrue(model.problems().isEmpty())
  assertTrue(PackageLifecycle.allows(PackageState.DISCOVERED,PackageState.SELECTED))
 }
 @Test fun runtimeCannotSmuggleExecutablePayloadYet() {
  assertTrue(sample.copy(id="runtime.local",format="apk",payloadType=PackagePayloadType.RUNTIME).problems().isNotEmpty())
 }
}
