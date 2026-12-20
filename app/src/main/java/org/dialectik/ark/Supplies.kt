package org.dialectik.ark

import org.json.JSONObject

enum class SupplyCategory(
 val id:String,
 val label:String,
 val knowledgeTopic:KnowledgeTopic,
 val knowledgeQuery:String
) {
 WATER("water","Water",KnowledgeTopic.WATER,"water"),
 FOOD("food","Food",KnowledgeTopic.FOOD,"food"),
 POWER("power","Power & light",KnowledgeTopic.PREPAREDNESS,"emergency"),
 SHELTER("shelter","Shelter & warmth",KnowledgeTopic.PREPAREDNESS,"emergency"),
 HEALTH("health","Health",KnowledgeTopic.HEALTH,"health"),
 HYGIENE("hygiene","Hygiene & sanitation",KnowledgeTopic.WATER,"sanitation"),
 DOCUMENTS("documents","Documents",KnowledgeTopic.PREPAREDNESS,"plan"),
 OTHER("other","Other",KnowledgeTopic.PREPAREDNESS,"")
}

data class CommonSupply(val name:String,val category:SupplyCategory,val unit:String)

data class SupplyItem(
 val name:String,
 val quantity:Double,
 val unit:String,
 val category:SupplyCategory,
 val expiry:String="",
 val location:String=""
)

data class SupplyCoverage(
 val category:SupplyCategory,
 val itemCount:Int,
 val summary:String
)

/** Counts recorded dates only; it makes no claim about whether an item is still safe. */
data class ExpirySummary(val expired:Int,val expiringSoon:Int,val nextExpiry:String?)

/**
 * Deterministic household supply defaults, categorisation and cautious
 * coverage estimates. Nothing here is a medical or emergency ration authority.
 */
object SupplyCatalog {
 val commonSupplies=listOf(
  CommonSupply("Water",SupplyCategory.WATER,"L"),
  CommonSupply("Water purification tablets",SupplyCategory.WATER,"items"),
  CommonSupply("Water container",SupplyCategory.WATER,"items"),
  CommonSupply("Rice",SupplyCategory.FOOD,"kg"),
  CommonSupply("Pasta",SupplyCategory.FOOD,"kg"),
  CommonSupply("Flour",SupplyCategory.FOOD,"kg"),
  CommonSupply("Canned beans",SupplyCategory.FOOD,"items"),
  CommonSupply("Canned fish",SupplyCategory.FOOD,"items"),
  CommonSupply("Cooking oil",SupplyCategory.FOOD,"L"),
  CommonSupply("Infant formula",SupplyCategory.FOOD,"items"),
  CommonSupply("Batteries",SupplyCategory.POWER,"items"),
  CommonSupply("Torch",SupplyCategory.POWER,"items"),
  CommonSupply("Portable radio",SupplyCategory.POWER,"items"),
  CommonSupply("Power bank",SupplyCategory.POWER,"items"),
  CommonSupply("Matches",SupplyCategory.POWER,"items"),
  CommonSupply("Blanket",SupplyCategory.SHELTER,"items"),
  CommonSupply("Sleeping bag",SupplyCategory.SHELTER,"items"),
  CommonSupply("Tarp",SupplyCategory.SHELTER,"items"),
  CommonSupply("First aid kit",SupplyCategory.HEALTH,"items"),
  CommonSupply("Prescription medicine",SupplyCategory.HEALTH,"items"),
  CommonSupply("Soap",SupplyCategory.HYGIENE,"items"),
  CommonSupply("Toothpaste",SupplyCategory.HYGIENE,"items"),
  CommonSupply("Sanitary pads",SupplyCategory.HYGIENE,"items"),
  CommonSupply("Toilet paper",SupplyCategory.HYGIENE,"items"),
  CommonSupply("Hand sanitiser",SupplyCategory.HYGIENE,"L"),
  CommonSupply("Important documents copy",SupplyCategory.DOCUMENTS,"items")
 )

 fun category(id:String):SupplyCategory?=SupplyCategory.entries.firstOrNull { it.id==id }

 fun searchCommon(query:String,limit:Int=12):List<CommonSupply> {
  val tokens=query.trim().lowercase(java.util.Locale.ROOT).split(Regex("\\s+")).filter { it.isNotBlank() }
  return commonSupplies.filter { supply ->
   val haystack=(supply.name+" "+supply.category.label+" "+supply.unit).lowercase(java.util.Locale.ROOT)
   tokens.all { haystack.contains(it) }
  }.take(limit.coerceAtLeast(0))
 }

 fun inferCategory(name:String,unit:String):SupplyCategory {
  val cleanName=name.trim().lowercase(java.util.Locale.ROOT)
  commonSupplies.firstOrNull { it.name.equals(name.trim(),ignoreCase=true) }?.let { return it.category }
  val names=mapOf(
   SupplyCategory.WATER to listOf("water","bottle","purif"),
   SupplyCategory.FOOD to listOf("food","rice","pasta","flour","bean","fish","oil","formula","milk","meal","fruit","vegetable"),
   SupplyCategory.POWER to listOf("battery","batteries","torch","radio","power bank","charger","candle","match","lamp","light"),
   SupplyCategory.SHELTER to listOf("blanket","sleeping","tarp","tent","shelter","mat"),
   SupplyCategory.HEALTH to listOf("medicine","medical","first aid","bandage","medicine","pain"),
   SupplyCategory.HYGIENE to listOf("soap","sanitiser","sanitizer","sanitary","tooth","hygiene","toilet","bleach","soap","shampoo"),
   SupplyCategory.DOCUMENTS to listOf("document","passport","certificate","contact list","record")
  )
  for(category in listOf(SupplyCategory.HEALTH,SupplyCategory.HYGIENE,SupplyCategory.DOCUMENTS,
   SupplyCategory.FOOD,SupplyCategory.POWER,SupplyCategory.SHELTER,SupplyCategory.WATER)) {
   if(names.getValue(category).any { cleanName.contains(it) }) return category
  }
  val cleanUnit=unit.trim().lowercase(java.util.Locale.ROOT)
  if(cleanUnit in setOf("l","litre","litres","liter","liters")) return SupplyCategory.WATER
  return SupplyCategory.OTHER
 }

 fun formatQuantity(value:Double):String {
  if(!value.isFinite()) return "0"
  val rounded=java.math.BigDecimal.valueOf(value).setScale(2,java.math.RoundingMode.HALF_UP).stripTrailingZeros()
  return if(rounded.scale()<0) rounded.setScale(0).toPlainString() else rounded.toPlainString()
 }

 fun adjusted(quantity:Double,delta:Double):Double? {
  if(!quantity.isFinite() || !delta.isFinite()) return null
  val candidate=quantity+delta
  if(!candidate.isFinite() || candidate<0 || candidate>1_000_000_000) return null
  return candidate
 }

 fun normalizeExpiry(input:String):String? {
  val text=input.trim()
  if(text.isEmpty()) return ""
  if(!text.matches(Regex("\\d{4}-\\d{2}-\\d{2}"))) return null
  return runCatching { java.time.LocalDate.parse(text).toString() }.getOrNull()
 }

 fun fromJson(item:JSONObject):SupplyItem? = fromFields(
  item.optString("name"),item.optDouble("quantity",Double.NaN),item.optString("unit"),
  item.optString("category"),item.optString("expiry"),item.optString("location")
 )

 /** Validates stored/legacy fields independently of Android's JSONObject stub for JVM tests. */
 fun fromFields(name:String?,quantity:Double,unit:String?,categoryId:String?,expiryInput:String?,location:String?):SupplyItem? {
  val cleanName=name.orEmpty().trim()
  val cleanUnit=unit.orEmpty().trim()
  if(cleanName.isBlank() || cleanUnit.isBlank() || cleanName.length>100 || cleanUnit.length>30 ||
     !quantity.isFinite() || quantity<0 || quantity>1_000_000_000) return null
  val normalizedExpiry=normalizeExpiry(expiryInput.orEmpty()) ?: ""
  return SupplyItem(
   cleanName,quantity,cleanUnit,
   category(categoryId.orEmpty().trim()) ?: inferCategory(cleanName,cleanUnit),
   normalizedExpiry,
   location.orEmpty().trim().take(80)
  )
 }

 fun toJson(item:SupplyItem):JSONObject=JSONObject()
  .put("name",item.name).put("quantity",item.quantity).put("unit",item.unit)
  .put("category",item.category.id).put("expiry",item.expiry).put("location",item.location)

 fun litersOf(item:SupplyItem):Double? {
  val unit=item.unit.trim().lowercase(java.util.Locale.ROOT)
  return if(item.category==SupplyCategory.WATER && unit in setOf("l","litre","litres","liter","liters"))
   item.quantity.takeIf { it.isFinite() && it>=0 } else null
 }

 /** Planning estimate only: 4 L per person per day for drinking and basic hygiene. */
 fun waterDays(liters:Double,people:Int,litersPerPersonPerDay:Double=4.0):Double? {
  if(!liters.isFinite() || liters<0 || people<=0 || !litersPerPersonPerDay.isFinite() || litersPerPersonPerDay<=0)
   return null
  return (liters/(people*litersPerPersonPerDay)).takeIf { it.isFinite() }
 }

 fun coverage(items:List<SupplyItem>,people:Int):List<SupplyCoverage> {
  val household=people.coerceAtLeast(1)
  return SupplyCategory.entries.map { category ->
   val matching=items.filter { it.category==category }
   val summary=when {
    matching.isEmpty() -> "Not recorded yet"
    category==SupplyCategory.WATER -> {
     val amounts=matching.mapNotNull { litersOf(it) }
     if(amounts.isEmpty()) matching.size.toString()+" item"+(if(matching.size==1) "" else "s")+
      " recorded · add litres for a planning estimate"
     else {
      val total=amounts.sum()
      val days=waterDays(total,household)
      val unknown=matching.size-amounts.size
      val estimate=if(days==null) "Water recorded"
       else if(days<1) "Less than 1 day of water at 4 L per person for "+household+" "+(if(household==1) "person" else "people")
       else "About "+kotlin.math.floor(days).toLong()+" "+(if(kotlin.math.floor(days)==1.0) "day" else "days")+
        " of water at 4 L per person for "+household+" "+(if(household==1) "person" else "people")
      estimate+" · planning estimate only, not a safe ration"+
       (if(unknown>0) " · "+unknown+" item"+(if(unknown==1) "" else "s")+" without litres" else "")
     }
    }
    else -> matching.size.toString()+" item"+(if(matching.size==1) "" else "s")+" recorded"
   }
   SupplyCoverage(category,matching.size,summary)
  }
 }

 fun expirySummary(items:List<SupplyItem>,today:java.time.LocalDate,soonDays:Long=30):ExpirySummary {
  val dates=items.filter { it.quantity>0 }.mapNotNull { item ->
   item.expiry.takeIf { it.isNotBlank() }?.let { runCatching { java.time.LocalDate.parse(it) }.getOrNull() }
  }
  val soon=today.plusDays(soonDays.coerceAtLeast(0))
  return ExpirySummary(
   expired=dates.count { it.isBefore(today) },
   expiringSoon=dates.count { !it.isBefore(today) && !it.isAfter(soon) },
   nextExpiry=dates.filter { !it.isBefore(today) }.minOrNull()?.toString()
  )
 }

 fun matchesQuery(item:SupplyItem,query:String):Boolean {
  val tokens=query.trim().lowercase(java.util.Locale.ROOT).split(Regex("\\s+")).filter { it.isNotBlank() }
  if(tokens.isEmpty()) return true
  val haystack=listOf(item.name,item.category.label,item.unit,item.location,item.expiry)
   .joinToString(" ").lowercase(java.util.Locale.ROOT)
  return tokens.all { haystack.contains(it) }
 }
}
