package com.ex30.track.model

/** Pist üzerinde iki noktayla tanımlı zamanlama çizgisi (başlangıç/bitiş ya da sektör çizgisi). */
data class Gate(val a: LatLon, val b: LatLon)

enum class TrackDirection { CLOCKWISE, COUNTER_CLOCKWISE }

/** Pist verisinin kaynağı. Doğrulanmamış veri VERIFIED_SOURCE olarak işaretlenmez. */
enum class Provenance { SIMULATED, USER_DEFINED, VERIFIED_SOURCE }

/**
 * Bir pistin tek bir düzeni (layout) ve sürüş yönü.
 *
 * @property centerline Kapalı döngü, sürüş yönünde sıralı orta hat noktaları.
 * @property sectorSplits Başlangıç/bitiş dışındaki sektör çizgileri, sürüş sırasıyla.
 *   Sektör sayısı = sectorSplits.size + 1.
 * @property pitLane Pit yolunu çevreleyen çokgen (isteğe bağlı).
 */
data class TrackLayout(
    val trackId: String,
    val layoutId: String,
    val name: String,
    val centerline: List<LatLon>,
    val startFinish: Gate,
    val sectorSplits: List<Gate>,
    val direction: TrackDirection,
    val pitLane: List<LatLon>? = null,
    val provenance: Provenance,
) {
    init {
        require(centerline.size >= 3) { "Orta hat en az 3 nokta içermeli" }
    }

    val sectorCount: Int get() = sectorSplits.size + 1
}

/** Sektör/tur karşılaştırmaları yalnızca aynı anahtar içinde yapılır. */
data class ComparisonKey(
    val trackId: String,
    val layoutId: String,
    val direction: TrackDirection,
    val carProfileId: String,
)
