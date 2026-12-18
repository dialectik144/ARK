package org.dialectik.ark
object ResourceMath {
 fun days(stock:Double?,people:Int?,rate:Double?):Double? {
  if(stock==null || people==null || rate==null || !stock.isFinite() || !rate.isFinite() || stock<0 || people<=0 || rate<=0) return null
  val daily=people*rate
  if(!daily.isFinite() || daily<=0) return null
  return (stock/daily).takeIf { it.isFinite() }
 }
}
