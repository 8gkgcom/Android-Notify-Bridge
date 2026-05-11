package com.example.android_to_ios

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import java.util.UUID
import kotlinx.coroutines.flow.MutableSharedFlow

enum class ForwardRecordStatus {
    FORWARDED,
    SKIPPED,
    FAILED
}

data class NotificationForwardRecord(
    val id: String = UUID.randomUUID().toString(),
    val timeMillis: Long,
    val deviceName: String,
    val appName: String,
    val packageName: String,
    val title: String,
    val contentPreview: String,
    val status: ForwardRecordStatus,
    val detail: String
)

object NotificationRecordEvents {
    val updates = MutableSharedFlow<Unit>(extraBufferCapacity = 8)
}

object NotificationForwardRecordStore {
    private const val PREFS = "forward_records"
    private const val KEY_RECORDS = "records_json"
    private const val MAX_RECORDS = 200

    fun load(context: Context, retentionDays: Int): List<NotificationForwardRecord> {
        synchronized(this) {
            val records = readAll(context)
            val filtered = pruneByRetention(records, retentionDays)
            if (filtered.size != records.size) {
                writeAll(context, filtered)
            }
            return filtered.sortedByDescending { it.timeMillis }
        }
    }

    fun append(
        context: Context,
        record: NotificationForwardRecord,
        retentionDays: Int
    ) {
        synchronized(this) {
            val existing = readAll(context).toMutableList()
            existing.add(record)
            val pruned = pruneByRetention(existing, retentionDays)
                .sortedByDescending { it.timeMillis }
                .take(MAX_RECORDS)
            writeAll(context, pruned)
        }
        NotificationRecordEvents.updates.tryEmit(Unit)
    }

    fun clear(context: Context) {
        synchronized(this) {
            writeAll(context, emptyList())
        }
        NotificationRecordEvents.updates.tryEmit(Unit)
    }

    private fun readAll(context: Context): List<NotificationForwardRecord> {
        val raw = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .getString(KEY_RECORDS, "[]")
            .orEmpty()
        return runCatching {
            val array = JSONArray(raw)
            buildList {
                for (i in 0 until array.length()) {
                    val obj = array.optJSONObject(i) ?: continue
                    add(
                        NotificationForwardRecord(
                            id = obj.optString("id"),
                            timeMillis = obj.optLong("timeMillis"),
                            deviceName = obj.optString("deviceName"),
                            appName = obj.optString("appName"),
                            packageName = obj.optString("packageName"),
                            title = obj.optString("title"),
                            contentPreview = obj.optString("contentPreview"),
                            status = runCatching {
                                ForwardRecordStatus.valueOf(obj.optString("status"))
                            }.getOrDefault(ForwardRecordStatus.SKIPPED),
                            detail = obj.optString("detail")
                        )
                    )
                }
            }
        }.getOrDefault(emptyList())
    }

    private fun writeAll(context: Context, records: List<NotificationForwardRecord>) {
        val array = JSONArray()
        records.forEach { record ->
            array.put(
                JSONObject()
                    .put("id", record.id)
                    .put("timeMillis", record.timeMillis)
                    .put("deviceName", record.deviceName)
                    .put("appName", record.appName)
                    .put("packageName", record.packageName)
                    .put("title", record.title)
                    .put("contentPreview", record.contentPreview)
                    .put("status", record.status.name)
                    .put("detail", record.detail)
            )
        }
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY_RECORDS, array.toString())
            .apply()
    }

    private fun pruneByRetention(
        records: List<NotificationForwardRecord>,
        retentionDays: Int
    ): List<NotificationForwardRecord> {
        val now = System.currentTimeMillis()
        val retained = if (retentionDays <= 0) {
            records
        } else {
            val cutoff = now - retentionDays * 24L * 60L * 60L * 1000L
            records.filter { it.timeMillis >= cutoff }
        }
        return retained.takeLast(MAX_RECORDS)
    }
}
