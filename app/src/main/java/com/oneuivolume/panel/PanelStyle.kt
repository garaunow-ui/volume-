package com.oneuivolume.panel

/** Bentuk / perilaku panel untuk tiap "bahasa desain". Warna diatur terpisah lewat tema. */
class PanelStyle(
    val barW: Float,            // dp
    val barH: Float,            // dp
    val barCorner: Float,       // pecahan dari lebar bar (0.5 = pil penuh)
    val gap: Float,             // jarak antar bar (dp)
    val pad: Float,             // padding kartu (dp)
    val cardRadius: Float,      // dp
    val cardVisible: Boolean,   // false = tanpa kartu, tiap bar berdiri sendiri (gaya iOS)
    val iconTop: Boolean,       // ikon di atas bar (true) atau di bawah (false)
    val percent: Boolean,       // tampilkan persen secara bawaan
    val chevron: Boolean,       // tombol perluas berbentuk panah (true) atau titik tiga (false)
    val glassBars: Boolean,     // bar selalu bergaya kaca
    val moon: Boolean,          // ikon DND berbentuk bulan
    val appearStiffness: Float, val appearDamping: Float,
    val expandStiffness: Float, val expandDamping: Float
)

object Styles {
    val names = listOf("One UI 9", "ColorOS 17", "iOS 27", "HyperOS 4")

    private val oneUi = PanelStyle(
        barW = 40f, barH = 180f, barCorner = 0.5f, gap = 8f, pad = 12f, cardRadius = 30f,
        cardVisible = true, iconTop = false, percent = false, chevron = false, glassBars = false, moon = false,
        appearStiffness = 360f, appearDamping = 0.84f, expandStiffness = 330f, expandDamping = 0.78f
    )
    private val colorOs = PanelStyle(
        barW = 50f, barH = 168f, barCorner = 0.40f, gap = 10f, pad = 12f, cardRadius = 28f,
        cardVisible = true, iconTop = true, percent = true, chevron = true, glassBars = false, moon = false,
        appearStiffness = 420f, appearDamping = 0.90f, expandStiffness = 380f, expandDamping = 0.82f
    )
    private val ios = PanelStyle(
        barW = 32f, barH = 150f, barCorner = 0.5f, gap = 12f, pad = 8f, cardRadius = 26f,
        cardVisible = false, iconTop = false, percent = false, chevron = false, glassBars = true, moon = true,
        appearStiffness = 300f, appearDamping = 0.72f, expandStiffness = 280f, expandDamping = 0.70f
    )
    private val hyperOs = PanelStyle(
        barW = 44f, barH = 188f, barCorner = 0.32f, gap = 9f, pad = 12f, cardRadius = 26f,
        cardVisible = true, iconTop = false, percent = true, chevron = false, glassBars = false, moon = false,
        appearStiffness = 400f, appearDamping = 0.88f, expandStiffness = 360f, expandDamping = 0.80f
    )

    fun get(i: Int): PanelStyle = when (i) { 1 -> colorOs; 2 -> ios; 3 -> hyperOs; else -> oneUi }
}
