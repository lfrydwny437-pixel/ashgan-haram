package ir.ashganharam.app.core.mawkib

/** Services a mawkib can offer (ids are stable on the wire; labels are Persian). */
object MawkibServices {
    val all: List<Pair<String, String>> = listOf(
        "food" to "غذا", "tea" to "چای و نوشیدنی", "water" to "آب", "rest" to "استراحت", "sleep" to "اسکان شبانه",
        "medical" to "کمک‌های اولیه / پزشکی", "charging" to "شارژ موبایل", "wc" to "سرویس بهداشتی و وضو",
        "shower" to "حمام", "laundry" to "شست‌وشوی لباس", "massage" to "ماساژ و رفع خستگی", "lost" to "گمشدگان",
        "women" to "بخش بانوان", "children" to "مناسب کودکان", "accessibility" to "مناسب سالمندان/ویلچر",
    )
    fun label(id: String) = all.firstOrNull { it.first == id }?.second ?: id
}

/**
 * Merge rule for mawkib records arriving over the mesh. A record is owned by the key that signed its
 * first version; only that key can update or delete it, and only a strictly newer version is accepted.
 * A deletion is kept as a tombstone so an older copy relayed later cannot bring it back.
 */
object MawkibMerge {
    enum class Decision { INSERT, UPDATE, IGNORE_OLD, REJECT_NOT_OWNER }

    fun decide(existingOwner: String?, existingUpdatedMs: Long?, incomingSigner: String, incomingUpdatedMs: Long): Decision = when {
        existingOwner == null -> Decision.INSERT
        existingOwner != incomingSigner -> Decision.REJECT_NOT_OWNER
        existingUpdatedMs != null && incomingUpdatedMs <= existingUpdatedMs -> Decision.IGNORE_OLD
        else -> Decision.UPDATE
    }

    fun validName(name: String) = name.trim().length in 2..80
}
