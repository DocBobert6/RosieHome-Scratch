package com.rosie.home.model

/**
 * S4.4 — the Rosie icon-mapping table (plan §3 S5b).
 *
 * Robert's rule: system default icons EXCEPT the locked custom
 * shapeless ones. The table maps an app (by its launcher label) to a
 * custom Rosie drawable resource. It is EMPTY today: no custom Rosie
 * icon artwork exists in the app (the only drawables are the Phone
 * handset glyph and the launcher icon foreground), and S5b owns the
 * artwork. So today every app shows its SYSTEM icon — the lookup in
 * AppModel.loadIcons runs for every app and falls through to the
 * system icon, so the table is wired, not dead code.
 *
 * LOCKED_16 is the plan's locked icon set (16, not 15 — the "15" in
 * Robert's message is the pre-additions count; the plan's locked set
 * is these 16). When S5b artwork lands, entries are added here as
 * `"Label" to R.drawable.rosie_ic_<name>`; nothing else changes.
 */
object RosieIconMap {
    /** The locked custom-icon set (plan §3 S5b). */
    val LOCKED_16: List<String> = listOf(
        "Phone",
        "Messages",
        "Mail",
        "Internet",
        "Camera",
        "Settings",
        "People",
        "Calendar",
        "Clock",
        "Notes",
        "Photos",
        "Calculator",
        "Files",
        "Weather",
        "Maps",
        "Recorder",
    )

    /**
     * Label -> custom Rosie drawable resource. EMPTY in S4.4
     * (S5b owns the artwork). A label absent from this map shows its
     * system icon.
     */
    val customIcons: Map<String, Int> = emptyMap()

    /** Custom Rosie drawable for this app label, or null (system icon). */
    fun customIconResFor(label: String): Int? = customIcons[label]
}
