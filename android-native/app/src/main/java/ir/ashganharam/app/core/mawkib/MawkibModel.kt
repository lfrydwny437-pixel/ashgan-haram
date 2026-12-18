package ir.ashganharam.app.core.mawkib

import ir.ashganharam.app.core.i18n.tr

/** Services a mawkib can offer (ids are stable on the wire; labels are Persian). */
object MawkibServices {
    val all: List<Pair<String, String>> get() = listOf(
        "food" to tr("غذا", "طعام", "Food"), "tea" to tr("چای و نوشیدنی", "شاي ومشروبات", "Tea and drinks"), "water" to tr("آب", "ماء", "Water"), "rest" to tr("استراحت", "استراحة", "Rest"), "sleep" to tr("اسکان شبانه", "مبيت ليلي", "Overnight stay"),
        "medical" to tr("کمک‌های اولیه / پزشکی", "إسعافات أولية / طبية", "First aid / medical"), "charging" to tr("شارژ موبایل", "شحن الهاتف", "Phone charging"), "wc" to tr("سرویس بهداشتی و وضو", "دورات مياه ووضوء", "Toilets and wudu"),
        "shower" to tr("حمام", "حمّام", "Showers"), "laundry" to tr("شست‌وشوی لباس", "غسيل الملابس", "Laundry"), "massage" to tr("ماساژ و رفع خستگی", "تدليك وإزالة التعب", "Massage and rest for tired feet"), "lost" to tr("گمشدگان", "المفقودون", "Lost and found"),
        "women" to tr("بخش بانوان", "قسم النساء", "Women's section"), "children" to tr("مناسب کودکان", "مناسب للأطفال", "Child-friendly"), "accessibility" to tr("مناسب سالمندان/ویلچر", "مناسب لكبار السن/الكراسي المتحركة", "Elderly / wheelchair friendly"),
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
