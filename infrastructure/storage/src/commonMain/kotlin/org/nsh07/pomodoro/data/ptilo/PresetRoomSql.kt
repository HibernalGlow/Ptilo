package org.nsh07.pomodoro.data.ptilo

import androidx.room3.PooledConnection
import androidx.sqlite.SQLiteStatement
import kotlinx.serialization.json.Json
import org.ptilo.core.domain.*

internal val presetJson = Json { ignoreUnknownKeys = true }
internal fun SQLiteStatement.nullLong(index: Int) = if (isNull(index)) null else getLong(index)
internal fun SQLiteStatement.nullText(index: Int) = if (isNull(index)) null else getText(index)
internal fun SQLiteStatement.nullDouble(index: Int) = if (isNull(index)) null else getDouble(index)

private fun SQLiteStatement.bindValues(args: Array<out Any?>) {
    args.forEachIndexed { index, value ->
        when (value) {
            null -> bindNull(index + 1)
            is Long -> bindLong(index + 1, value)
            is Int -> bindLong(index + 1, value.toLong())
            is Double -> bindDouble(index + 1, value)
            is String -> bindText(index + 1, value)
            else -> error("Unsupported SQL argument")
        }
    }
}

internal suspend fun PooledConnection.exec(sql: String, vararg args: Any?) = usePrepared(sql) {
    it.bindValues(args)
    it.step()
    Unit
}

internal suspend fun <T> PooledConnection.rows(sql: String, vararg args: Any?, read: (SQLiteStatement) -> T): List<T> = usePrepared(sql) {
    it.bindValues(args)
    buildList { while (it.step()) add(read(it)) }
}

internal suspend fun PooledConnection.exists(sql: String, vararg args: Any?) = rows(sql, *args) { true }.firstOrNull() == true

internal fun SQLiteStatement.revision() = PresetCollectionRevision(getText(0), getLong(1), getText(2), getText(3),
    getLong(4), nullLong(5), getLong(6), nullLong(7)?.let { PresetWatermark(it, getLong(8)) })

internal fun SQLiteStatement.runPayload(index: Int = 0) = presetJson.decodeFromString<PresetCollectionRun>(getText(index))

internal fun SQLiteStatement.workPayload(index: Int = 0) = presetJson.decodeFromString<CollectedPresetWork>(getText(index))
