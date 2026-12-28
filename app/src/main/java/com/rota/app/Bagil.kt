package com.rota.app

import kotlinx.serialization.Serializable
import kotlin.math.ceil

/** Mühendislik Fakültesi bağıl değerlendirme kuralları. gecmeT: C2 (CC) için gereken T puanı; yönergedeki tablo gelince veri/okul.json'a yazılır. */
@Serializable data class BagilKural(val baraj: Int = 35, val ham: Int = 40, val mutlak: Int = 60, val gecmeT: Int? = null)

enum class BagilHal { VIZE_YOK, BEKLIYOR, GECTI, BARAJ, HAM, CAN_GECTI, CAN_KALDI, CANDA, KALDI }

/** Finalden gerekenler: giris çana girmek, kesin çansız geçmek, can sınıfın ortalamasıyla geçmek, orta sınıf ortalamasını yakalamak için. */
data class BagilDurum(val hal: BagilHal, val giris: Int?, val kesin: Int?, val can: Int?, val orta: Int?, val t: Double?)

object Bagil {
    /** Ham not (0–100) → T puanı. */
    fun t(ham: Double, ort: Double, ss: Double) = 10 * (ham - ort) / ss + 50

    /** Çan uygulanır mı: sınıf 20 kişiden azsa, ortalama 80 ve üstüyse ya da sapma 0 ise uygulanmaz. */
    fun uygulanir(n: DersNot) = !n.cansiz && (n.ort ?: 0.0) < 80 && n.ss != 0.0

    fun durum(n: DersNot, k: BagilKural, gecmeT: Int? = k.gecmeT): BagilDurum {
        fun fin(ham: Double): Int? = if (n.finYuzde <= 0) null else maxOf(k.baraj, ceil((ham * 100 - n.onPuan) / n.finYuzde - 1e-9).toInt())
        val can = uygulanir(n); val ort = n.ort; val ss = n.ss; val bilinen = can && ort != null && ss != null && ss > 0
        val kesin = fin(k.mutlak.toDouble()); val giris = if (can) fin(k.ham.toDouble()) else null
        val canF = if (bilinen && gecmeT != null) fin(maxOf(k.ham.toDouble(), ort!! + (gecmeT - 50) / 10.0 * ss!!))?.let { minOf(it, kesin ?: it) } else null
        val orta = if (can && ort != null) fin(maxOf(k.ham.toDouble(), ort)) else null
        val top = OkulHesap.toplam(n)
        val tp = if (bilinen && top != null && top >= k.ham * 100 && (n.fin ?: 100) >= k.baraj) t(top / 100.0, ort!!, ss!!) else null
        val hal = when {
            n.vize == null && n.vizeYuzde > 0 -> BagilHal.VIZE_YOK
            top == null -> BagilHal.BEKLIYOR
            n.finYuzde > 0 && (n.fin ?: 0) < k.baraj -> BagilHal.BARAJ
            top >= k.mutlak * 100 -> BagilHal.GECTI
            !can -> BagilHal.KALDI
            top < k.ham * 100 -> BagilHal.HAM
            tp == null || gecmeT == null -> BagilHal.CANDA
            tp >= gecmeT -> BagilHal.CAN_GECTI
            else -> BagilHal.CAN_KALDI
        }
        return BagilDurum(hal, giris, kesin, canF, orta, tp)
    }
}
