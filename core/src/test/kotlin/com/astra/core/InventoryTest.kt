package com.astra.core

import org.junit.Assert.*
import org.junit.Test
import java.util.concurrent.CancellationException

class InventoryTest {
    private fun file(name:String,dir:String="Download/")=ReviewFile(name,name,4,8,true,dir)

    @Test fun separateTypesAndLimit() {
        val large=file("archive.ZIP").copy(size=100L*1024*1024)
        assertTrue(Bucket.LARGE.shows(large,emptyMap(),100))
        assertFalse(Bucket.LARGE.shows(large,emptyMap(),500))
        assertTrue(Bucket.ARCHIVES.shows(large,emptyMap()))
        assertTrue(Bucket.PDF.shows(file("study.PdF"),emptyMap()))
        assertTrue(Bucket.DOCS.shows(file("sheet.xlsx"),emptyMap()))
        assertFalse(Bucket.DOCS.shows(file("sheet.xlsx.apk"),emptyMap()))
        assertTrue(Bucket.PACKAGES.shows(file("sheet.xlsx.apk"),emptyMap()))
    }
    @Test fun sharedMediaOnly() {
        fun blocked(path:String)=excluded("external_primary",path,"a.jpg",50)
        assertNull(blocked("Android/media/com.whatsapp/Media/"))
        assertTrue(Bucket.CHATS.shows(file("a.jpg","Android/media/org.telegram.messenger/"),emptyMap()))
        assertEquals(Skip.PRIVATE,blocked("Android/data/a/"))
        assertEquals(Skip.PRIVATE,blocked("android/OBB/"))
        assertEquals(Skip.PRIVATE,blocked("Android/mediaFake/"))
        assertEquals(Skip.INVALID,blocked("Android/media/../data/"))
        assertEquals(Skip.INVALID,blocked("Pictures/../"))
        assertEquals(Skip.INVALID,blocked("Movies"))
        assertEquals(Skip.SIZE,excluded("external_primary","","image.jpg",0))
        assertEquals(Skip.METADATA,excluded(null,"Pictures/","img",3))
        assertEquals(Skip.INVALID,excluded("a","Pictures/","b\u202e.pdf",3))
    }
    @Test fun noDoubleCounting() {
        val dirs=folderSizes(listOf(file("a"),file("b"),file("c","Download/next/")))
        assertEquals(listOf(SpaceGroup("Download",8,2),SpaceGroup("Download/next",4,1)),dirs)
    }
    @Test fun incrementalDigest() {
        val batch=DigestProgress()
        val opened=mutableListOf<String>()
        val files=listOf(file("a"),file("b"),file("c").copy(size=9),file("d").copy(size=9))
        fun pass()=duplicates(files,4,{},batch) { opened.add(it); "data".byteInputStream() }
        val one=pass()
        assertEquals(1,one.deferred)
        assertEquals(2,one.oversized)
        assertTrue(one.groups.isEmpty())
        val two=pass()
        assertEquals(0,two.deferred)
        assertEquals(listOf("a","b"),opened)
        assertEquals(setOf("a","b"),two.groups.keys)
        assertFalse(safeSelection(files,setOf("a","b"),two.groups))
    }
    @Test fun cancelDuringHash() {
        val cache=DigestProgress()
        val files=listOf(file("a"),file("b"))
        var checks=0
        assertThrows(CancellationException::class.java) {
            duplicates(files,12,{ if(++checks==4) throw CancellationException() },cache) { "data".byteInputStream() }
        }
        val result=duplicates(files,12,{},cache) {
            assertEquals("b",it)
            "data".byteInputStream()
        }
        assertEquals(2,result.groups.size)
    }
    @Test fun frequencyBounds() {
        assertEquals(2304,clockMHz("2304000\n"))
        listOf(null,"-1234","0","permission denied","800","1200000000").forEach { assertNull(clockMHz(it)) }
    }
}
