package com.ex30.track.timing

import com.ex30.track.model.ComparisonKey
import com.ex30.track.model.LapTrace
import com.ex30.track.model.PerfColor
import com.ex30.track.model.ReferenceLap

/** En iyi sektör: süre ve sektörün kendi izi (optimal tur referansı oluşturmak için). */
data class SectorBest(val nanos: Long, val trace: SectorTrace)

/** Sektör izi: tur mesafesi (m) ve sektör başından geçen süre. */
class SectorTrace(val distancesM: DoubleArray, val elapsedNanos: LongArray)

/** Tek bir karşılaştırma anahtarına ait en iyiler (tüm zamanlar ya da seans). */
class BestSet(val sectorCount: Int) {
    var bestLap: ReferenceLap? = null
    val bestSectors: Array<SectorBest?> = arrayOfNulls(sectorCount)
    var bestMiniNanos: LongArray? = null

    /** En iyi sektörlerin toplamı; her sektörün geçerli bir en iyisi yoksa null. */
    fun optimalNanos(): Long? {
        var sum = 0L
        for (s in bestSectors) sum += (s ?: return null).nanos
        return sum
    }

    /** En iyi sektör izlerini uç uca ekleyerek bileşik optimal tur referansı oluşturur. */
    fun optimalReference(label: String, key: ComparisonKey?): ReferenceLap? {
        val total = optimalNanos() ?: return null
        val b = LapTrace.Builder()
        var offset = 0L
        for (s in bestSectors) {
            s!!
            for (i in s.trace.distancesM.indices) b.add(s.trace.distancesM[i], offset + s.trace.elapsedNanos[i])
            offset += s.nanos
        }
        return ReferenceLap(label, total, bestSectors.map { it!!.nanos }, b.build(), key)
    }
}

/** Kalıcı (tüm zamanlar) rekor defteri. Faz 4'te diske yazılacak; şimdilik bellekte. */
class RecordBook {
    private val byKey = HashMap<ComparisonKey, BestSet>()
    fun forKey(key: ComparisonKey, sectorCount: Int): BestSet =
        byKey.getOrPut(key) { BestSet(sectorCount) }
}

object PerfClassifier {
    /**
     * Rengi, rekorlar GÜNCELLENMEDEN ÖNCE hesaplar.
     * PURPLE: tüm zamanların en iyisinden hızlı (ya da ilk ölçüm). GREEN: seansın en iyisinden hızlı.
     * YELLOW: seansın en iyisinden yavaş. Geçersiz: RED.
     */
    fun classify(nanos: Long?, valid: Boolean, allTimeBest: Long?, sessionBest: Long?): PerfColor = when {
        !valid || nanos == null -> PerfColor.RED
        allTimeBest == null || nanos < allTimeBest -> PerfColor.PURPLE
        sessionBest == null || nanos < sessionBest -> PerfColor.GREEN
        else -> PerfColor.YELLOW
    }
}
