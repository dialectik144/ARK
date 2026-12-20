package org.dialectik.ark

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ConsumerPresentationTest {
 @Test fun primaryNavigationHasFiveDistinctDestinationsAndReturnsHome() {
  assertEquals(listOf("Home", "Library", "Search", "Ask ARK", "More"), ArkPage.tabs.map { it.tabLabel })
  ArkPage.tabs.forEach { assertEquals(it, it.tab) }
  ArkPage.tabs.drop(1).forEach { assertEquals(ArkPage.HOME, it.backDestination()) }
  assertNull(ArkPage.HOME.backDestination())
 }

 @Test fun nestedDestinationsKeepTheirPrimaryTabAndImmediateParent() {
  assertEquals(ArkPage.LIBRARY, ArkPage.ACQUIRE.tab)
  assertEquals(ArkPage.MORE, ArkPage.SETUP.tab)
  assertEquals(ArkPage.ASK, ArkPage.SETUP.backDestination(ArkPage.ASK))
  assertEquals(ArkPage.HOME, ArkPage.SETUP.backDestination(ArkPage.HOME))
  assertEquals(ArkPage.MORE, ArkPage.SUPPLIES.tab)
  assertEquals(ArkPage.PREPAREDNESS, ArkPage.SUPPLIES.backDestination())
  assertEquals(ArkPage.PREPAREDNESS, ArkPage.CALCULATOR.backDestination())
  assertEquals(ArkPage.MORE, ArkPage.KNOWLEDGE_DIRECTORY.tab)
  assertEquals(ArkPage.MORE, ArkPage.KNOWLEDGE_DIRECTORY.backDestination())
 }

 @Test fun missingAccessOrLegacyBindingTakesPriorityOverPriorVerification() {
  val states=listOf(
   Triple(false,false,PackAccessState.RECONNECT),
   Triple(false,true,PackAccessState.RECONNECT),
   Triple(true,false,PackAccessState.REBIND),
   Triple(true,true,PackAccessState.READY))
  states.forEach { (access,binding,expected) -> assertEquals(expected, packAccessState(access, binding)) }
  assertEquals("Reconnect this download to keep using it.", knowledgeAvailability(false, true, true))
  assertEquals("This download needs to be added again.", knowledgeAvailability(true, false, true))
  assertEquals("Ready offline · Verified download", knowledgeAvailability(true, true, true))
  assertEquals("Ready offline", knowledgeAvailability(true, true, false))
 }

 @Test fun firstRunLibraryLabelsDistinguishEmptySingularAndPluralStates() {
  assertEquals("No knowledge packs added yet.", packCountLabel(0))
  assertEquals("1 knowledge pack in your library.", packCountLabel(1))
  assertEquals("2 knowledge packs in your library.", packCountLabel(2))
 }
}
