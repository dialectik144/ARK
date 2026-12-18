package org.dialectik.ark

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class SituationFieldsTest {
    @Test
    fun waterShowsRelevantFieldsInPlainLanguage() {
        val fields = SituationFields.forSituation(Situation.WATER)
        assertEquals(listOf("People", "Daily water available", "Stored water", "Water treatment"), fields.map { it.label })
        assertTrue(fields.first { it.key == "storage" }.supportsCalculation)
    }

    @Test
    fun everySituationHasAUsefulStartingSet() {
        Situation.entries.forEach { situation ->
            val fields = SituationFields.forSituation(situation)
            assertTrue(fields.isNotEmpty())
            assertTrue(fields.none { it.label.contains("custom", ignoreCase = true) })
        }
    }
}
