package org.dialectik.ark

import org.junit.Assert.assertEquals
import org.junit.Test

class ArkAppUpdatesTest {
 private val signer="a".repeat(64)
 private val otherSigner="b".repeat(64)

 private fun asset(code:Int,certificate:String=signer):ArkReleaseAsset {
  val tag="ark-apk-"+code
  val name="ARK-"+code+"-"+certificate+".apk"
  return ArkReleaseAsset(tag,name,"https://github.com/dialectik144/ARK/releases/download/"+tag+"/"+name,123)
 }

 @Test fun selectsNewestCompatibleUpgradeInsteadOfChangingSigningIdentity() {
  val expected=asset(12)
  assertEquals(ArkUpdateStatus.Available(ArkUpdate(12,expected.url)),
   selectArkUpdate(listOf(asset(13,otherSigner),asset(11),expected),10,signer))
  assertEquals(ArkUpdateStatus.DifferentSigner,selectArkUpdate(listOf(asset(11,otherSigner)),10,signer))
 }

 @Test fun ignoresCurrentAndOlderCodesAndRejectsWrongAssetDestinations() {
  assertEquals(ArkUpdateStatus.Current,selectArkUpdate(listOf(asset(9),asset(10)),10,signer))
  assertEquals(ArkUpdateStatus.NoPublishedBuild,selectArkUpdate(listOf(
   asset(11).copy(tag="unrelated"),asset(11).copy(size=0),asset(11).copy(url="https://example.org/ARK.apk")
  ),10,signer))
 }

 @Test fun offersTheNextStableSignedBuildAndKeepsCurrentInstallWhenNoCompatibleUpgradeExists() {
  val expected=asset(13)
  assertEquals(ArkUpdateStatus.Available(ArkUpdate(13,expected.url)),
   selectArkUpdate(listOf(asset(12),expected),12,signer))
  assertEquals(ArkUpdateStatus.Current,selectArkUpdate(listOf(asset(12),asset(12,otherSigner)),12,signer))
  assertEquals(ArkUpdateStatus.DifferentSigner,
   selectArkUpdate(listOf(asset(12),asset(13,otherSigner)),12,signer))
 }
}
