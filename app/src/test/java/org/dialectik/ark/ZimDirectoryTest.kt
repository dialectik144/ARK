package org.dialectik.ark

import java.nio.ByteBuffer
import java.nio.ByteOrder
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ZimDirectoryTest {
    private val bytes=ByteArray(1024)

    private fun source()=RandomAccessSource { position,destination ->
        if(position<0 || position>=bytes.size) -1
        else {
            val count=minOf(destination.size,bytes.size-position.toInt())
            bytes.copyInto(destination,0,position.toInt(),position.toInt()+count)
            count
        }
    }

    private fun header()=ZimHeader(6,1,2,1,80,96,112,128)

    private fun putEntry(offset:Int,mime:Int,path:String,title:String,cluster:Int=0,blob:Int=0,redirect:Int=0) {
        val b=ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN)
        b.putShort(offset,mime.toShort()); b.put(offset+2,0); b.put(offset+3,'A'.code.toByte()); b.putInt(offset+4,0)
        if(mime==0xffff) b.putInt(offset+8,redirect) else { b.putInt(offset+8,cluster); b.putInt(offset+12,blob) }
        val start=if(mime==0xffff) offset+12 else offset+16
        val pathBytes=path.toByteArray(); pathBytes.copyInto(bytes,start); bytes[start+pathBytes.size]=0
        val titleBytes=title.toByteArray(); titleBytes.copyInto(bytes,start+pathBytes.size+1); bytes[start+pathBytes.size+1+titleBytes.size]=0
    }

    @Test fun readsContentEntryFromPointerTable() {
        ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN).putLong(80,256)
        putEntry(256,0,"water","Water")
        val entry=ZimDirectory.readEntry(source(),header(),0)
        assertEquals(ZimEntryKind.CONTENT,entry.kind)
        assertEquals("water",entry.path)
        assertEquals(0L,entry.cluster)
    }

    @Test fun resolvesRedirectToContent() {
        val pointers=ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN)
        pointers.putLong(80,256); pointers.putLong(88,384)
        putEntry(256,0xffff,"old-water","Old water",redirect=1)
        putEntry(384,0,"water","Water",cluster=4,blob=2)
        val resolved=ZimDirectory.resolveRedirect(source(),header(),ZimDirectory.readEntry(source(),header(),0))
        assertEquals("water",resolved.path)
        assertEquals(4L,resolved.cluster)
    }


    @Test fun findsExactPathAndTitleDeterministically() {
        val b=ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN)
        b.putLong(80,256); b.putLong(88,384)
        b.putInt(96,0); b.putInt(100,1)
        putEntry(256,0,"alpha","Alpha")
        putEntry(384,0,"zeta","Zeta")
        assertEquals("zeta",ZimDirectory.findByPath(source(),header(),"zeta")?.path)
        assertEquals("Alpha",ZimDirectory.findByTitle(source(),header(),"Alpha")?.title)
        assertEquals(null,ZimDirectory.findExact(source(),header(),"missing"))
    }

    @Test(expected=IllegalArgumentException::class) fun rejectsEntryOutsideIndex() {
        ZimDirectory.readEntry(source(),header(),2)
    }
}
