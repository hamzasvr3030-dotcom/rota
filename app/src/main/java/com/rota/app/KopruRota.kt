package com.rota.app

import kopru.sync.Kopru
import kopru.sync.Kopru.isDeleted
import kopru.sync.Kopru.str
import kopru.sync.Kopru.upd
import kopru.sync.Table
import org.json.JSONObject

/**
 * Rota ↔ Köprü: görevler (başlık, not, tarih, saat, öncelik, kategori, tamamlandı).
 * Arşivlenen görevler gönderilmez (Claude'dan kalkar); alt görevler, tekrar, süreler yereldedir ve korunur.
 */
object KopruRota : Table {
    override val path = "rota/tasks"

    private fun syncable(t: Task) = t.status != TaskStatus.ARCHIVED
    private fun prio(p: Priority) = when (p) { Priority.LOW -> 1; Priority.MID -> 2; Priority.HIGH -> 3 }
    private fun prio(n: Int) = when (n) { 1 -> Priority.LOW; 3 -> Priority.HIGH; else -> Priority.MID }
    private fun hm(m: Int) = "%02d:%02d".format(m / 60, m % 60)
    private fun min(s: String?) = s?.split(':')?.takeIf { it.size == 2 }?.let { (h, m) -> (h.toIntOrNull() ?: return null) * 60 + (m.toIntOrNull() ?: return null) }

    override suspend fun local(): List<JSONObject> = Store.data.tasks.filter(::syncable).map { t ->
        JSONObject().put("id", t.id).put("created", t.created).put("updated", t.updated)
            .put("title", t.title).put("notes", t.desc)
            .put("day", t.date?.let(Kopru::dayStr) ?: JSONObject.NULL).put("time", t.time?.let(::hm) ?: JSONObject.NULL)
            .put("done", if (t.status == TaskStatus.DONE) 1 else 0).put("priority", prio(t.priority)).put("category", t.category).put("source", "rota")
    }

    override suspend fun apply(rows: List<JSONObject>) {
        var timed = false
        Store.update { d0 ->
            var d = d0
            for (r in rows) {
                val id = r.getString("id")
                val cur = d.tasks.firstOrNull { it.id == id }
                if (r.isDeleted()) {
                    if (cur != null && syncable(cur) && cur.updated <= r.upd()) d = d.copy(tasks = d.tasks.filter { it.id != id })
                    continue
                }
                if (cur != null && (!syncable(cur) || cur.updated >= r.upd())) continue
                val day = Kopru.dayOf(r.str("day")); val time = min(r.str("time"))
                val done = r.optInt("done") == 1
                val base = cur ?: Task(id = id, title = r.str("title").orEmpty(), created = r.optLong("created").takeIf { it > 0 } ?: r.upd(),
                    remindBefore = if (time != null) 10 else null)
                val nt = base.copy(
                    title = r.str("title").orEmpty().ifBlank { base.title }, desc = r.str("notes").orEmpty(), date = day, time = time,
                    priority = prio(r.optInt("priority")), category = r.str("category").orEmpty(),
                    status = if (done) TaskStatus.DONE else TaskStatus.OPEN, doneAt = if (done) base.doneAt ?: r.upd() else null,
                    updated = r.upd(),
                )
                if (time != null) timed = true
                d = d.copy(tasks = if (cur != null) d.tasks.map { if (it.id == id) nt else it } else d.tasks + nt)
            }
            d
        }
        if (timed) runCatching { Reminders.rescheduleAll(appCtx) }
    }
}
