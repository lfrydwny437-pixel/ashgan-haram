package ir.ashganharam.app.core

import ir.ashganharam.app.R

/**
 * Plain emoji → Fluent 3D icon. The app never draws system emoji any more: text built in this version carries
 * no emoji, and messages or notifications from older versions that start with one are shown with the 3D icon
 * instead (the emoji itself is removed from the visible text).
 */
object Emoji3D {
    private val map: Map<String, Int> = linkedMapOf(
        "📍" to R.drawable.ic3d_round_pushpin, "📷" to R.drawable.ic3d_camera, "🎤" to R.drawable.ic3d_microphone,
        "🆘" to R.drawable.ic3d_sos_button, "🔒" to R.drawable.ic3d_locked, "✅" to R.drawable.ic3d_check_mark_button,
        "🔎" to R.drawable.ic3d_magnifying_glass, "🔍" to R.drawable.ic3d_magnifying_glass, "🤲" to R.drawable.ic3d_open_hands,
        "⛺" to R.drawable.ic3d_tent, "🗓" to R.drawable.ic3d_spiral_calendar, "📊" to R.drawable.ic3d_bar_chart,
        "🕌" to R.drawable.ic3d_mosque, "🛏" to R.drawable.ic3d_bed, "🚶" to R.drawable.ic3d_person_walking,
        "🧾" to R.drawable.ic3d_receipt, "👋" to R.drawable.ic3d_waving_hand, "🧭" to R.drawable.ic3d_compass,
        "🩺" to R.drawable.ic3d_stethoscope, "🍞" to R.drawable.ic3d_bread, "🚨" to R.drawable.ic3d_police_car_light,
        "💵" to R.drawable.ic3d_banknote, "❄" to R.drawable.ic3d_snowflake, "🔥" to R.drawable.ic3d_fire,
        "⚠" to R.drawable.ic3d_warning, "💡" to R.drawable.ic3d_light_bulb, "🕋" to R.drawable.ic3d_kaaba,
        "👨‍👩‍👧" to R.drawable.ic3d_people_hugging, "❌" to R.drawable.ic3d_cross_mark, "⭐" to R.drawable.ic3d_star,
    )

    private val pictographic = Regex("[\\x{1F000}-\\x{1FAFF}\\x{2600}-\\x{26FF}\\x{2705}\\x{2714}\\x{2716}\\x{2728}\\x{2744}\\x{274C}\\x{2753}-\\x{2757}\\x{2764}\\x{2B50}\\x{2B55}\\x{23F0}-\\x{23FA}\\x{FE0F}\\x{200D}]")

    /** Icon for a leading emoji (if any) and the text without it. */
    fun split(text: String): Pair<Int?, String> {
        val t = text.trimStart()
        for ((e, res) in map) if (t.startsWith(e)) return res to strip(t.removePrefix(e)).trimStart()
        return null to text
    }

    /** Removes every pictographic emoji (and variation selectors / joiners) from [text]. */
    fun strip(text: String): String = pictographic.replace(text, "").replace(Regex("  +"), " ")

    fun hasEmoji(text: String): Boolean = pictographic.containsMatchIn(text)
}
