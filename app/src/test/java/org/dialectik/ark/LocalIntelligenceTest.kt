package org.dialectik.ark

import org.junit.Assert.*
import org.junit.Test

class LocalIntelligenceTest {
    private val arm64=listOf("arm64-v8a")

    @Test fun eligibilityAndRankingAreSeparate() {
        val device=DeviceProfile(12_000_000_000L,8_000_000_000L,20_000_000_000L,arm64,35)
        val eligibleOnly=LocalModelPlanner.plan(device)
        assertNull(eligibleOnly.recommended)
        assertTrue(eligibleOnly.eligible.contains(LocalModelTier.EXTENDED))
        assertEquals(LocalModelTier.EXTENDED,LocalModelPlanner.plan(device,ModelPreference.QUALITY).recommended)
        assertEquals(LocalModelTier.LIGHT,LocalModelPlanner.plan(device,ModelPreference.STORAGE).recommended)
    }

    @Test fun usesAvailableNotTotalMemory() {
        val device=DeviceProfile(12_000_000_000L,1_000_000_000L,20_000_000_000L,arm64,35)
        assertTrue(LocalModelPlanner.plan(device).eligible.isEmpty())
    }

    @Test fun unknownOrUnsupportedHardwareFailsOpenly() {
        val unknown=DeviceProfile(12_000_000_000L,null,20_000_000_000L,arm64,35)
        assertTrue(LocalModelPlanner.plan(unknown).eligible.isEmpty())
        val wrongAbi=DeviceProfile(12_000_000_000L,8_000_000_000L,20_000_000_000L,listOf("x86"),35)
        assertTrue(LocalModelPlanner.plan(wrongAbi).eligible.isEmpty())
    }

    @Test fun storageAndMemoryLimitEligibility() {
        val device=DeviceProfile(5_000_000_000L,2_500_000_000L,3_000_000_000L,arm64,35)
        val plan=LocalModelPlanner.plan(device,ModelPreference.QUALITY)
        assertEquals(LocalModelTier.LIGHT,plan.recommended)
        assertFalse(plan.eligible.contains(LocalModelTier.BALANCED))
    }

    @Test fun contextReferencesNeverExposeArchiveUri() {
        val packet=AssistantContextBuilder.build(
            ReadinessCatalog.profile("general"),
            listOf(AssistantArchiveCandidate("Reference","kiwix.wikipedia.en","unverified"))
        )
        assertFalse(packet.displayText().contains("content://"))
    }
}
