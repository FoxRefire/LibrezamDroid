package dev.librezam.core

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import java.io.File
import java.time.Instant

class LibrezamStore(private val file: File) {
    private val lock = Any()
    private val _data = MutableStateFlow(read())
    val data: StateFlow<LibrezamData> = _data.asStateFlow()

    fun update(block: (LibrezamData) -> LibrezamData): LibrezamData = synchronized(lock) {
        val next = block(_data.value)
        persist(next)
        _data.value = next
        next
    }

    fun importBackup(text: String): LibrezamData = synchronized(lock) {
        val next = _data.value.overlay(parseBackup(text))
        persist(next)
        _data.value = next
        next
    }

    private fun read(): LibrezamData {
        if (!file.exists()) return LibrezamData()
        return try {
            val text = file.readText()
            if (text.isBlank()) return LibrezamData()
            LibrezamData().overlay(Json.parseToJsonElement(text).jsonObject)
        } catch (_: Exception) {
            LibrezamData()
        }
    }

    private fun persist(data: LibrezamData) {
        file.parentFile?.mkdirs()
        val temporary = File(file.parentFile, "${file.name}.tmp")
        temporary.writeText(data.exportJson(Instant.now().toString()))
        if (!temporary.renameTo(file)) {
            file.writeText(temporary.readText())
            temporary.delete()
        }
    }
}
