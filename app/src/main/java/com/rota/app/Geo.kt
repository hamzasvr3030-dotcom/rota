package com.rota.app

import android.Manifest
import android.annotation.SuppressLint
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.location.Location
import android.location.LocationManager
import android.os.Build
import androidx.core.content.ContextCompat
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.coroutines.resume

/**
 * Konuma göre hatırlatma: görevde bir yer seçiliyse o yere girince bildirim gelir.
 * Google servisi kullanmaz (Android'in yakınlık uyarısı); konum telefondan çıkmaz.
 */
object Geo {
    private const val PREF = "geo"

    fun fine(ctx: Context) = ContextCompat.checkSelfPermission(ctx, Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED
    fun background(ctx: Context) = Build.VERSION.SDK_INT < 29 || ContextCompat.checkSelfPermission(ctx, Manifest.permission.ACCESS_BACKGROUND_LOCATION) == PackageManager.PERMISSION_GRANTED

    private fun pi(ctx: Context, id: String, flags: Int) = PendingIntent.getBroadcast(ctx, ("geo:$id").hashCode(),
        Intent(ctx, GeoReceiver::class.java).putExtra("id", id), PendingIntent.FLAG_MUTABLE or flags)

    /** Açık ve yeri olan görevler için uyarıları kurar, artık gerekmeyenleri kaldırır. */
    @SuppressLint("MissingPermission")
    fun sync(ctx: Context) {
        val lm = ctx.getSystemService(LocationManager::class.java) ?: return
        val prefs = ctx.getSharedPreferences(PREF, Context.MODE_PRIVATE)
        val d = Store.data
        val want = if (!fine(ctx)) emptyMap() else d.tasks.filter { it.status == TaskStatus.OPEN && it.place != null }
            .mapNotNull { t -> d.places.firstOrNull { it.name == t.place }?.let { t.id to it } }.toMap()
        val had = prefs.getStringSet("ids", emptySet()).orEmpty()
        for (id in had - want.keys) pi(ctx, id, PendingIntent.FLAG_NO_CREATE)?.let { runCatching { lm.removeProximityAlert(it) }; it.cancel() }
        for ((id, p) in want) runCatching {
            lm.addProximityAlert(p.lat, p.lon, p.radius.toFloat(), -1, pi(ctx, id, PendingIntent.FLAG_UPDATE_CURRENT))
        }
        prefs.edit().putStringSet("ids", want.keys).apply()
    }

    /** Şu anki konum (en çok 15 sn bekler). */
    @SuppressLint("MissingPermission")
    suspend fun here(ctx: Context): Location? {
        if (!fine(ctx)) return null
        val lm = ctx.getSystemService(LocationManager::class.java) ?: return null
        val prov = listOf(LocationManager.GPS_PROVIDER, LocationManager.NETWORK_PROVIDER).filter { runCatching { lm.isProviderEnabled(it) }.getOrDefault(false) }
        if (Build.VERSION.SDK_INT >= 30) for (p in prov.reversed() + prov) {
            val l = withTimeoutOrNull(15_000) {
                suspendCancellableCoroutine<Location?> { c -> lm.getCurrentLocation(p, null, ctx.mainExecutor) { c.resume(it) } }
            }
            if (l != null) return l
        }
        return prov.mapNotNull { runCatching { lm.getLastKnownLocation(it) }.getOrNull() }.maxByOrNull { it.time }
    }
}

class GeoReceiver : BroadcastReceiver() {
    override fun onReceive(ctx: Context, intent: Intent) {
        if (!intent.getBooleanExtra(LocationManager.KEY_PROXIMITY_ENTERING, false)) return
        Store.init(ctx)
        val id = intent.getStringExtra("id") ?: return
        val t = Store.task(id)?.takeIf { it.status == TaskStatus.OPEN } ?: return
        runCatching { Reminders.channels(ctx) }
        Reminders.notify(ctx, ("geo:$id").hashCode(), Reminders.CH_TASK, "📍 ${t.place}: ${t.title}", "Bu yere geldin — görevin seni bekliyor", Intent().putExtra("go", "task").putExtra("id", id))
    }
}
