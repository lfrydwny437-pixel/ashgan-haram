package ir.ashganharam.app.core

/** Keys and defaults of the boolean settings (AppSettings.flag). */
object Keys {
    const val NOTIF_SOS = "notif_sos"                 // default true
    const val NOTIF_CARAVAN = "notif_caravan"         // default true
    const val NOTIF_MAWKIB = "notif_mawkib"           // default false
    const val NOTIF_SOUND = "notif_sound"             // default true
    const val NOTIF_VIBRATE = "notif_vibrate"         // default true
    const val SHARE_NAME = "privacy_share_name"       // default true
    const val SHARE_PHOTO = "privacy_share_photo"     // default true
    const val SOS_LOCATION = "privacy_sos_location"   // default true (pre-ticks "send my GPS" on the SOS form)
    const val BG_SERVICE = "bg_service"               // default true since v1.14 (owner: runs without user steps; user can turn it off)
    const val LAYER_CORRIDORS = "layer_corridors"     // default true
    const val CITY_CARD = "city_card"                 // default true (v1.16, roadmap §2.21)
    const val ROUTE_AVOID = "route_avoid"             // default true (v1.16, roadmap §2.17)
    const val LAYER_SERVICES = "layer_services"       // default true
    const val LAYER_MAWKIBS = "layer_mawkibs"         // default true
    const val THEME_AMOLED = "theme_amoled"           // default false
    const val DIAGNOSTICS = "diagnostics_unlocked"    // default false
    const val PERF_OVERLAY = "perf_overlay"           // default false
    const val CARAVAN_AUTO_LOCATION = "caravan_share_location_on_sos" // default true
    const val LOW_POWER_MESH = "mesh_low_power"           // default false (user switch)
    const val LOW_POWER_AUTO = "mesh_low_power_auto"      // default true (automatic below 20 % battery)
    const val NOTIF_DM = "notif_private"                  // default true
    const val NOTIF_LOSTFOUND = "notif_lostfound"         // default false
    const val FALL_DETECT = "safety_fall_detect"         // default false (v1.7)
    const val POWER_SOS = "safety_power_sos"             // default false (v1.7)
    const val TRACK_RECORD = "walk_track_record"         // default false (v1.8)
    const val STEP_COUNT = "walk_step_count"             // default false (v1.8)
    const val SEPARATION_ALERT = "walk_separation_alert" // default false (v1.8)
    const val FINDABLE = "walk_findable_radar"           // default false (v1.8)
    const val WATER_REMINDER = "health_water_reminder"   // default false (v1.9)
    const val SURVIVAL_MODE = "app_survival_mode"        // default false (v1.9)
    const val SHRINE_SILENT = "shrine_auto_silent"       // default false (v1.10)
    const val MEDIC_ROLE = "rescue_medic_role"           // default false (v1.11)
    const val CROWD_SHARE = "rescue_crowd_share"         // default false (v1.11)
    const val FATIGUE_ALERT = "rescue_fatigue_alert"     // default false (v1.11)
    const val BORDER_WATCH = "pilgrim_border_watch"      // default false (v1.13, N3)
    const val PERSIST_ONBOARDED = "bg_persist_onboarded"  // default false (v1.13: one-time background-persistence flow shown)
    const val RELAY_STATION = "mesh_relay_station"        // default false (relay-station mode, v1.6)
}
