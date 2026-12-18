package org.dialectik.ark

import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test

class LocalIntelligenceTest {
    @Test fun prefersLargestTierThatFits() {
        val device=DeviceProfile(12_000_000_000L,8_000_000_000L,20_000_000_000L,emptyList(),35)
        assertEquals(LocalModelTier.EXTENDED,LocalModelPlanner.plan(device).recommended)
    }

    @Test fun storageAndMemoryLimitTheRecommendation() {
        val device=DeviceProfile(5_000_000_000L,2_000_000_000L,3_000_000_000L,emptyList(),35)
        val plan=LocalModelPlanner.plan(device)
        assertEquals(LocalModelTier.LIGHT,plan.recommended)
        assertFalse(plan.compatible.contains(LocalModelTier.BALANCED))
    }

    @Test fun contextReferencesNeverExposeArchiveUri() {
        val archive=JSONObject().put("name","Reference").put("uri","content://private/archive.zim").put("packageId","kiwix.wikipedia.en")
        val packet=AssistantContextBuilder.build(ReadinessCatalog.profile("general"),listOf(archive))
        assertFalse(packet.displayText().contains("content://"))
    }
}
