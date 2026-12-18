package com.astra.core

import java.time.Instant
import java.time.ZoneOffset
import org.junit.Assert.*
import org.junit.Test

class ReviewTest {
    private val now=Instant.parse("2026-12-18T12:40:00Z").toEpochMilli()
    private fun parse(rows:String)=SensorHistory.parse("Current AppOps Service state:\n"+rows.trimIndent(),"CAMERA",now,ZoneOffset.UTC)
    private fun file(id:String)=ReviewFile(id,id,4,9,true)
    @Test fun cameraRecordDiffersFromRejection() {
        val rows=parse("""
          Uid u0a87:
            Package com.example.one:
              CAMERA (allow):
                Access: [top-s] 2026-12-18 10:20:03.000 (-2h)
                Reject: [bg-s] 2026-12-18 10:22:00.000
        """)
        assertEquals(2,rows.events.size)
        assertTrue(rows.events.first().blocked)
        assertEquals("com.example.one",rows.events.last().pkg)
        assertEquals(Instant.parse("2026-12-18T10:20:03Z").toEpochMilli(),rows.events.last().at)
    }
    @Test fun summaryAndDiscreteMinuteOverlap() {
        val rows=parse("""
          Uid 1001:
            Package com.example.one:
              CAMERA (allow):
                Access: [pers-s] 2026-12-18 11:12:05.216 (-56m11s718ms)
          Discrete accesses:
            Uid: 1001
              Package: com.example.one
                CAMERA
                  Attribution: null
                    Access [pers-s] at 2026-12-18 11:12:00.000
                    Access [pers-s] at 2026-12-18 11:11:00.000
        """)
        assertEquals(2,rows.events.size)
        assertFalse(rows.events.first().rounded)
        assertTrue(rows.events.last().rounded)
    }
    @Test fun excludeWrongUserWrongOpAndOldData() {
        assertTrue(parse("""
          Uid u10a15:
            Package other.profile:
              CAMERA (allow):
                Access: [fg-s] 2026-12-18 10:20:03.000
          Uid u0a15:
            Package owner.profile:
              RECORD_AUDIO (allow):
                Access: [fg-s] 2026-12-18 10:20:03.000
              CAMERA (allow):
                Access: [fg-s] 2026-12-16 10:20:03.000
                Access: [fg-s] 2026-12-19 10:20:03.000
        """).events.isEmpty())
    }
    @Test fun incompleteAndPolicyOnlyAreNotProofOfUse() {
        val r=parse("Uid u0a5:\nPackage app.example:\nCAMERA: mode=foreground\n[output truncated]")
        assertTrue(r.partial)
        assertTrue(r.events.isEmpty())
        assertTrue(SensorHistory.parse("Permission Denial","RECORD_AUDIO",now).partial)
    }
    @Test fun micDiscreteTimestamp() {
        val s="Current AppOps Service state:\nDiscrete accesses:\nUid: 10105\nPackage: x.y\nRECORD_AUDIO\nAccess [top-s] at 2026-12-18 11:10:00.000"
        assertEquals("RECORD_AUDIO",SensorHistory.parse(s,"RECORD_AUDIO",now,ZoneOffset.UTC).events.single().op)
    }
    @Test fun scopeIsLocalAndCanonical() {
        assertTrue(LocalPath.child("primary:Pictures","primary:Pictures/shot.png"))
        assertFalse(LocalPath.child("primary:Pictures","primary:PicturesFake/shot.png"))
        assertFalse(LocalPath.child("primary:Pictures","primary:Pictures/a/b.png"))
        listOf("primary:","primary:Android/data","primary:Android/obb/hi","primary:t/../bad","primary:x//bad","root").forEach {
            assertFalse(LocalPath.allowed(it))
        }
    }
    @Test fun deleteChecksAllMetadata() {
        val f=file("app.apk")
        assertTrue(f.unchanged(f))
        assertFalse(f.unchanged(f.copy(modified=8)))
        assertFalse(f.unchanged(f.copy(label="other.apk")))
        assertFalse(f.unchanged(f.copy(size=0)))
        assertFalse(f.unchanged(null))
        assertFalse(f.copy(modified=0).canDelete)
        assertFalse(f.copy(writable=false).canDelete)
        assertEquals("Installers",f.category)
        assertEquals("Leftovers",file("test.TMP").category)
    }
    @Test fun fullContentComparisonOnly() {
        val values=mapOf("a" to "abcd","b" to "abcd","c" to "abce","d" to "abc","e" to "abcde")
        val result=duplicates(values.keys.map(::file)+file("missing"),40,{}) { values[it]?.byteInputStream() }
        assertEquals(setOf("a","b"),result.groups.keys)
        assertEquals(3,result.skipped)
    }
    @Test fun guardLastCopyAndSelectionLimits() {
        val files=listOf(file("a"),file("b"),file("c"))
        val groups=mapOf("a" to 1,"c" to 1)
        assertTrue(safeSelection(files,setOf("c"),groups))
        assertFalse(safeSelection(files,setOf("a","c"),groups))
        assertFalse(safeSelection(files,setOf("x"),groups))
        assertFalse(safeSelection(files,emptySet(),groups))
        val many=(0..50).map { file(it.toString()) }
        assertFalse(safeSelection(many,many.map { it.id }.toSet(),emptyMap()))
    }
    @Test fun budgetAndAliases() {
        val f=file("a")
        val result=duplicates(listOf(f,f,file("b")),4,{}) { "abcd".byteInputStream() }
        assertEquals(1,result.skipped)
        assertTrue(result.groups.isEmpty())
    }
    @Test fun conflictingGrantsAndFallbacks() {
        assertNull(grantStatus(true,false))
        assertNull(grantStatus(null,null))
        assertEquals(true,grantStatus(true,null))
        assertEquals(false,grantStatus(null,false))
    }
    @Test fun vulkan() {
        assertEquals("1.1.128",versionString((1 shl 22) or (1 shl 12) or 128))
        assertNull(versionString(0))
    }
}
