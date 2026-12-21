package ir.ashganharam.app.core.pilgrim

import org.json.JSONObject

/**
 * Pilgrim problems N14, N16, N17, N18 (v1.19). Pure rules, unit-tested (V119Test).
 */

/**
 * N18 driver fatigue. Driving = GPS speed ≥ 30 km/h. A pause of at least [BREAK_MS] (speed below 30 the whole time)
 * counts as a rest and starts the count again. Source of the 2 h / 15 min rule: Ilam road police chief at Mehran,
 * Tasnim, 13 Mordad 1405 — https://www.tasnimnews.ir/fa/news/1405/05/13/3663923/
 */
object DriveFatigue {
    const val SPEED_KMH = 30.0
    const val LIMIT_MS = 2L * 60 * 60 * 1000
    const val BREAK_MS = 15L * 60 * 1000
    const val REPEAT_MS = 30L * 60 * 1000
    const val SOURCE = "https://www.tasnimnews.ir/fa/news/1405/05/13/3663923/"
    data class State(val drivingSince: Long? = null, val slowSince: Long? = null, val lastAlert: Long? = null)
    data class Out(val state: State, val alert: Boolean)

    fun step(s: State, now: Long, speedKmh: Double): Out {
        var st = s
        if (speedKmh >= SPEED_KMH) {
            st = st.copy(drivingSince = st.drivingSince ?: now, slowSince = null)
        } else {
            val slow = st.slowSince ?: now
            st = st.copy(slowSince = slow)
            if (now - slow >= BREAK_MS) st = State()          // rested: start over
        }
        val since = st.drivingSince ?: return Out(st, false)
        val due = now - since >= LIMIT_MS && (st.lastAlert == null || now - st.lastAlert!! >= REPEAT_MS) && speedKmh >= SPEED_KMH
        return Out(if (due) st.copy(lastAlert = now) else st, due)
    }
    fun drivingMinutes(s: State, now: Long) = s.drivingSince?.let { ((now - it) / 60_000L).toInt() } ?: 0
}

/**
 * N17 parked car in a border city. Fee cap per started 24 h: 60,000 toman (Arbaeen HQ notice 7, 1405,
 * https://www.mizanonline.ir/fa/news/4910076/); editable because it changes every year.
 */
object ParkingFee {
    const val DEFAULT_CAP_TOMAN = 60_000
    const val SOURCE = "https://www.mizanonline.ir/fa/news/4910076/"
    fun days(parkedAt: Long, now: Long): Int = if (now <= parkedAt) 1 else (((now - parkedAt) + 86_400_000L - 1) / 86_400_000L).toInt().coerceAtLeast(1)
    fun maxLegal(parkedAt: Long, now: Long, capPerDay: Int) = days(parkedAt, now).toLong() * capPerDay.coerceAtLeast(0)
    fun overcharged(asked: Long, parkedAt: Long, now: Long, capPerDay: Int) = asked > maxLegal(parkedAt, now, capPerDay)
}

/** N16 luggage tag: the QR holds only the owner's public mesh key and an optional first name — never a phone number unless asked. */
object BagTag {
    const val PREFIX = "ashgan:bag:"
    data class Tag(val key: String, val name: String, val phone: String?)
    fun encode(key: String, name: String, phone: String?) = PREFIX + JSONObject().put("k", key).put("n", name.take(30)).apply { if (!phone.isNullOrBlank()) put("p", phone.filter { it.isDigit() || it == '+' }.take(16)) }.toString()
    fun parse(raw: String): Tag? {
        val t = raw.trim(); if (!t.startsWith(PREFIX)) return null
        val o = runCatching { JSONObject(t.removePrefix(PREFIX)) }.getOrNull() ?: return null
        val k = o.optString("k"); if (k.length !in 40..200 || !k.matches(Regex("^[A-Za-z0-9_-]+$"))) return null
        return Tag(k, o.optString("n").replace(Regex("\\p{Cntrl}"), "").take(30), o.optString("p").takeIf { it.matches(Regex("^\\+?[0-9]{6,15}$")) })
    }
    fun finderMessage(lat: Double?, lon: Double?, plus: String?, note: String) = buildString {
        append("وسیلهٔ شما (کوله/چمدان با برچسب عاشقان حرم) پیش من است.")
        if (note.isNotBlank()) append(" ").append(note.trim().take(200))
        if (plus != null) append(" کد مکان: ").append(plus)
        if (lat != null && lon != null) append(" geo:").append(String.format(java.util.Locale.US, "%.5f,%.5f", lat, lon))
    }
}

/** N14 «my caravan» dossier and the «I've been abandoned» steps (no offline licence check: no public list exists). */
object Abandoned {
    fun familyMessage(caravan: String, office: String, hotel: String) = buildString {
        append("سلام. کاروان")
        if (caravan.isNotBlank()) append(" «").append(caravan.trim()).append("»")
        append(" ما را در عراق رها کرده است. حالم خوب است و دارم با ۱۲۸ و کنسولگری تماس می‌گیرم.")
        if (office.isNotBlank()) append(" دفتر/مجوز کاروان: ").append(office.trim()).append(".")
        if (hotel.isNotBlank()) append(" جای فعلی: ").append(hotel.trim()).append(".")
        append(" لطفاً پیگیری کنید.")
    }
    fun arabicCard(hotelAr: String, area: String) = buildString {
        append("أرجو إيصالي إلى هذا العنوان: ").append(hotelAr.trim())
        if (area.isNotBlank()) append(" — ").append(area.trim())
        append(". شكرًا جزيلًا.")
    }
}
