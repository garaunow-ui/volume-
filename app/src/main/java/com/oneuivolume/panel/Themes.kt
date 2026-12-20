package com.oneuivolume.panel

class PanelTheme(
    val card: Int,
    val cardStroke: Int,
    val track: Int,
    val fillTop: Int,
    val fillBottom: Int,
    val iconOnTrack: Int,
    val iconOnFill: Int,
    val dots: Int,
    val accent: Int,
    val glass: Boolean
)

object Themes {
    val names = listOf("Bawaan style", "Dark", "White", "Liquid Glass", "Custom")

    /** Urutan warna yang bisa diedit di tema Custom. */
    val colorLabels = listOf(
        "Latar kartu", "Garis tepi kartu", "Track bar (belakang)", "Isi bar (atas)",
        "Isi bar (bawah)", "Ikon di track", "Ikon di dalam isi bar", "Tombol titik tiga / panah",
        "Warna aksen (DND aktif)"
    )

    val dark = PanelTheme(
        card = 0xF01C1C1E.toInt(), cardStroke = 0x22FFFFFF.toInt(),
        track = 0xFF3A3A3F.toInt(), fillTop = 0xFFF1F1F6.toInt(), fillBottom = 0xFFF1F1F6.toInt(),
        iconOnTrack = 0xFFD6D6DB.toInt(), iconOnFill = 0xFF1B1B1D.toInt(),
        dots = 0xFFE0E0E5.toInt(), accent = 0xFF3E91FF.toInt(), glass = false
    )

    val white = PanelTheme(
        card = 0xF8F4F4F8.toInt(), cardStroke = 0x1F000000.toInt(),
        track = 0xFFDCDCE2.toInt(), fillTop = 0xFF2A2A2E.toInt(), fillBottom = 0xFF2A2A2E.toInt(),
        iconOnTrack = 0xFF5C5C63.toInt(), iconOnFill = 0xFFFFFFFF.toInt(),
        dots = 0xFF3A3A3F.toInt(), accent = 0xFF2F7DF0.toInt(), glass = false
    )

    val glass = PanelTheme(
        card = 0x70161A26.toInt(), cardStroke = 0x00000000,
        track = 0x38FFFFFF.toInt(), fillTop = 0xF2FFFFFF.toInt(), fillBottom = 0xB8FFFFFF.toInt(),
        iconOnTrack = 0xEBFFFFFF.toInt(), iconOnFill = 0xFF1B1D24.toInt(),
        dots = 0xF0FFFFFF.toInt(), accent = 0xFF5AA9FF.toInt(), glass = true
    )

    private val colorOs = PanelTheme(
        card = 0xE8F5F5F7.toInt(), cardStroke = 0x16000000.toInt(),
        track = 0xFFDCDCE1.toInt(), fillTop = 0xFF3DDC84.toInt(), fillBottom = 0xFF1FBF6E.toInt(),
        iconOnTrack = 0xFF707078.toInt(), iconOnFill = 0xFFFFFFFF.toInt(),
        dots = 0xFF45454C.toInt(), accent = 0xFF1FBF6E.toInt(), glass = false
    )

    private val ios = PanelTheme(
        card = 0x00000000, cardStroke = 0x00000000,
        track = 0x66262630.toInt(), fillTop = 0xFFFFFFFF.toInt(), fillBottom = 0xFFEAEAF0.toInt(),
        iconOnTrack = 0xE6FFFFFF.toInt(), iconOnFill = 0xFF2A2A30.toInt(),
        dots = 0xFFFFFFFF.toInt(), accent = 0xFF5E5CE6.toInt(), glass = true
    )

    private val hyperOs = PanelTheme(
        card = 0xDD17171A.toInt(), cardStroke = 0x1AFFFFFF.toInt(),
        track = 0xFF2E2E33.toInt(), fillTop = 0xFFFFFFFF.toInt(), fillBottom = 0xFFFFFFFF.toInt(),
        iconOnTrack = 0xFFEDEDF0.toInt(), iconOnFill = 0xFF17171A.toInt(),
        dots = 0xFFEDEDF0.toInt(), accent = 0xFF3482FF.toInt(), glass = false
    )

    /** Warna asli tiap style. */
    fun nativeFor(style: Int): PanelTheme = when (style) { 1 -> colorOs; 2 -> ios; 3 -> hyperOs; else -> dark }

    fun colors(t: PanelTheme) = intArrayOf(
        t.card, t.cardStroke, t.track, t.fillTop, t.fillBottom, t.iconOnTrack, t.iconOnFill, t.dots, t.accent
    )

    fun fromColors(c: IntArray, glass: Boolean) =
        PanelTheme(c[0], c[1], c[2], c[3], c[4], c[5], c[6], c[7], c[8], glass)

    fun resolve(p: Prefs): PanelTheme = when (p.theme) {
        0 -> nativeFor(p.style)
        1 -> dark
        2 -> white
        3 -> glass
        else -> fromColors(IntArray(9) { p.customColor(it) }, p.customGlass)
    }
}
