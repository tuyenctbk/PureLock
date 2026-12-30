package com.example.service

import com.example.data.dao.UserSettingDao
import com.example.data.model.UserSettingEntity
import java.net.URLDecoder
import java.net.URLEncoder
import java.nio.charset.StandardCharsets

enum class PasswordChangeSource(val key: String) {
    MANUAL_EDIT("MANUAL_EDIT"),
    AUTOFILL_UPDATE("AUTOFILL_UPDATE"),
    ROLLBACK("ROLLBACK");

    companion object {
        fun fromKey(raw: String): PasswordChangeSource =
            entries.firstOrNull { it.key.equals(raw, ignoreCase = true) } ?: MANUAL_EDIT
    }
}

data class PasswordHistoryEntry(
    val previousSecret: String,
    val changedAtMs: Long,
    val source: PasswordChangeSource
)

/**
 * Pure-Kotlin, SQLCipher-backed per-entry password history store.
 * Persists history inside the existing encrypted `user_settings` table so zero Room
 * schema migration is needed while keeping every archived secret encrypted at rest.
 */
object VaultPasswordHistoryStore {

    const val SETTING_KEY = "vault_pw_history_v1"
    const val MAX_ENTRIES_PER_ITEM = 10

    private const val FIELD_SEP = '\t'
    private const val LINE_SEP = '\n'

    fun recordChange(
        currentMap: Map<Long, List<PasswordHistoryEntry>>,
        itemId: Long,
        oldSecret: String,
        newSecret: String,
        source: PasswordChangeSource,
        changedAtMs: Long = System.currentTimeMillis(),
        maxEntriesPerItem: Int = MAX_ENTRIES_PER_ITEM
    ): Map<Long, List<PasswordHistoryEntry>> {
        if (itemId <= 0L || oldSecret.isBlank() || oldSecret == newSecret) {
            return currentMap
        }
        val existing = currentMap[itemId].orEmpty()
        // Avoid duplicating an identical most-recent snapshot at the same source
        val head = existing.firstOrNull()
        if (head != null && head.previousSecret == oldSecret && head.source == source) {
            return currentMap
        }
        val entry = PasswordHistoryEntry(
            previousSecret = oldSecret,
            changedAtMs = changedAtMs,
            source = source
        )
        val updatedList = (listOf(entry) + existing).take(maxEntriesPerItem.coerceAtLeast(1))
        return currentMap.toMutableMap().apply { put(itemId, updatedList) }
    }

    fun removeItemHistory(
        currentMap: Map<Long, List<PasswordHistoryEntry>>,
        itemIds: Set<Long>
    ): Map<Long, List<PasswordHistoryEntry>> {
        if (itemIds.isEmpty() || currentMap.isEmpty()) return currentMap
        val mutable = currentMap.toMutableMap()
        var changed = false
        for (id in itemIds) {
            if (mutable.remove(id) != null) changed = true
        }
        return if (changed) mutable else currentMap
    }

    fun mergeMaps(
        base: Map<Long, List<PasswordHistoryEntry>>,
        incoming: Map<Long, List<PasswordHistoryEntry>>,
        maxEntriesPerItem: Int = MAX_ENTRIES_PER_ITEM
    ): Map<Long, List<PasswordHistoryEntry>> {
        if (incoming.isEmpty()) return base
        val merged = base.toMutableMap()
        for ((itemId, incomingList) in incoming) {
            if (itemId <= 0L || incomingList.isEmpty()) continue
            val combined = (merged[itemId].orEmpty() + incomingList)
                .distinctBy { "${it.changedAtMs}|${it.source.key}|${it.previousSecret}" }
                .sortedByDescending { it.changedAtMs }
                .take(maxEntriesPerItem.coerceAtLeast(1))
            merged[itemId] = combined
        }
        return merged
    }

    fun countTotalEntries(map: Map<Long, List<PasswordHistoryEntry>>): Int =
        map.values.sumOf { it.size }

    fun encode(map: Map<Long, List<PasswordHistoryEntry>>): String {
        if (map.isEmpty()) return ""
        val sb = StringBuilder()
        for ((itemId, entries) in map.toSortedMap()) {
            for (entry in entries) {
                if (sb.isNotEmpty()) sb.append(LINE_SEP)
                sb.append(itemId)
                    .append(FIELD_SEP)
                    .append(entry.changedAtMs)
                    .append(FIELD_SEP)
                    .append(entry.source.key)
                    .append(FIELD_SEP)
                    .append(encodeField(entry.previousSecret))
            }
        }
        return sb.toString()
    }

    fun decode(raw: String?): Map<Long, List<PasswordHistoryEntry>> {
        if (raw.isNullOrBlank()) return emptyMap()
        val result = mutableMapOf<Long, MutableList<PasswordHistoryEntry>>()
        for (line in raw.split(LINE_SEP)) {
            if (line.isBlank()) continue
            val parts = line.split(FIELD_SEP, limit = 4)
            if (parts.size != 4) continue
            val itemId = parts[0].toLongOrNull() ?: continue
            val changedAtMs = parts[1].toLongOrNull() ?: continue
            val source = PasswordChangeSource.fromKey(parts[2])
            val secret = decodeField(parts[3])
            if (itemId <= 0L || secret.isBlank()) continue
            result.getOrPut(itemId) { mutableListOf() }
                .add(PasswordHistoryEntry(secret, changedAtMs, source))
        }
        return result.mapValues { (_, list) ->
            list.sortedByDescending { it.changedAtMs }.take(MAX_ENTRIES_PER_ITEM)
        }
    }

    suspend fun loadMap(userSettingDao: UserSettingDao): Map<Long, List<PasswordHistoryEntry>> {
        val raw = userSettingDao.getSetting(SETTING_KEY)?.value
        return decode(raw)
    }

    suspend fun saveMap(
        userSettingDao: UserSettingDao,
        map: Map<Long, List<PasswordHistoryEntry>>
    ) {
        userSettingDao.upsertSetting(UserSettingEntity(key = SETTING_KEY, value = encode(map)))
    }

    suspend fun recordSecretTransition(
        userSettingDao: UserSettingDao,
        itemId: Long,
        oldSecret: String,
        newSecret: String,
        source: PasswordChangeSource,
        changedAtMs: Long = System.currentTimeMillis()
    ): Map<Long, List<PasswordHistoryEntry>> {
        val current = loadMap(userSettingDao)
        val updated = recordChange(current, itemId, oldSecret, newSecret, source, changedAtMs)
        if (updated !== current) {
            saveMap(userSettingDao, updated)
        }
        return updated
    }

    suspend fun clearForItems(
        userSettingDao: UserSettingDao,
        itemIds: Set<Long>
    ): Map<Long, List<PasswordHistoryEntry>> {
        val current = loadMap(userSettingDao)
        val updated = removeItemHistory(current, itemIds)
        if (updated !== current) {
            saveMap(userSettingDao, updated)
        }
        return updated
    }

    private fun encodeField(value: String): String =
        URLEncoder.encode(value, StandardCharsets.UTF_8.name())

    private fun decodeField(encoded: String): String = try {
        URLDecoder.decode(encoded, StandardCharsets.UTF_8.name())
    } catch (_: Exception) {
        ""
    }
}
