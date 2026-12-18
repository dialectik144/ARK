package org.dialectik.ark

/**
 * User-facing fields suggested by the situation, kept separate from internal
 * storage and calculation code.
 */
enum class Situation {
    WATER, FOOD, ENERGY, GARDEN, SHELTER, FUEL
}

data class SituationField(
    val key: String,
    val label: String,
    val hint: String,
    val unit: String? = null,
    val supportsCalculation: Boolean = false
)

object SituationFields {
    fun forSituation(situation: Situation): List<SituationField> = when (situation) {
        Situation.WATER -> listOf(
            SituationField("people", "People", "How many people are you planning for?", supportsCalculation = true),
            SituationField("daily_water", "Daily water available", "Include drinking and essential use.", "litres", true),
            SituationField("storage", "Stored water", "How much usable water is already stored?", "litres", true),
            SituationField("purification", "Water treatment", "For example: boiling, filter or tablets.")
        )
        Situation.FOOD -> listOf(
            SituationField("people", "People", "How many people are you planning for?", supportsCalculation = true),
            SituationField("days", "Days to cover", "How long should your supplies last?", "days", true),
            SituationField("diet", "Dietary needs", "Allergies, age-related needs or other requirements."),
            SituationField("cooking", "Cooking available", "For example: gas, electric, fire or none.")
        )
        Situation.ENERGY -> listOf(
            SituationField("power_source", "Power source", "For example: mains, solar, battery or generator."),
            SituationField("battery", "Stored energy", "Enter a known capacity if available.", "Wh", true),
            SituationField("daily_use", "Daily use", "Estimated essential use.", "Wh", true)
        )
        Situation.GARDEN -> listOf(
            SituationField("space", "Growing space", "How much usable space is available?", "square metres", true),
            SituationField("season", "Season", "The current or planned growing season."),
            SituationField("water", "Water available", "How much water can reach the growing area?", "litres/day", true),
            SituationField("soil", "Soil condition", "For example: healthy, dry, compacted or unknown.")
        )
        Situation.SHELTER -> listOf(
            SituationField("people", "People", "How many people need shelter?", supportsCalculation = true),
            SituationField("climate", "Weather conditions", "Heat, cold, rain, wind or other relevant conditions."),
            SituationField("space", "Usable space", "Approximate protected floor area.", "square metres", true)
        )
        Situation.FUEL -> listOf(
            SituationField("fuel_type", "Fuel type", "For example: petrol, diesel, gas or wood."),
            SituationField("quantity", "Amount available", "Enter a known quantity if available.", "litres", true),
            SituationField("daily_use", "Daily use", "Estimated essential use.", "litres/day", true),
            SituationField("equipment", "Equipment", "What needs to keep running?")
        )
    }
}
