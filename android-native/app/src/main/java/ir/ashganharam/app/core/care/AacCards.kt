package ir.ashganharam.app.core.care

import ir.ashganharam.app.R
import ir.ashganharam.app.core.care.Aac.Card
import ir.ashganharam.app.core.care.Aac.Group

/**
 * N9: the 48 cards of the picture board (Fluent 3D icons, MIT). Arabic is plain Modern Standard / Iraqi-friendly
 * wording that a pharmacist or mawkib servant understands; it is shown large and read aloud only when the phone
 * has an Arabic voice (no Persian TTS is faked).
 */
object AacCards {
    val all: List<Card> = listOf(
        // Pain & body
        Card("headache", Group.PAIN, R.drawable.ic3d_face_with_head_bandage, "سرم درد می‌کند", "عندي صداع", "I have a headache"),
        Card("stomach", Group.PAIN, R.drawable.ic3d_nauseated_face, "دلم درد می‌کند / حالت تهوع دارم", "بطني يوجعني / عندي غثيان", "Stomach ache / nausea"),
        Card("vomit", Group.PAIN, R.drawable.ic3d_face_vomiting, "استفراغ می‌کنم", "أتقيأ", "I am vomiting"),
        Card("fever", Group.PAIN, R.drawable.ic3d_face_with_thermometer, "تب دارم", "عندي حمى", "I have a fever"),
        Card("dizzy", Group.PAIN, R.drawable.ic3d_face_with_spiral_eyes, "سرم گیج می‌رود", "أشعر بدوخة", "I feel dizzy"),
        Card("heat", Group.PAIN, R.drawable.ic3d_hot_face, "گرما زده‌ام", "أصابتني ضربة حر", "Heat is hurting me"),
        Card("cold", Group.PAIN, R.drawable.ic3d_cold_face, "سردم است", "أشعر بالبرد", "I feel cold"),
        Card("foot", Group.PAIN, R.drawable.ic3d_foot, "پایم تاول زده / درد می‌کند", "قدمي فيها بثور / تؤلمني", "My foot hurts / blisters"),
        Card("leg", Group.PAIN, R.drawable.ic3d_leg, "پایم درد می‌کند", "رجلي تؤلمني", "My leg hurts"),
        Card("tooth", Group.PAIN, R.drawable.ic3d_tooth, "دندانم درد می‌کند", "سني يؤلمني", "Toothache"),
        Card("eye", Group.PAIN, R.drawable.ic3d_eye, "چشمم درد می‌کند", "عيني تؤلمني", "My eye hurts"),
        Card("chest", Group.PAIN, R.drawable.ic3d_anatomical_heart, "قفسهٔ سینه‌ام درد می‌کند", "عندي ألم في الصدر", "Chest pain"),
        Card("breath", Group.PAIN, R.drawable.ic3d_lungs, "نفسم تنگ است", "عندي ضيق في التنفس", "I can't breathe well"),
        // Water & food
        Card("water", Group.FOOD, R.drawable.ic3d_droplet, "آب می‌خواهم", "أريد ماء", "I need water"),
        Card("bottled", Group.FOOD, R.drawable.ic3d_potable_water, "فقط آب بسته‌بندی", "ماء معبأ فقط من فضلك", "Bottled water only"),
        Card("cold_drink", Group.FOOD, R.drawable.ic3d_cup_with_straw, "نوشیدنی خنک", "مشروب بارد", "A cold drink"),
        Card("tea", Group.FOOD, R.drawable.ic3d_teacup_without_handle, "چای", "شاي", "Tea"),
        Card("hungry", Group.FOOD, R.drawable.ic3d_fork_and_knife_with_plate, "گرسنه‌ام", "أنا جائع", "I am hungry"),
        Card("bread", Group.FOOD, R.drawable.ic3d_bread, "نان", "خبز", "Bread"),
        Card("rice", Group.FOOD, R.drawable.ic3d_cooked_rice, "برنج / غذای ساده", "تمّن (أرز) / أكل بسيط", "Rice / plain food"),
        Card("fruit", Group.FOOD, R.drawable.ic3d_red_apple, "میوه", "فاكهة", "Fruit"),
        Card("baby_milk", Group.FOOD, R.drawable.ic3d_baby_bottle, "شیر برای بچه", "حليب للطفل", "Milk for the baby"),
        // Toilet & ablution
        Card("toilet", Group.TOILET, R.drawable.ic3d_toilet, "سرویس بهداشتی کجاست؟", "وين الحمّام؟", "Where is the toilet?"),
        Card("women_wc", Group.TOILET, R.drawable.ic3d_womens_room, "سرویس بانوان", "حمّام النساء", "Women's toilet"),
        Card("men_wc", Group.TOILET, R.drawable.ic3d_mens_room, "سرویس آقایان", "حمّام الرجال", "Men's toilet"),
        Card("wudu", Group.TOILET, R.drawable.ic3d_water_wave, "جای وضو کجاست؟", "وين مكان الوضوء؟", "Where can I do wudu?"),
        Card("shower", Group.TOILET, R.drawable.ic3d_shower, "حمام (دوش) می‌خواهم", "أريد أن أستحم", "I need a shower"),
        Card("soap", Group.TOILET, R.drawable.ic3d_soap, "صابون", "صابون", "Soap"),
        Card("tissue", Group.TOILET, R.drawable.ic3d_roll_of_paper, "دستمال", "مناديل", "Tissues"),
        // Lost
        Card("lost", Group.LOST, R.drawable.ic3d_magnifying_glass, "گم شده‌ام", "أنا تائه", "I am lost"),
        Card("lost_child", Group.LOST, R.drawable.ic3d_child, "بچه‌ام گم شده", "ضاع طفلي", "My child is lost"),
        Card("group", Group.LOST, R.drawable.ic3d_busts_in_silhouette, "از کاروانم جدا شده‌ام", "انفصلت عن قافلتي", "I lost my group"),
        Card("where", Group.LOST, R.drawable.ic3d_round_pushpin, "اینجا کجاست؟", "وين هذا المكان؟", "Where is this place?"),
        Card("hotel", Group.LOST, R.drawable.ic3d_hotel, "مرا به هتل/موکبم برسانید", "وصّلني لفندقي/موكبي", "Take me to my hotel/mawkib"),
        Card("shrine", Group.LOST, R.drawable.ic3d_mosque, "حرم کدام طرف است؟", "وين الحرم؟", "Which way is the shrine?"),
        Card("bus", Group.LOST, R.drawable.ic3d_bus, "ماشین/اتوبوس به مرز", "سيارة/باص إلى الحدود", "Transport to the border"),
        Card("call", Group.LOST, R.drawable.ic3d_telephone_receiver, "لطفاً به این شماره زنگ بزنید", "رجاءً اتصل بهذا الرقم", "Please call this number"),
        Card("id_card", Group.LOST, R.drawable.ic3d_identification_card, "کارت شناسایی‌ام را ببینید", "شوف بطاقتي", "Look at my ID card"),
        // Medicine
        Card("my_medicine", Group.MEDICINE, R.drawable.ic3d_pill, "داروی خودم را لازم دارم", "أحتاج دوائي", "I need my medicine"),
        Card("doctor", Group.MEDICINE, R.drawable.ic3d_stethoscope, "دکتر لازم دارم", "أحتاج طبيب", "I need a doctor"),
        Card("woman_doctor", Group.MEDICINE, R.drawable.ic3d_female_sign, "پزشک یا پرستار زن می‌خواهم", "أريد طبيبة أو ممرضة", "I need a female doctor/nurse"),
        Card("injection", Group.MEDICINE, R.drawable.ic3d_syringe, "انسولین / آمپول", "أنسولين / إبرة", "Insulin / injection"),
        Card("bandage", Group.MEDICINE, R.drawable.ic3d_adhesive_bandage, "چسب زخم / پانسمان", "لاصق جروح / ضماد", "Plaster / dressing"),
        Card("clinic", Group.MEDICINE, R.drawable.ic3d_hospital, "درمانگاه کجاست؟", "وين المستوصف؟", "Where is the clinic?"),
        Card("ambulance", Group.MEDICINE, R.drawable.ic3d_ambulance, "آمبولانس!", "إسعاف!", "Ambulance!"),
        // Help
        Card("help", Group.HELP, R.drawable.ic3d_sos_button, "کمک کنید!", "ساعدوني!", "Help me!"),
        Card("wheelchair", Group.HELP, R.drawable.ic3d_manual_wheelchair, "ویلچر لازم دارم", "أحتاج كرسي متحرك", "I need a wheelchair"),
        Card("rest", Group.HELP, R.drawable.ic3d_bed, "جای استراحت", "مكان للراحة", "A place to rest"),
        Card("charge", Group.HELP, R.drawable.ic3d_electric_plug, "شارژ گوشی", "شحن الموبايل", "Phone charging"),
        Card("deaf", Group.HELP, R.drawable.ic3d_ear_with_hearing_aid, "نمی‌شنوم؛ لطفاً بنویسید", "لا أسمع؛ اكتب لي رجاءً", "I can't hear; please write"),
        Card("police", Group.HELP, R.drawable.ic3d_police_officer, "پلیس", "شرطة", "Police"),
        Card("thanks", Group.HELP, R.drawable.ic3d_folded_hands, "خدا خیرتان بدهد، ممنون", "الله يجزيك خير، شكرًا", "Thank you, God bless you"),
    )
    fun of(g: Group) = all.filter { it.group == g }
    fun groupIcon(g: Group) = when (g) {
        Group.PAIN -> R.drawable.ic3d_face_with_head_bandage
        Group.FOOD -> R.drawable.ic3d_droplet
        Group.TOILET -> R.drawable.ic3d_restroom
        Group.LOST -> R.drawable.ic3d_magnifying_glass
        Group.MEDICINE -> R.drawable.ic3d_pill
        Group.HELP -> R.drawable.ic3d_sos_button
    }
}
