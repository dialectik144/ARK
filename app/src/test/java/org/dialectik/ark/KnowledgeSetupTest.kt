package org.dialectik.ark

import org.junit.Assert.*
import org.junit.Test

class KnowledgeSetupTest {

    private fun source(id: String): KnowledgeSource = KnowledgeCatalog.sources.first { it.id == id }

    private fun presentation(
        id: String,
        region: String = "Global",
        readyKiwixPacks: Int = 0,
        pending: KnowledgePendingState = KnowledgePendingState.NONE
    ): KnowledgeSetupPresentation =
        KnowledgeSetupRules.presentation(source(id), region, readyKiwixPacks, pending)

    @Test fun inAppSourceIsFoundationalAndRecommendedUntilInstalled() {
        for (region in listOf("Global", "Australia", "United States")) {
            val item = presentation("kiwix", region)
            assertEquals(region, KnowledgeSetupRole.FOUNDATIONAL, item.role)
            assertEquals(region, KnowledgeSetupStateKind.RECOMMENDED, item.state)
            assertFalse(item.isInstalledReady)
            assertTrue(item.reason.contains("Start here"))
            assertTrue(item.reason.contains("Only a pack added to the library counts as installed"))
        }
    }

    @Test fun installedRequiresAnActuallyReadyKiwixPack() {
        val installed = presentation("kiwix", "Australia", readyKiwixPacks = 1)
        assertEquals(KnowledgeSetupStateKind.INSTALLED_READY, installed.state)
        assertTrue(installed.isInstalledReady)
        assertTrue(installed.reason.contains("registered and ready on this device"))
        // No ready pack recorded: the catalogue entry alone is never installed.
        assertFalse(presentation("kiwix", "Australia", readyKiwixPacks = 0).isInstalledReady)
    }

    @Test fun onlineSourcesAreNeverPresentedAsInstalled() {
        // Even with ready packs recorded elsewhere, external online-only
        // catalogue entries stay online-only and out of the library.
        val who = presentation("who", "Australia", readyKiwixPacks = 3)
        assertEquals(KnowledgeSetupStateKind.OPTIONAL, who.state)
        assertFalse(who.isInstalledReady)
        assertTrue(who.accessLabel.contains("Online only"))
        assertTrue(who.accessLabel.contains("not installed"))
        assertTrue(who.reason.contains("not installed in ARK"))

        val regional = presentation("redcross-au", "Australia", readyKiwixPacks = 3)
        assertEquals(KnowledgeSetupRole.REGIONAL, regional.role)
        assertEquals(KnowledgeSetupStateKind.RECOMMENDED, regional.state)
        assertFalse(regional.isInstalledReady)
        assertTrue(regional.accessLabel.contains("Online only"))
        assertTrue(regional.reason.contains("does not add it to ARK"))
        assertTrue(regional.reason.contains("available offline"))
    }

    @Test fun transferCompletionIsNotVerifiedInstalledOrReadable() {
        val complete = presentation("kiwix", "Global", pending = KnowledgePendingState.COMPLETE_NOT_ADDED)
        assertEquals(KnowledgeSetupStateKind.READY_TO_ADD, complete.state)
        assertFalse(complete.isInstalledReady)
        assertTrue(complete.reason.contains("not installed or readable yet"))
        assertTrue(complete.reason.contains("not yet checked against publisher metadata"))

        val active = presentation("kiwix", "Global", pending = KnowledgePendingState.ACTIVE)
        assertEquals(KnowledgeSetupStateKind.DOWNLOADING, active.state)
        assertFalse(active.isInstalledReady)
        assertTrue(active.reason.contains("will not be installed or readable until"))
    }

    @Test fun failedTransferIsUnavailableAndNotInstalled() {
        val failed = presentation("kiwix", "Global", pending = KnowledgePendingState.FAILED)
        assertEquals(KnowledgeSetupStateKind.UNAVAILABLE, failed.state)
        assertFalse(failed.isInstalledReady)
        assertTrue(failed.reason.contains("nothing was added"))
        assertTrue(failed.state.chipLabel.contains("not installed"))
    }

    @Test fun pendingPrecedencePrefersCompleteThenActiveThenFailed() {
        assertEquals(
            KnowledgePendingState.COMPLETE_NOT_ADDED,
            KnowledgeSetupRules.pendingState(
                listOf(KnowledgePendingState.FAILED, KnowledgePendingState.ACTIVE, KnowledgePendingState.COMPLETE_NOT_ADDED)
            )
        )
        assertEquals(
            KnowledgePendingState.ACTIVE,
            KnowledgeSetupRules.pendingState(listOf(KnowledgePendingState.FAILED, KnowledgePendingState.ACTIVE))
        )
        assertEquals(
            KnowledgePendingState.FAILED,
            KnowledgeSetupRules.pendingState(listOf(KnowledgePendingState.FAILED))
        )
        assertEquals(KnowledgePendingState.NONE, KnowledgeSetupRules.pendingState(emptyList()))
        assertEquals(KnowledgePendingState.NONE, KnowledgeSetupRules.pendingState(listOf(KnowledgePendingState.NONE)))
    }

    @Test fun regionalRoleFollowsConfiguredProfileRegion() {
        assertEquals(KnowledgeSetupRole.REGIONAL, KnowledgeSetupRules.roleFor(source("bom-au"), "Australia"))
        assertEquals(KnowledgeSetupRole.REGIONAL, KnowledgeSetupRules.roleFor(source("nsw-ses"), "Australia"))
        assertEquals(KnowledgeSetupRole.REGIONAL, KnowledgeSetupRules.roleFor(source("ses-vic"), "Australia"))
        assertEquals(KnowledgeSetupRole.REGIONAL, KnowledgeSetupRules.roleFor(source("bom-au"), "Australia · New South Wales"))
        assertEquals(KnowledgeSetupRole.SPECIALIST, KnowledgeSetupRules.roleFor(source("ses-vic"), "Australia · New South Wales"))
        assertEquals(KnowledgeSetupRole.SPECIALIST, KnowledgeSetupRules.roleFor(source("bom-au"), "Global"))
        assertEquals(KnowledgeSetupRole.SPECIALIST, KnowledgeSetupRules.roleFor(source("bom-au"), "United States"))
        assertEquals(KnowledgeSetupRole.REGIONAL, KnowledgeSetupRules.roleFor(source("fema"), "United States"))
        assertEquals(KnowledgeSetupRole.SPECIALIST, KnowledgeSetupRules.roleFor(source("fema"), "Australia"))
    }

    @Test fun groupingPartitionsEverySourceAndPreservesCatalogueOrder() {
        for (region in KnowledgeCatalog.regions) {
            val ordered = KnowledgeCatalog.search("", null, region)
            val groups = KnowledgeSetupRules.group(ordered, region)
            assertEquals(
                listOf(KnowledgeSetupRole.FOUNDATIONAL, KnowledgeSetupRole.REGIONAL, KnowledgeSetupRole.SPECIALIST),
                groups.keys.toList()
            )
            val flattened = groups.values.flatten()
            assertEquals(region, ordered.size, flattened.size)
            assertEquals(region, ordered.map { it.id }.toSet(), flattened.map { it.id }.toSet())
            assertEquals(region, flattened.size, flattened.map { it.id }.distinct().size)
            for ((role, members) in groups) {
                val expectedOrder = ordered.filter { KnowledgeSetupRules.roleFor(it, region) == role }
                assertEquals("$region/$role", expectedOrder, members)
            }
        }
    }

    @Test fun globalSourcesStayVisibleForEveryConfiguredRegion() {
        val globalIds = KnowledgeCatalog.sources.filter { it.region == "Global" }.map { it.id }.toSet()
        for (region in KnowledgeCatalog.regions) {
            val groups = KnowledgeSetupRules.group(KnowledgeCatalog.search("", null, region), region)
            val visible = groups.values.flatten().map { it.id }.toSet()
            assertTrue(region, visible.containsAll(globalIds))
            val regionalIds = groups.getValue(KnowledgeSetupRole.REGIONAL).map { it.id }.toSet()
            assertTrue(region, regionalIds.intersect(globalIds).isEmpty())
        }
    }

    @Test fun licenceAndSizeAreUnknownWhenCatalogueDoesNotKnowThem() {
        for (itemSource in KnowledgeCatalog.sources) {
            val item = KnowledgeSetupRules.presentation(itemSource, "Australia")
            assertEquals(itemSource.id, "Unknown", item.sizeLabel)
            assertEquals(itemSource.id, "Unknown", item.licenceLabel)
            assertEquals(itemSource.id, itemSource.formatNote, item.formatLabel)
            assertEquals(itemSource.id, itemSource.url, item.providerLabel)
        }
    }

    @Test fun blankFormatAndUnusableProviderLinkAreLabelledUnknown() {
        val synthetic = KnowledgeSource(
            id = "synthetic", name = "Synthetic", description = "Synthetic source",
            url = "http://not-https.example.org", tags = listOf("test"),
            topic = KnowledgeTopic.HEALTH, region = "Global",
            access = KnowledgeAccess.ONLINE, formatNote = " "
        )
        val item = KnowledgeSetupRules.presentation(synthetic, "Global")
        assertEquals(KnowledgeSetupStateKind.UNAVAILABLE, item.state)
        assertEquals("Unknown", item.formatLabel)
        assertEquals("Unknown", item.providerLabel)
        assertEquals("Unknown", item.sizeLabel)
        assertEquals("Unknown", item.licenceLabel)
    }

    @Test fun manualImportSourceIsOptionalAndNotRegistered() {
        val gutenberg = presentation("gutenberg", "Global")
        assertEquals(KnowledgeSetupRole.SPECIALIST, gutenberg.role)
        assertEquals(KnowledgeSetupStateKind.OPTIONAL, gutenberg.state)
        assertFalse(gutenberg.isInstalledReady)
        assertTrue(gutenberg.accessLabel.contains("Manual import"))
        assertTrue(gutenberg.reason.contains("no copy is registered"))
    }

    @Test fun specialistAndOtherRegionSourcesAreOptionalNotHidden() {
        val groups = KnowledgeSetupRules.group(KnowledgeCatalog.search("", null, "Australia"), "Australia")
        val specialistIds = groups.getValue(KnowledgeSetupRole.SPECIALIST).map { it.id }
        assertTrue(specialistIds.contains("who"))
        assertTrue(specialistIds.contains("fema"))
        assertTrue(specialistIds.contains("openstax"))
        assertEquals(KnowledgeSetupStateKind.OPTIONAL, presentation("fema", "Australia").state)
        assertEquals(KnowledgeSetupStateKind.OPTIONAL, presentation("openstax", "Australia").state)
    }

    @Test fun optionalTimeSensitiveRegionalSourceRemainsOptionalEvenForMatchingRegion() {
        for (region in listOf("Australia", "Australia · New South Wales")) {
            val fsanz = presentation("fsanz", region)
            assertEquals(region, KnowledgeCatalogueRole.OPTIONAL, fsanz.catalogueRole)
            assertEquals(region, KnowledgeSetupRole.SPECIALIST, fsanz.role)
            assertEquals(region, KnowledgeSetupStateKind.OPTIONAL, fsanz.state)
            assertFalse(region, fsanz.isInstalledReady)
            val groups = KnowledgeSetupRules.group(KnowledgeCatalog.search("", null, region), region)
            assertFalse(region, groups.getValue(KnowledgeSetupRole.REGIONAL).any { it.id == "fsanz" })
            assertTrue(region, groups.getValue(KnowledgeSetupRole.SPECIALIST).any { it.id == "fsanz" })
        }
        assertEquals(KnowledgeSetupRole.REGIONAL, presentation("redcross-au", "Australia").role)
        assertEquals(KnowledgeSetupStateKind.RECOMMENDED, presentation("redcross-au", "Australia").state)
    }

    @Test fun blankLanguageAndChecksumMetadataStayUnknown() {
        val synthetic = KnowledgeSource(
            id = "synthetic-meta", name = "Synthetic", description = "Synthetic source",
            url = "https://example.org", tags = listOf("test"),
            topic = KnowledgeTopic.HEALTH, region = "Global",
            access = KnowledgeAccess.ONLINE, formatNote = "Online guide",
            catalogueRole = KnowledgeCatalogueRole.OPTIONAL,
            language = " ", licenceStatus = " ", checksumStatus = " ", setupPurpose = ""
        )
        val item = KnowledgeSetupRules.presentation(synthetic, "Global")
        assertEquals("Unknown", item.languageLabel)
        assertEquals("Unknown", item.licenceLabel)
        assertEquals("Unknown", item.checksumLabel)
        assertEquals("Unknown", item.sizeLabel)
        assertEquals("", item.setupPurpose)
    }
}
