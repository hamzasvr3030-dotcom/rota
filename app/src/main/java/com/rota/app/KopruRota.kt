package com.rota.app

import kopru.sync.Kopru
import kopru.sync.Kopru.isDeleted
import kopru.sync.Kopru.str
import kopru.sync.Kopru.upd
import kopru.sync.Table
import org.json.JSONArray
import org.json.JSONObject

/**
 * Rota ↔ Köprü: görevler (başlık, not, tarih, saat, öncelik, kategori, tamamlandı, alt görevler, tekrar)
 * ve kategori listesi (yalnızca gönderilir). Arşivlenen görevler gönderilmez (Claude'dan kalkar);
 * süreler, proje, bağımlılık yereldedir ve korunur. Açık Defter'den gelen görevin kaynağı (origin = defter:<id>)
 * gider; sunucu aynı görevi iki kez göstermez.
 */
object KopruRota : Table {
    override val path = "rota/tasks"

    private fun syncable(t: Task) = t.status != TaskStatus.ARCHIVED && !t.source.startsWith("teslim:")
    private fun prio(p: Priority) = when (p) { Priority.LOW -> 1; Priority.MID -> 2; Priority.HIGH -> 3 }
    private fun prio(n: Int) = when (n) { 1 -> Priority.LOW; 3 -> Priority.HIGH; else -> Priority.MID }
    private fun hm(m: Int) = "%02d:%02d".format(m / 60, m % 60)
    private fun min(s: String?) = s?.split(':')?.takeIf { it.size == 2 }?.let { (h, m) -> (h.toIntOrNull() ?: return null) * 60 + (m.toIntOrNull() ?: return null) }

    private val REP = mapOf(Repeat.NONE to "", Repeat.DAILY to "gunluk", Repeat.WEEKDAYS to "hafta_ici", Repeat.WEEKLY to "haftalik", Repeat.MONTHLY to "aylik", Repeat.CUSTOM to "ozel")
    private fun rep(s: String?) = REP.entries.firstOrNull { it.value == s.orEmpty() }?.key ?: Repeat.NONE

    private fun subsJson(l: List<Subtask>) = JSONArray().apply { l.forEach { put(JSONObject().put("title", it.title).put("done", it.done)) } }

    /** Gelen alt görevleri yerel kimlikleri koruyarak eşler (aynı başlık → aynı kimlik). */
    private fun subsFrom(json: String?, old: List<Subtask>): List<Subtask> = runCatching {
        val a = JSONArray(json ?: "[]")
        val pool = old.toMutableList()
        (0 until a.length()).map { i ->
            val o = a.getJSONObject(i); val title = o.optString("title").take(300)
            val prev = pool.firstOrNull { it.title == title }?.also { pool.remove(it) }
            (prev ?: Subtask(title = title)).copy(title = title, done = o.optBoolean("done"))
        }.filter { it.title.isNotBlank() }
    }.getOrDefault(old)

    override suspend fun local(): List<JSONObject> = Store.data.tasks.filter(::syncable).map { t ->
        JSONObject().put("id", t.id).put("created", t.created).put("updated", t.updated)
            .put("title", t.title).put("notes", t.desc)
            .put("day", t.date?.let(Kopru::dayStr) ?: JSONObject.NULL).put("time", t.time?.let(::hm) ?: JSONObject.NULL)
            .put("done", if (t.status == TaskStatus.DONE) 1 else 0).put("priority", prio(t.priority)).put("category", t.category)
            .put("subtasks", subsJson(t.subtasks)).put("repeat", REP[t.repeat] ?: "").put("repeat_every", t.repeatEvery)
            .put("origin", t.source.take(120)).put("source", "rota")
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
                val cat = r.str("category").orEmpty().trim()
                val nt = base.copy(
                    title = r.str("title").orEmpty().ifBlank { base.title }, desc = r.str("notes").orEmpty(), date = day, time = time,
                    priority = prio(r.optInt("priority")), category = cat,
                    status = if (done) TaskStatus.DONE else TaskStatus.OPEN, doneAt = if (done) base.doneAt ?: r.upd() else null,
                    subtasks = if (r.has("subtasks")) subsFrom(r.str("subtasks"), base.subtasks) else base.subtasks,
                    repeat = if (r.has("repeat")) rep(r.str("repeat")) else base.repeat,
                    repeatEvery = r.optInt("repeat_every", base.repeatEvery).coerceAtLeast(1),
                    updated = r.upd(),
                )
                if (time != null) timed = true
                // Claude yeni bir kategori yazdıysa listeye de eklenir
                if (cat.isNotEmpty() && d.settings.categories.none { it.equals(cat, ignoreCase = true) })
                    d = d.copy(settings = d.settings.copy(categories = d.settings.categories + cat))
                // tekrar eden görev Claude'dan tamamlandıysa sonraki tekrar burada oluşur
                var tasks = if (cur != null) d.tasks.map { if (it.id == id) nt else it } else d.tasks + nt
                if (done && cur != null && cur.status != TaskStatus.DONE) Store.nextOccurrence(cur)?.let { n ->
                    if (tasks.none { it.title == n.title && it.date == n.date && it.status == TaskStatus.OPEN }) tasks = tasks + n
                }
                d = d.copy(tasks = tasks)
            }
            d
        }
        if (timed) runCatching { Reminders.rescheduleAll(appCtx) }
    }
}

/** Rota kategori listesi → Köprü (yalnızca gönderilir; Claude doğru kategoriye ekleyebilsin). */
object KopruRotaCats : Table {
    override val path = "rota/categories"
    override val pushOnly = true

    override suspend fun local(): List<JSONObject> {
        val sp = appCtx.getSharedPreferences("kopru_rota", android.content.Context.MODE_PRIVATE)
        return Store.s.categories.distinct().map { c ->
            val id = "c-" + Integer.toHexString(c.trim().lowercase().hashCode())   // kimlik ASCII olmalı (sunucu kuralı)
            // ad değişmedikçe updated sabit kalsın (her eşitlemede yeniden gitmesin)
            val t = sp.getLong(id, 0L).takeIf { it > 0 } ?: System.currentTimeMillis().also { sp.edit().putLong(id, it).apply() }
            JSONObject().put("id", id).put("created", t).put("updated", t).put("name", c).put("source", "rota")
        }
    }

    override suspend fun apply(rows: List<JSONObject>) {}
}
