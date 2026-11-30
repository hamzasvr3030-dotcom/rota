package com.rota.app

import android.content.Context
import android.net.Uri
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import org.json.JSONArray

// ============================ Puan ve seviye ============================
/** Yapılan her şey puan kazandırır; puan kayıttan hesaplanır, ayrıca saklanmaz. */
object Xp {
    data class Info(val total: Int, val level: Int, val inLevel: Int, val need: Int, val today: Int, val title: String)

    private fun taskXp(t: Task) = when (t.priority) { Priority.HIGH -> 20; Priority.MID -> 12; Priority.LOW -> 8 } + (t.estMin / 15).coerceAtMost(8)

    fun of(d: RotaData = Store.data, day: Long? = null): Int {
        fun on(ms: Long?) = day == null || (ms != null && Fmt.dayOf(ms) == day)
        val tasks = d.tasks.filter { it.status != TaskStatus.OPEN && it.doneAt != null && on(it.doneAt) }.sumOf { taskXp(it) }
        val habits = d.habitLogs.filter { day == null || it.day == day }.sumOf { when (it.mark) { HabitMark.DONE -> 6; HabitMark.PARTIAL -> 3; HabitMark.SKIPPED -> 0 }.toInt() }
        val focus = d.focus.filter { it.kind == "focus" && on(it.start) }.sumOf { it.minutes } / 5
        val pages = d.sessions.filter { on(it.start) }.sumOf { it.pages } / 5
        val reviews = d.reviews.count { day == null || it.day == day } * 10
        return tasks + habits + focus + pages + reviews
    }

    /** Seviye n'e ulaşmak için gereken toplam puan: 50·n·(n-1). */
    private fun base(n: Int) = 50 * n * (n - 1)

    fun info(d: RotaData = Store.data): Info {
        val total = of(d)
        var lv = 1
        while (base(lv + 1) <= total) lv++
        val titles = listOf("Yolcu", "Kâşif", "Gezgin", "Rehber", "Kaptan", "Usta", "Bilge", "Efsane")
        return Info(total, lv, total - base(lv), base(lv + 1) - base(lv), of(d, today()), titles[((lv - 1) / 5).coerceAtMost(titles.size - 1)])
    }
}

@Composable
fun XpCard() {
    val x = Xp.info()
    RCard(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 6.dp), accent = RC.Yellow) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(46.dp).clip(RoundedCornerShape(14.dp)).background(RC.Yellow.copy(alpha = 0.18f)), contentAlignment = Alignment.Center) {
                Text("${x.level}", color = RC.Yellow, fontWeight = FontWeight.Black, fontSize = 20.sp)
            }
            Column(Modifier.weight(1f).padding(start = 12.dp)) {
                Text("Seviye ${x.level} · ${x.title}", fontWeight = FontWeight.Bold)
                Text("%,d puan".format(TR, x.total) + if (x.today > 0) "  ·  bugün +${x.today}" else "", color = Muted, fontSize = 12.sp)
            }
            Text("${x.inLevel}/${x.need}", color = Muted, fontSize = 12.sp)
        }
        Spacer(Modifier.height(10.dp))
        Bar((x.inLevel.toFloat() / x.need).coerceIn(0f, 1f), RC.Yellow, Modifier.fillMaxWidth(), 6.dp)
        Text("Görev 8–28 · alışkanlık 6 · 5 dk odak 1 · 5 sayfa 1 · gün sonu değerlendirmesi 10 puan", color = Muted, fontSize = 11.sp, modifier = Modifier.padding(top = 6.dp))
    }
}

// ============================ Seyir adımları → alışkanlık ============================
object StepSync {
    const val AUTO = "Seyir adımları"

    fun ready(ctx: Context) = Pk.provider(ctx, "${Pk.SEYIR}.eco")

    /** "Seyir adımları"na bağlı alışkanlıkları son 14 güne göre işaretler. Elle işaretlenenlere dokunmaz. */
    fun run(ctx: Context): Int {
        val hs = Store.data.habits.filter { it.auto == "steps" && !it.archived }
        if (hs.isEmpty() || !ready(ctx)) return 0
        val b = runCatching { ctx.contentResolver.call(Uri.parse("content://${Pk.SEYIR}.eco"), "steps", (today() - 14).toString(), null) }.getOrNull() ?: return 0
        val arr = JSONArray(b.getString("json") ?: "[]")
        var n = 0
        for (i in 0 until arr.length()) {
            val o = arr.getJSONObject(i); val day = o.getLong("day"); val steps = o.getInt("steps")
            if (steps <= 0) continue
            hs.forEach { h ->
                val goal = if (h.target >= 100) h.target else 8000.0
                val log = Store.data.habitLogs.firstOrNull { it.habitId == h.id && it.day == day }
                if (log != null && log.note != AUTO) return@forEach
                val mark = if (steps >= goal) HabitMark.DONE else if (day == today()) HabitMark.PARTIAL else null
                if (mark == null) { if (log != null) Store.markHabit(h.id, day, null); return@forEach }
                if (log?.mark == mark && log.amount == steps.toDouble()) return@forEach
                Store.update { d -> d.copy(habitLogs = d.habitLogs.filterNot { it.habitId == h.id && it.day == day } +
                    HabitLog(habitId = h.id, day = day, mark = mark, amount = steps.toDouble(), note = AUTO)) }
                n++
            }
        }
        return n
    }
}
