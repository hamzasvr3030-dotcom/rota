package com.rota.app

import android.app.AlarmManager
import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.BroadcastReceiver
import android.content.ComponentName
import android.content.ContentProvider
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.database.Cursor
import android.graphics.Bitmap
import android.graphics.Canvas as ACanvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import android.net.Uri
import android.os.Bundle
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import android.widget.RemoteViews
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.content.FileProvider
import androidx.work.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.security.KeyStore
import java.time.LocalDate
import java.util.concurrent.TimeUnit
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec
import kotlin.math.PI
import kotlin.math.sin
import kotlin.random.Random

/** Ekosistem paketleri. */
object Pk {
    const val SEYIR = "com.seyir.ekran"; const val KADRAJ = "com.perde.oynatici"; const val IZ = "com.iz.gunluk"; const val NUSHA = "com.nusha.okuyucu"; const val DEFTER = "com.acikdefter.app"
    const val FOCUS_START = "com.rota.action.FOCUS_START"; const val FOCUS_END = "com.rota.action.FOCUS_END"
    const val IZ_DRAFT = "com.iz.action.DRAFT"
    fun installed(ctx: Context, p: String) = runCatching { ctx.packageManager.getPackageInfo(p, 0); true }.getOrDefault(false)
    fun provider(ctx: Context, auth: String) = ctx.packageManager.resolveContentProvider(auth, 0) != null
}

// ============================ Gizli değerler (Android Keystore) ============================
object Secret {
    private const val ALIAS = "rota_secret"
    private fun key(): SecretKey {
        val ks = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        (ks.getKey(ALIAS, null) as? SecretKey)?.let { return it }
        return KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore").apply {
            init(KeyGenParameterSpec.Builder(ALIAS, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT).setBlockModes(KeyProperties.BLOCK_MODE_GCM).setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE).build())
        }.generateKey()
    }
    private fun p() = appCtx.getSharedPreferences("secret", Context.MODE_PRIVATE)
    fun put(name: String, v: String?) {
        if (v.isNullOrBlank()) { p().edit().remove(name).apply(); return }
        val c = Cipher.getInstance("AES/GCM/NoPadding"); c.init(Cipher.ENCRYPT_MODE, key())
        p().edit().putString(name, Base64.encodeToString(c.iv + c.doFinal(v.toByteArray()), Base64.NO_WRAP)).apply()
    }
    fun get(name: String): String? = runCatching {
        val b = Base64.decode(p().getString(name, null) ?: return null, 0)
        val c = Cipher.getInstance("AES/GCM/NoPadding"); c.init(Cipher.DECRYPT_MODE, key(), GCMParameterSpec(128, b, 0, 12))
        String(c.doFinal(b, 12, b.size - 12))
    }.getOrNull()
}

private fun http(url: String, method: String = "GET", body: String? = null, headers: Map<String, String> = emptyMap()): Pair<Int, String> {
    val c = URL(url).openConnection() as HttpURLConnection
    c.requestMethod = if (method == "PATCH") "POST" else method
    if (method == "PATCH") c.setRequestProperty("X-HTTP-Method-Override", "PATCH")
    c.connectTimeout = 15000; c.readTimeout = 25000
    headers.forEach { (k, v) -> c.setRequestProperty(k, v) }
    if (body != null) { c.doOutput = true; c.setRequestProperty("Content-Type", "application/json"); c.outputStream.use { it.write(body.toByteArray()) } }
    val code = c.responseCode
    val txt = (if (code < 400) c.inputStream else c.errorStream)?.bufferedReader()?.readText() ?: ""
    c.disconnect(); return code to txt
}

/** HttpURLConnection PATCH desteklemez; Notion için gerçek PATCH'i yansıma ile ayarla. */
private fun patch(url: String, body: String, headers: Map<String, String>): Pair<Int, String> {
    val c = URL(url).openConnection() as HttpURLConnection
    runCatching { c.requestMethod = "PATCH" }.onFailure {
        val f = HttpURLConnection::class.java.getDeclaredField("method"); f.isAccessible = true
        val target = runCatching { c.javaClass.getDeclaredField("delegate").apply { isAccessible = true }.get(c) }.getOrNull() ?: c
        f.set(target, "PATCH"); if (target !== c) f.set(c, "PATCH")
    }
    c.connectTimeout = 15000; c.readTimeout = 25000
    headers.forEach { (k, v) -> c.setRequestProperty(k, v) }
    c.doOutput = true; c.setRequestProperty("Content-Type", "application/json"); c.outputStream.use { it.write(body.toByteArray()) }
    val code = c.responseCode
    val txt = (if (code < 400) c.inputStream else c.errorStream)?.bufferedReader()?.readText() ?: ""
    c.disconnect(); return code to txt
}

// ============================ Notion iki yönlü eşitleme ============================
object Notion {
    var status by mutableStateOf("")
    private fun h() = mapOf("Authorization" to "Bearer ${Secret.get("notion") ?: ""}", "Notion-Version" to "2025-09-03")
    private val statusKeys = mapOf(
        BookStatus.TO_READ to listOf("okuyaca", "okunacak", "istek", "to read"), BookStatus.READING to listOf("okuyorum", "okunuyor", "reading"),
        BookStatus.DONE to listOf("okudum", "bitti", "okundu", "read", "done"), BookStatus.PAUSED to listOf("ara ver", "beklemede", "paused"), BookStatus.DROPPED to listOf("bırak", "vazgeç", "yarım"))

    private fun plain(arr: JSONArray?): String = (0 until (arr?.length() ?: 0)).joinToString("") { arr!!.getJSONObject(it).optString("plain_text") }

    data class Schema(val title: String, val statusProp: String?, val statusType: String, val options: List<String>, val rating: String?, val ratingType: String, val pages: String?, val current: String?)

    private fun schema(ds: String): Schema {
        val (c, t) = http("https://api.notion.com/v1/data_sources/$ds", headers = h())
        if (c >= 400) throw Exception(JSONObject(t).optString("message", "Notion hatası $c"))
        val props = JSONObject(t).getJSONObject("properties")
        var title = "Name"; var sp: String? = null; var st = "select"; var opts = emptyList<String>(); var rating: String? = null; var rt = "number"; var pages: String? = null; var cur: String? = null
        for (k in props.keys()) {
            val p = props.getJSONObject(k); val type = p.getString("type"); val f = Fmt.fold(k)
            when {
                type == "title" -> title = k
                (type == "status" || type == "select") && sp == null -> {
                    val o = p.getJSONObject(type).optJSONArray("options") ?: JSONArray()
                    val names = (0 until o.length()).map { o.getJSONObject(it).getString("name") }
                    if (names.any { n -> statusKeys.values.flatten().any { Fmt.fold(n).contains(it) } }) { sp = k; st = type; opts = names }
                    else if (f.contains("puan") || f.contains("yildiz") || f.contains("beklenen")) { rating = k; rt = type }
                }
                type == "number" && (f.contains("puan") || f.contains("rating")) -> { rating = k; rt = "number" }
                type == "number" && (f.contains("sayfa") && !f.contains("su an") && !f.contains("kaldi")) && pages == null -> pages = k
                type == "number" && (f.contains("okunan") || f.contains("su an") || f.contains("current")) -> cur = k
            }
        }
        return Schema(title, sp, st, opts, rating, rt, pages, cur)
    }

    private fun optFor(s: Schema, b: BookStatus) = s.options.firstOrNull { o -> statusKeys[b]!!.any { Fmt.fold(o).contains(it) } }
    private fun statusOf(s: Schema, name: String) = statusKeys.entries.firstOrNull { (_, ks) -> ks.any { Fmt.fold(name).contains(it) } }?.key

    /** Notion → Rota (durum, puan, sayfa) ve Rota → Notion (son eşitlemeden sonra değişenler). */
    suspend fun sync(): String = withContext(Dispatchers.IO) {
        if (Secret.get("notion").isNullOrBlank()) return@withContext "Notion anahtarı yok"
        val ds = Store.s.notionDs
        val sc = schema(ds)
        var cursor: String? = null; val pages = mutableListOf<JSONObject>()
        do {
            val body = JSONObject().put("page_size", 100).apply { cursor?.let { put("start_cursor", it) } }
            val (c, t) = http("https://api.notion.com/v1/data_sources/$ds/query", "POST", body.toString(), h())
            if (c >= 400) throw Exception(JSONObject(t).optString("message", "Notion hatası $c"))
            val j = JSONObject(t); val r = j.getJSONArray("results"); for (i in 0 until r.length()) pages += r.getJSONObject(i)
            cursor = if (j.optBoolean("has_more")) j.optString("next_cursor") else null
        } while (cursor != null)
        var pulled = 0; var pushed = 0; var added = 0
        val last = Store.s.notionLast
        for (p in pages) {
            val props = p.getJSONObject("properties")
            val title = plain(props.optJSONObject(sc.title)?.optJSONArray("title")).trim(); if (title.isBlank()) continue
            val edited = runCatching { java.time.Instant.parse(p.getString("last_edited_time")).toEpochMilli() }.getOrDefault(0)
            val stName = sc.statusProp?.let { props.optJSONObject(it)?.optJSONObject(sc.statusType)?.optString("name") }.orEmpty()
            val st = statusOf(sc, stName)
            val rating = sc.rating?.let { r -> props.optJSONObject(r)?.let { o -> if (sc.ratingType == "number") o.optDouble("number", 0.0).toInt() else o.optJSONObject(sc.ratingType)?.optString("name")?.count { it == '★' } ?: 0 } } ?: 0
            val pg = sc.pages?.let { props.optJSONObject(it)?.optDouble("number", 0.0)?.toInt() } ?: 0
            val cur = sc.current?.let { props.optJSONObject(it)?.optDouble("number", 0.0)?.toInt() } ?: 0
            val b = Store.data.books.firstOrNull { it.notionId == p.getString("id") } ?: Store.data.books.firstOrNull { Fmt.fold(it.title) == Fmt.fold(title) }
            if (b == null) {
                Store.saveBook(Book(title = title, shelf = "Notion", status = st ?: BookStatus.TO_READ, pages = pg, currentPage = cur, notionId = p.getString("id"), notionAt = now(), tags = listOf("notion")))
                added++; continue
            }
            if (b.notionId.isBlank()) Store.update { d -> d.copy(books = d.books.map { if (it.id == b.id) it.copy(notionId = p.getString("id")) else it }) }
            val localChanged = b.updated > maxOf(b.notionAt, last)
            if (edited > maxOf(b.notionAt, last) && !localChanged) {
                Store.update { d -> d.copy(books = d.books.map { x -> if (x.id == b.id) x.copy(status = st ?: x.status, rating = if (rating in 1..5) rating else x.rating, pages = if (pg > 0) pg else x.pages, currentPage = if (cur > 0) cur else x.currentPage, notionAt = now()) else x }) }
                pulled++
            } else if (localChanged) {
                val props2 = JSONObject()
                if (sc.statusProp != null) optFor(sc, b.status)?.let { props2.put(sc.statusProp, JSONObject().put(sc.statusType, JSONObject().put("name", it))) }
                if (sc.rating != null && sc.ratingType == "number" && b.rating > 0) props2.put(sc.rating, JSONObject().put("number", b.rating))
                if (sc.pages != null && b.pages > 0) props2.put(sc.pages, JSONObject().put("number", b.pages))
                if (sc.current != null) props2.put(sc.current, JSONObject().put("number", b.currentPage))
                if (props2.length() > 0) {
                    val (c, t) = patch("https://api.notion.com/v1/pages/${p.getString("id")}", JSONObject().put("properties", props2).toString(), h())
                    if (c >= 400) throw Exception(JSONObject(t).optString("message", "Notion yazılamadı $c"))
                    pushed++
                }
                Store.update { d -> d.copy(books = d.books.map { x -> if (x.id == b.id) x.copy(notionAt = now()) else x }) }
            }
        }
        Store.settings { it.copy(notionLast = now()) }
        "Notion: $pulled güncellendi · $pushed gönderildi · $added yeni".also { status = it }
    }
}

// ============================ TMDB yeni bölüm bildirimi ============================
object Tmdb {
    private fun get(path: String): JSONObject {
        val k = Secret.get("tmdb") ?: throw Exception("TMDB anahtarı yok")
        val bearer = k.length > 40
        val sep = if (path.contains('?')) "&" else "?"
        val (c, t) = http("https://api.themoviedb.org/3$path${if (bearer) "" else "${sep}api_key=$k"}", headers = if (bearer) mapOf("Authorization" to "Bearer $k") else emptyMap())
        if (c >= 400) throw Exception(JSONObject(t).optString("status_message", "TMDB hatası $c"))
        return JSONObject(t)
    }

    /** İzleme listesindeki diziler için sonraki bölüm tarihini al; bugün yayımlanan varsa bildir. */
    suspend fun check(ctx: Context): Int = withContext(Dispatchers.IO) {
        var n = 0
        for (m in Store.data.media.filter { it.type != MediaType.MOVIE && it.status != MediaStatus.DROPPED }) {
            runCatching {
                var id = m.tmdbId
                if (id == 0) {
                    val r = get("/search/tv?language=tr-TR&query=" + URLEncoder.encode(m.title, "UTF-8")).getJSONArray("results")
                    if (r.length() == 0) return@runCatching
                    id = r.getJSONObject(0).getInt("id")
                }
                val tv = get("/tv/$id?language=tr-TR")
                val next = tv.optJSONObject("next_episode_to_air")
                val air = next?.optString("air_date").orEmpty()
                val label = next?.let { "S%02dE%02d".format(it.optInt("season_number"), it.optInt("episode_number")) + it.optString("name").let { s -> if (s.isNotBlank()) " · $s" else "" } }.orEmpty()
                Store.update { d -> d.copy(media = d.media.map { if (it.id == m.id) it.copy(tmdbId = id, nextAir = air, nextLabel = label) else it }) }
                if (air.isNotBlank() && runCatching { LocalDate.parse(air).toEpochDay() <= today() }.getOrDefault(false) && m.notifiedAir != air) {
                    Reminders.notify(ctx, 9100 + (m.id.hashCode() and 255), Reminders.CH_OTHER, "${m.title}: yeni bölüm", "$label bugün yayında", Intent(ctx, MainActivity::class.java).putExtra("go", "media").putExtra("id", m.id))
                    Store.update { d -> d.copy(media = d.media.map { if (it.id == m.id) it.copy(notifiedAir = air) else it }) }
                    n++
                }
            }
        }
        n
    }
}

class EcoWorker(c: Context, p: WorkerParameters) : CoroutineWorker(c, p) {
    override suspend fun doWork(): Result {
        Store.init(applicationContext)
        if (Store.s.tmdbOn) runCatching { Tmdb.check(applicationContext) }
        if (Store.s.notionSync) runCatching { Notion.sync() }
        Store.writeNow()
        return Result.success()
    }
    companion object {
        fun schedule(ctx: Context) {
            val wm = WorkManager.getInstance(ctx)
            if (Store.s.tmdbOn || Store.s.notionSync) wm.enqueueUniquePeriodicWork("eco", ExistingPeriodicWorkPolicy.UPDATE,
                PeriodicWorkRequestBuilder<EcoWorker>(6, TimeUnit.HOURS).setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build()).build())
            else wm.cancelUniqueWork("eco")
        }
    }
}

// ============================ Ortam sesleri (çevrimdışı, üretilmiş) ============================
object Ambient {
    val kinds = listOf("rain" to "🌧 Yağmur", "cafe" to "☕ Kafe", "library" to "📚 Kütüphane", "forest" to "🌲 Orman")
    var playing by mutableStateOf("")
    @Volatile private var run = false
    private var thread: Thread? = null

    fun toggle(kind: String) { if (playing == kind) stop() else start(kind) }

    fun start(kind: String) {
        stop(); if (kind.isBlank()) return
        run = true; playing = kind
        thread = Thread {
            val sr = 22050
            val buf = AudioTrack.getMinBufferSize(sr, AudioFormat.CHANNEL_OUT_MONO, AudioFormat.ENCODING_PCM_16BIT).coerceAtLeast(4096)
            val at = AudioTrack.Builder().setAudioAttributes(AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_MEDIA).setContentType(AudioAttributes.CONTENT_TYPE_MUSIC).build())
                .setAudioFormat(AudioFormat.Builder().setEncoding(AudioFormat.ENCODING_PCM_16BIT).setSampleRate(sr).setChannelMask(AudioFormat.CHANNEL_OUT_MONO).build()).setBufferSizeInBytes(buf * 2).build()
            at.play()
            val out = ShortArray(2048); val rnd = Random(System.nanoTime())
            var lp = 0.0; var lp2 = 0.0; var brown = 0.0; var t = 0L
            var b0 = 0.0; var b1 = 0.0; var b2 = 0.0
            var drop = 0.0; var dropF = 0.0; var clink = 0.0; var clinkF = 0.0; var bird = 0.0; var birdF = 0.0
            while (run) {
                val vol = Store.s.ambientVol.toDouble()
                for (i in out.indices) {
                    val w = rnd.nextDouble() * 2 - 1
                    val v = when (kind) {
                        "rain" -> { lp += 0.35 * (w - lp); lp2 += 0.08 * (w - lp2)
                            if (rnd.nextDouble() < 0.0016) { drop = 0.5 + rnd.nextDouble() * 0.4; dropF = 1200.0 + rnd.nextDouble() * 2600 }
                            drop *= 0.9985; lp * 0.55 + lp2 * 0.35 + drop * sin(2 * PI * dropF * t / sr) * 0.25 }
                        "cafe" -> { brown = (brown + w * 0.02).coerceIn(-1.0, 1.0) * 0.998
                            val murmur = brown * (0.7 + 0.3 * sin(2 * PI * 0.31 * t / sr) * sin(2 * PI * 0.07 * t / sr))
                            if (rnd.nextDouble() < 0.00012) { clink = 0.6; clinkF = 2500.0 + rnd.nextDouble() * 2500 }
                            clink *= 0.9993; murmur * 2.2 + clink * sin(2 * PI * clinkF * t / sr) * 0.18 }
                        "library" -> { b0 = 0.99765 * b0 + w * 0.0990460; b1 = 0.96300 * b1 + w * 0.2965164; b2 = 0.57000 * b2 + w * 1.0526913
                            (b0 + b1 + b2 + w * 0.1848) * 0.08 * (0.85 + 0.15 * sin(2 * PI * 0.05 * t / sr)) }
                        else -> { lp += 0.05 * (w - lp)
                            if (rnd.nextDouble() < 0.00008) { bird = 0.5; birdF = 2800.0 + rnd.nextDouble() * 1800 }
                            bird *= 0.9996; val chirp = bird * sin(2 * PI * (birdF + 600 * sin(2 * PI * 9.0 * t / sr)) * t / sr)
                            lp * 1.4 * (0.7 + 0.3 * sin(2 * PI * 0.11 * t / sr)) + chirp * 0.2 }
                    }
                    out[i] = (v * vol * 12000).toInt().coerceIn(-32767, 32767).toShort(); t++
                }
                at.write(out, 0, out.size)
            }
            runCatching { at.stop(); at.release() }
        }.apply { isDaemon = true; start() }
    }

    fun stop() { run = false; thread = null; playing = "" }
}

// ============================ Derin odak (Seyir + Kadraj) ============================
object Deep {
    /** Odak başlayınca Seyir dikkat dağıtıcıları kapatır, Kadraj odak listesini çalar. */
    fun start(ctx: Context, minutes: Int, title: String?) {
        val until = System.currentTimeMillis() + minutes * 60_000L
        if (Store.s.deepSeyir) ctx.sendBroadcast(Intent(Pk.FOCUS_START).setPackage(Pk.SEYIR).putExtra("minutes", minutes).putExtra("until", until).putExtra("title", title))
        if (Store.s.deepKadraj) ctx.sendBroadcast(Intent(Pk.FOCUS_START).setPackage(Pk.KADRAJ).putExtra("minutes", minutes).putExtra("until", until))
        if (Store.s.ambient.isNotBlank() && Ambient.playing.isBlank()) Ambient.start(Store.s.ambient)
    }
    fun end(ctx: Context) {
        listOf(Pk.SEYIR, Pk.KADRAJ).forEach { ctx.sendBroadcast(Intent(Pk.FOCUS_END).setPackage(it)) }
        Ambient.stop()
    }
}

// ============================ İz ve Nüsha ============================
object Eco {
    fun dayText(day: Long = today()): String {
        val d = Store.data
        val done = d.tasks.filter { it.doneAt?.let { x -> Fmt.dayOf(x) } == day }
        val focus = d.focus.filter { Fmt.dayOf(it.start) == day && it.kind == "focus" }.sumOf { it.minutes }
        val habits = d.habits.filter { h -> d.habitLogs.any { it.habitId == h.id && it.day == day && it.mark != HabitMark.SKIPPED } }
        val pages = Store.pagesOn(day)
        val r = d.reviews.firstOrNull { it.day == day }
        return buildString {
            append("Rota · ${Fmt.longDay(day)}\n")
            if (done.isNotEmpty()) append("Bitirdiklerim: ${done.joinToString { it.title }}\n")
            if (focus > 0) append("Odak: ${Fmt.dur(focus)}\n")
            if (habits.isNotEmpty()) append("Alışkanlıklar: ${habits.joinToString { (it.emoji.ifBlank { "•" }) + " " + it.name }}\n")
            if (pages > 0) append("Okuma: $pages sayfa\n")
            if (r != null && r.text.isNotBlank()) append("\n${r.text}")
        }.trim()
    }

    /** Gün sonu değerlendirmesi İz'e girdi taslağı olarak gider; İz yoksa paylaşılır. */
    fun sendToIz(ctx: Context, mood: Int = 0) {
        val i = Intent(Pk.IZ_DRAFT).setPackage(Pk.IZ).putExtra("text", dayText()).putExtra("mood", mood).putExtra("source", "rota").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        if (i.resolveActivity(ctx.packageManager) != null) { Lock.suppress = true; ctx.startActivity(i) } else Share.text(dayText())
    }

    fun izReady(ctx: Context) = Intent(Pk.IZ_DRAFT).setPackage(Pk.IZ).resolveActivity(ctx.packageManager) != null
    fun nushaReady(ctx: Context) = Pk.provider(ctx, "${Pk.NUSHA}.eco")

    /** Nüsha'nın sınav hazırlık planını görev olarak al (content://com.nusha.okuyucu.eco · call "plan"). */
    fun importNusha(ctx: Context): Int {
        val b = ctx.contentResolver.call(Uri.parse("content://${Pk.NUSHA}.eco"), "plan", null, null) ?: return 0
        return addTasks(JSONArray(b.getString("json") ?: "[]"), "nusha")
    }

    /** [{title, date(epochDay), time(dk), estMin, tags[], source, course}] → görev; source ile tekrar eklenmez. */
    fun addTasks(arr: JSONArray, origin: String): Int {
        var n = 0
        val have = Store.data.tasks.map { it.source }.filter { it.isNotBlank() }.toHashSet()
        val new = mutableListOf<Task>()
        for (i in 0 until arr.length()) {
            val o = arr.getJSONObject(i)
            val src = o.optString("source").ifBlank { "$origin:${o.optString("title")}:${o.optLong("date")}" }
            if (src in have) continue
            val tags = o.optJSONArray("tags")?.let { t -> (0 until t.length()).map { t.getString(it) } } ?: listOf("okul")
            new += Task(title = o.getString("title"), date = if (o.has("date")) o.getLong("date") else null, time = if (o.has("time")) o.getInt("time") else null,
                estMin = o.optInt("estMin", 45), tags = tags, category = "Ders", area = "Okul", priority = if (o.optBoolean("exam")) Priority.HIGH else Priority.MID,
                desc = o.optString("desc"), source = src, project = o.optString("course"), link = o.optString("link"))
            n++
        }
        if (new.isNotEmpty()) Store.update { d -> d.copy(tasks = d.tasks + new) }
        return n
    }
}

/**
 * Rota'nın ekosistem kapısı: content://com.rota.app.eco
 *  - call("today") → text, done, total, focus, habitsDone, habitsTotal  (İz günün özeti)
 *  - call("tasks", "from,to") → json: [{id,title,date,time,estMin,done,category,priority,tags}]  (Açık Defter içe al)
 *  - call("addTasks", extras json) → count  (Nüsha hazırlık planı, Pomodoro vb.)
 *  - call("focusLog", "fromMs,toMs") → json [{start, minutes, title}]  (Açık Defter: çalışma bloğu yapıldı mı)
 *  - call("focus", extras minutes, title) → Odak oturumu kaydı (Nüsha Pomodoro → Rota)
 * Yalnızca ekosistem imzalı uygulamalar çağırabilir.
 */
class EcoProvider : ContentProvider() {
    override fun onCreate() = true
    override fun call(method: String, arg: String?, extras: Bundle?): Bundle? {
        val ctx = context ?: return null
        Store.init(ctx)
        if (callingPackage != ctx.packageName && !kasa.sdk.KasaSdk.trusted(ctx, callingPackage)) throw SecurityException("Ekosistem dışı uygulama")
        return when (method) {
            "today" -> {
                val p = Stats.progress()
                Bundle().apply {
                    putString("text", Eco.dayText()); putInt("done", p.tasksDone); putInt("total", p.tasksTotal); putInt("habitsDone", p.habitsDone); putInt("habitsTotal", p.habitsTotal)
                    putInt("focus", Store.data.focus.filter { Fmt.dayOf(it.start) == today() && it.kind == "focus" }.sumOf { it.minutes })
                }
            }
            "tasks" -> {
                val (a, b) = arg?.split(',')?.mapNotNull { it.trim().toLongOrNull() }?.let { (it.getOrNull(0) ?: today()) to (it.getOrNull(1) ?: today() + 6) } ?: (Fmt.weekStart() to Fmt.weekStart() + 6)
                val arr = JSONArray()
                Store.data.tasks.filter { it.status != TaskStatus.ARCHIVED && it.date != null && it.date in a..b }.forEach { t ->
                    arr.put(JSONObject().put("id", t.id).put("title", t.title).put("date", t.date).put("time", t.time ?: -1).put("estMin", t.estMin).put("done", t.status == TaskStatus.DONE)
                        .put("category", t.category).put("priority", t.priority.name).put("tags", JSONArray(t.tags)).put("source", t.source))
                }
                Bundle().apply { putString("json", arr.toString()) }
            }
            "done" -> {
                // [{source, done}] → kaynağı eşleşen görevlerin tamamlanma durumu (Açık Defter eşitlemesi)
                val arr = JSONArray(extras?.getString("json") ?: "[]")
                val want = (0 until arr.length()).map { arr.getJSONObject(it) }.filter { it.has("done") }.associate { it.optString("source") to it.getBoolean("done") }
                var n = 0
                Store.update { d -> d.copy(tasks = d.tasks.map { t ->
                    val w = want[t.source]
                    if (w == null || t.source.isBlank() || (t.status == TaskStatus.DONE) == w) t
                    else { n++; t.copy(status = if (w) TaskStatus.DONE else TaskStatus.OPEN, doneAt = if (w) System.currentTimeMillis() else null, updated = now()) }
                }) }
                Store.writeNow(); Bundle().apply { putInt("count", n) }
            }
            "focusLog" -> {
                // [{start, minutes, title}]: Açık Defter çalışma bloğunu "yapıldı" saymak için
                val (a, b) = arg?.split(',')?.mapNotNull { it.trim().toLongOrNull() }?.let { (it.getOrNull(0) ?: 0L) to (it.getOrNull(1) ?: Long.MAX_VALUE) } ?: (0L to Long.MAX_VALUE)
                val arr = JSONArray()
                Store.data.focus.filter { it.kind == "focus" && it.start in a..b }.forEach { f ->
                    arr.put(JSONObject().put("start", f.start).put("minutes", f.minutes).put("title", f.taskId?.let { id -> Store.data.tasks.firstOrNull { it.id == id }?.title } ?: ""))
                }
                Bundle().apply { putString("json", arr.toString()) }
            }
            "addTasks" -> Bundle().apply { putInt("count", Eco.addTasks(JSONArray(extras?.getString("json") ?: "[]"), callingPackage ?: "eco")) }
            "focus" -> {
                val m = extras?.getInt("minutes", 0) ?: 0
                if (m > 0) Store.addFocus(FocusSession(start = System.currentTimeMillis() - m * 60_000L, minutes = m, planned = m))
                Store.writeNow(); Bundle().apply { putBoolean("ok", m > 0) }
            }
            // Eşik: kilit ekranının dersleri, sınavları ve odağı
            "esik" -> {
                Okul.init(ctx); Odak.yukle(ctx); Odak.kontrol(ctx)
                val n = java.time.LocalDateTime.now(); val z = java.time.ZoneId.systemDefault(); fun ms(t: java.time.LocalDateTime) = t.atZone(z).toInstant().toEpochMilli()
                val k = Store.data.okul; val v = Okul.veri
                val ders = JSONArray(); (0L..9L).forEach { g -> OkulHesap.dersler(v, n.toLocalDate().plusDays(g)).forEach { ders.put(JSONObject().put("ad", it.ders).put("bas", ms(it.basla)).put("bit", ms(it.bitir))) } }
                val sinav = JSONArray(); OkulHesap.sinavlar(v, n, k.gecti).take(12).forEach { sinav.put(JSONObject().put("ad", v.kisa(it.ders)).put("at", ms(it.at)).put("salon", it.salon).put("but", it.but)) }
                val odak = JSONObject().put("son", FocusState.endAt).put("dur", FocusState.paused).put("calisma", FocusState.phase == "focus").put("plan", if (FocusState.phase == "focus") FocusState.planned else Store.s.pomodoroBreak).put("tur", FocusState.round).put("mola", Store.s.pomodoroBreak)
                    .put("ad", FocusState.taskId?.let { Store.task(it)?.title } ?: "")
                Bundle().apply { putString("json", JSONObject().put("ders", ders).put("sinav", sinav).put("odak", odak).toString()) }
            }
            "odak" -> { Odak.yukle(ctx); when (arg) { "dur" -> if (Odak.suruyor) Odak.duraklat(ctx); "devam" -> if (FocusState.paused > 0) Odak.basla(ctx); "bitir" -> if (Odak.suruyor || FocusState.paused > 0) { Odak.bitir(ctx); Store.writeNow() } }; Bundle().apply { putBoolean("ok", true) } }
            "not" -> {
                val t = extras?.getString("metin")?.trim().orEmpty().take(4000)
                if (t.isNotEmpty()) {
                    if (arg == "Günlük") GunlukDepo.kaydet(Gunluk(time = "%02d:%02d".format(java.time.LocalTime.now().hour, java.time.LocalTime.now().minute), body = t)) else Ekleme.kaydet(if (arg == "Not") "Not" else "Görev", t)
                    Store.writeNow()
                }
                Bundle().apply { putBoolean("ok", t.isNotEmpty()) }
            }
            else -> null
        }
    }
    override fun query(uri: Uri, p: Array<out String>?, s: String?, a: Array<out String>?, o: String?): Cursor? = null
    override fun getType(uri: Uri): String? = null
    override fun insert(uri: Uri, values: ContentValues?): Uri? = null
    override fun delete(uri: Uri, s: String?, a: Array<out String>?) = 0
    override fun update(uri: Uri, v: ContentValues?, s: String?, a: Array<out String>?) = 0
}

// ============================ Sabah ritüeli hatırlatıcısı ============================
object Ritual {
    fun schedule(ctx: Context) {
        val am = ctx.getSystemService(AlarmManager::class.java)
        val pi = PendingIntent.getBroadcast(ctx, 7100, Intent(ctx, RitualReceiver::class.java), PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
        am.cancel(pi)
        val m = Store.s.ritualReminder ?: return
        var t = LocalDate.now().atStartOfDay(java.time.ZoneId.systemDefault()).plusMinutes(m.toLong()).toInstant().toEpochMilli()
        if (t <= System.currentTimeMillis()) t += 86_400_000L
        am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, t, pi)
    }
    fun done(day: Long = today()) = Store.data.dayPlans.any { it.day == day && it.ritual }
    fun energy(day: Long = today()) = Store.data.dayPlans.firstOrNull { it.day == day }?.energy ?: 2
}

class RitualReceiver : BroadcastReceiver() {
    override fun onReceive(ctx: Context, intent: Intent) {
        Store.init(ctx)
        if (!Ritual.done() && Store.s.sabahAt == null) Reminders.notify(ctx, 7101, Reminders.CH_TASK, "Günaydın — 60 saniyelik ritüel", "Enerjini seç, bugünün 3 önemli işini belirle.", Intent(ctx, MainActivity::class.java).putExtra("go", "ritual"))
        Ritual.schedule(ctx)
    }
}

// ============================ Ayın Rotası hikâyesi ============================
object Story {
    data class Month(val label: String, val tasks: Int, val focusMin: Int, val books: Int, val pages: Int, val bestStreak: Int, val bestHabit: String, val topArea: String, val episodes: Int, val days: Int)

    fun month(ref: Long = today()): Month {
        val d = Store.data; val m = LocalDate.ofEpochDay(ref)
        val from = m.withDayOfMonth(1).toEpochDay(); val to = m.withDayOfMonth(m.lengthOfMonth()).toEpochDay()
        fun inM(ms: Long?) = ms != null && Fmt.dayOf(ms) in from..to
        val tasks = d.tasks.count { inM(it.doneAt) }
        val focus = d.focus.filter { it.kind == "focus" && inM(it.start) }.sumOf { it.minutes }
        val books = d.books.count { it.status == BookStatus.DONE && inM(it.finished) }
        val pages = d.sessions.filter { inM(it.start) }.sumOf { it.pages }
        val streaks = d.habits.filter { !it.archived }.map { it to Habits.streak(it, d.habitLogs, ref).best }
        val best = streaks.maxByOrNull { it.second }
        val area = Balance.minutes(d, m.dayOfMonth, ref).maxByOrNull { it.value }?.takeIf { it.value > 0 }?.key ?: "—"
        val eps = d.watchLogs.count { it.day in from..to && it.episode != null }
        val days = (d.tasks.mapNotNull { it.doneAt?.let(Fmt::dayOf) } + d.focus.map { Fmt.dayOf(it.start) }).filter { it in from..to }.distinct().size
        return Month("${Fmt.month(m.monthValue)} ${m.year}", tasks, focus, books, pages, best?.second ?: 0, best?.first?.let { (it.emoji + " " + it.name).trim() } ?: "—", area, eps, days)
    }

    /** 1080×1920 paylaşılabilir story görseli. */
    fun render(ctx: Context, s: Month): Bitmap {
        val w = 1080; val h = 1920
        val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888); val c = ACanvas(bmp)
        val bg = Paint().apply { shader = LinearGradient(0f, 0f, w.toFloat(), h.toFloat(), intArrayOf(0xFFD9DDDE.toInt(), 0xFFD9DDDE.toInt(), 0xFFD9DDDE.toInt()), null, Shader.TileMode.CLAMP) }
        c.drawRect(0f, 0f, w.toFloat(), h.toFloat(), bg)
        val glow = Paint(Paint.ANTI_ALIAS_FLAG).apply { shader = android.graphics.RadialGradient(w * 0.85f, 260f, 620f, 0x66FF7A45, 0x00FF7A45, Shader.TileMode.CLAMP) }
        c.drawCircle(w * 0.85f, 260f, 620f, glow)
        val tf = runCatching { ctx.resources.getFont(R.font.jakarta_regular) }.getOrDefault(Typeface.DEFAULT)
        fun p(size: Float, color: Int, bold: Boolean = false) = Paint(Paint.ANTI_ALIAS_FLAG).apply { textSize = size; this.color = color; typeface = Typeface.create(tf, if (bold) Typeface.BOLD else Typeface.NORMAL) }
        c.drawText("AYIN ROTASI", 90f, 220f, p(40f, 0xFF4A84EA.toInt(), true).apply { letterSpacing = 0.18f })
        c.drawText(s.label, 90f, 330f, p(96f, 0xFF1E2326.toInt(), true))
        // rota çizgisi
        val line = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeWidth = 10f; strokeCap = Paint.Cap.ROUND; shader = LinearGradient(90f, 0f, 990f, 0f, 0xFF4A84EA.toInt(), 0xFF76571D.toInt(), Shader.TileMode.CLAMP) }
        val path = android.graphics.Path().apply { moveTo(90f, 470f); cubicTo(360f, 380f, 560f, 600f, 990f, 430f) }
        c.drawPath(path, line)
        c.drawCircle(990f, 430f, 18f, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xFF76571D.toInt() })
        val tiles = listOf(
            "${s.tasks}" to "görev tamamlandı", Fmt.dur(s.focusMin) to "derin odak", "${s.books}" to "kitap bitti · ${s.pages} sayfa",
            "${s.bestStreak}" to "en uzun seri · ${s.bestHabit}", s.topArea to "en çok zaman ayrılan alan", "${s.days}" to "aktif gün",
        )
        tiles.forEachIndexed { i, (v, l) ->
            val col = i % 2; val row = i / 2
            val x = 90f + col * 465f; val y = 620f + row * 360f
            c.drawRoundRect(RectF(x, y, x + 435f, y + 320f), 44f, 44f, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0x22FFFFFF })
            c.drawRoundRect(RectF(x, y, x + 435f, y + 320f), 44f, 44f, Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeWidth = 2f; color = 0x33FF7A45 })
            val vp = p(if (v.length > 7) 62f else 92f, 0xFF1E2326.toInt(), true)
            c.drawText(v, x + 40f, y + 160f, vp)
            val lp = p(34f, 0xFF50585C.toInt())
            var line1 = l; var line2 = ""
            if (lp.measureText(l) > 360f) { val cut = l.lastIndexOf(' ', 22).coerceAtLeast(10); line1 = l.take(cut); line2 = l.drop(cut).trim() }
            c.drawText(line1, x + 40f, y + 225f, lp); if (line2.isNotBlank()) c.drawText(line2.take(24), x + 40f, y + 270f, lp)
        }
        c.drawText("Planla. Takip et. Başar.", 90f, 1800f, p(38f, 0xFF5D666B.toInt()))
        c.drawText("ROTA", 860f, 1800f, p(44f, 0xFF4A84EA.toInt(), true))
        return bmp
    }

    fun share(ctx: Context, bmp: Bitmap) {
        val dir = File(ctx.cacheDir, "share").apply { mkdirs() }
        val f = File(dir, "ayin-rotasi.png"); f.outputStream().use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
        val uri = FileProvider.getUriForFile(ctx, "${ctx.packageName}.files", f)
        Lock.suppress = true
        ctx.startActivity(Intent.createChooser(Intent(Intent.ACTION_SEND).setType("image/png").putExtra(Intent.EXTRA_STREAM, uri).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION), "Ayın Rotası").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    }
}

// ============================ Widget seti ============================
internal fun openApp(ctx: Context, code: Int, go: String?) = PendingIntent.getActivity(ctx, code, Intent(ctx, MainActivity::class.java).apply { go?.let { putExtra("go", it) } }.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP), PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)

/** Alışkanlık ızgarası: bugünkü alışkanlıklar ve son 7 gün. */
class HabitWidget : AppWidgetProvider() {
    override fun onUpdate(ctx: Context, mgr: AppWidgetManager, ids: IntArray) {
        Store.init(ctx)
        val v = RemoteViews(ctx.packageName, R.layout.widget_habits)
        val d = Store.data; val t = today()
        val hs = d.habits.filter { !it.archived }.take(4); v.removeAllViews(R.id.wh_liste)
        hs.forEach { h -> v.addView(R.id.wh_liste, RemoteViews(ctx.packageName, R.layout.widget_alis).apply { setTextViewText(R.id.wa_ad, (h.emoji + " " + h.name).trim()); setImageViewBitmap(R.id.wa_i, WCiz.gunler((t - 6..t).map { day -> d.habitLogs.any { it.habitId == h.id && it.day == day && it.mark != HabitMark.SKIPPED } }, WCiz.MAVI)) }) }
        v.setTextViewText(R.id.wh_title, if (hs.isEmpty()) "Alışkanlık eklemek için dokun" else "Alışkanlıklar, bugün ${hs.count { h -> d.habitLogs.any { it.habitId == h.id && it.day == t && it.mark != HabitMark.SKIPPED } }} / ${hs.size}")
        v.setOnClickPendingIntent(R.id.wh_root, openApp(ctx, 8101, "growth"))
        ids.forEach { mgr.updateAppWidget(it, v) }
    }
}

/** Odak zamanlayıcı: tek dokunuşla 25 dk odak. */
class FocusWidget : AppWidgetProvider() {
    override fun onUpdate(ctx: Context, mgr: AppWidgetManager, ids: IntArray) {
        Store.init(ctx)
        val v = RemoteViews(ctx.packageName, R.layout.widget_focus)
        val m = Store.data.focus.filter { Fmt.dayOf(it.start) == today() && it.kind == "focus" }.sumOf { it.minutes }
        v.setTextViewText(R.id.wf_sub, if (m == 0) "dakika odak" else "bugün ${Fmt.dur(m)}"); v.setTextViewText(R.id.wf_btn, "${Store.s.pomodoroWork}"); v.setImageViewBitmap(R.id.wf_i2, WCiz.kure(.5f))
        v.setOnClickPendingIntent(R.id.wf_root, openApp(ctx, 8102, "focus"))
        ids.forEach { mgr.updateAppWidget(it, v) }
    }
}

/** Hızlı ekle: doğal dil satırını açar. */
class AddWidget : AppWidgetProvider() {
    override fun onUpdate(ctx: Context, mgr: AppWidgetManager, ids: IntArray) {
        val v = RemoteViews(ctx.packageName, R.layout.widget_add)
        v.setOnClickPendingIntent(R.id.wa_root, openApp(ctx, 8103, "quick")); v.setOnClickPendingIntent(R.id.wa_g, openApp(ctx, 8121, "ekle_Görev")); v.setOnClickPendingIntent(R.id.wa_h, openApp(ctx, 8122, "ekle_Harcama")); v.setOnClickPendingIntent(R.id.wa_m, openApp(ctx, 8123, "sesle"))
        ids.forEach { mgr.updateAppWidget(it, v) }
    }
}

object Widgets {
    fun refreshAll(ctx: Context) {
        RotaWidget.updateAll(ctx)
        val mgr = AppWidgetManager.getInstance(ctx)
        listOf(OkulWidget::class.java, YemekWidget::class.java, HavaWidget::class.java, SinavWidget::class.java, YolWidget::class.java, HabitWidget::class.java, FocusWidget::class.java, AddWidget::class.java).forEach { c ->
            val ids = mgr.getAppWidgetIds(ComponentName(ctx, c))
            if (ids.isNotEmpty()) ctx.sendBroadcast(Intent(ctx, c).setAction(AppWidgetManager.ACTION_APPWIDGET_UPDATE).putExtra(AppWidgetManager.EXTRA_APPWIDGET_IDS, ids))
        }
    }
}
