package org.dialectik.ark
import org.junit.Test
import org.junit.Assert.*
class ResourceMathTest {
 @Test fun duration() { assertEquals(5.0,ResourceMath.days(20.0,2,2.0)!!,0.0001) }
 @Test fun zeroStock() { assertEquals(0.0,ResourceMath.days(0.0,1,1.0)!!,0.0) }
 @Test fun invalidRate() { assertNull(ResourceMath.days(10.0,2,0.0)) }
 @Test fun invalidPeople() { assertNull(ResourceMath.days(10.0,0,1.0)) }
 @Test fun nonfinite() { assertNull(ResourceMath.days(Double.NaN,1,1.0)) }
}
