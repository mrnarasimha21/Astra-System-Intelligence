package com.astra.local.a12

import android.content.Context
import android.util.AtomicFile
import org.json.JSONObject
import java.io.File

interface Ledger {
    fun entries(): Map<String,String?>
    fun remember(data: Map<String,String?>)
    fun remove(key: String)
}
class BackupManager(context: Context): Ledger {
    private val file = AtomicFile(File(context.filesDir,"backup_snapshot.json"))
    private fun read(): Map<String,String?> {
        val base = file.baseFile
        if (!base.exists() && !File(base.path + ".bak").exists()) return emptyMap()
        val j = JSONObject(file.openRead().bufferedReader().use { it.readText() })
        return j.keys().asSequence().associateWith { k ->
            if (j.isNull(k)) null else (j.get(k) as String)
        }
    }
    private fun write(data: Map<String,String?>) {
        val j = JSONObject()
        data.forEach { (k,v) -> j.put(k, v ?: JSONObject.NULL) }
        val stream = file.startWrite()
        try {
            stream.write(j.toString(2).toByteArray(Charsets.UTF_8))
            file.finishWrite(stream)
        } catch(e: Exception) {
            file.failWrite(stream)
            throw e
        }
        check(read() == data) { "The original values could not be saved" }
    }
    @Synchronized override fun entries() = read()
    @Synchronized override fun remember(data: Map<String,String?>) {
        val existing = read()
        val merged = data + existing
        if (merged != existing) write(merged)
    }
    @Synchronized override fun remove(key: String) {
        val original = read()
        if (key in original) write(original - key)
    }
}
