package ir.ashganharam.app.core.phrases

import ir.ashganharam.app.core.lostfound.LostFound

/**
 * Useful Arabic phrases for pilgrims, fully offline. Arabic is everyday Iraqi-friendly Arabic that any Iraqi
 * understands (mostly standard, with common Iraqi words noted). Pronunciation is written twice: in Persian letters
 * (for Persian speakers) and in Latin letters (for English speakers). No audio.
 */
object Phrases {
    enum class Category(val id: String) { GREETINGS("greet"), DIRECTIONS("dir"), MEDICAL("med"), FOOD("food"), MAWKIB("mawkib"), EMERGENCY("sos"), MONEY("money") }

    data class Phrase(
        val cat: Category,
        val fa: String,           // meaning in Persian
        val en: String,           // meaning in English
        val ar: String,           // what to say / show (Arabic)
        val faPron: String,       // pronunciation in Persian letters
        val latin: String,        // pronunciation in Latin letters
        val note: String = "",    // optional Persian note
    )

    private val G = Category.GREETINGS; private val D = Category.DIRECTIONS; private val M = Category.MEDICAL
    private val F = Category.FOOD; private val W = Category.MAWKIB; private val E = Category.EMERGENCY; private val P = Category.MONEY

    val all: List<Phrase> = listOf(
        // ---- greetings & basics
        Phrase(G, "سلام علیکم", "Peace be upon you (hello)", "السَّلامُ عَلَيْكُم", "اَلسّلامُ عَلَیکُم", "as-salāmu ʿalaykum"),
        Phrase(G, "خدا قوت / خسته نباشید", "God give you strength (to a servant/worker)", "الله يِنطيك العافية", "اَلله یِنطیک العافیه", "allah yinṭīk al-ʿāfiya", "در عراق بسیار رایج است"),
        Phrase(G, "ممنون، خدا خیرت بدهد", "Thank you, God reward you", "شُكراً، الله يِجزيك خير", "شُکراً، اَلله یِجزیک خیر", "shukran, allah yijzīk khēr"),
        Phrase(G, "زیارت قبول", "May your pilgrimage be accepted", "زِيارة مَقبولة", "زیاره مَقبوله", "ziyāra maqbūla"),
        Phrase(G, "التماس دعا", "Please pray for me", "اُدعُ لَنا", "اُدعُ لَنا", "udʿu lanā"),
        Phrase(G, "بله / نه", "Yes / No", "نَعَم (إي) / لا", "نَعَم (ای) / لا", "naʿam (ī) / lā", "«ای» در لهجهٔ عراقی یعنی بله"),
        Phrase(G, "عربی بلد نیستم، فارسی حرف می‌زنم", "I don't speak Arabic, I speak Persian", "ما أعرف عَرَبي، أحچي فارسي", "ما اَعرف عَرَبی، اَحچی فارسی", "mā aʿruf ʿarabi, aḥchi fārsi"),
        Phrase(G, "لطفاً آهسته‌تر صحبت کنید", "Please speak slowly", "رَجاءً، تكَلَّم شوَيّة شوَيّة", "رَجاءً، تکَلَّم شوَیّه شوَیّه", "rajāʾan, takallam shwayya shwayya"),
        Phrase(G, "ببخشید", "Excuse me / sorry", "عَفواً / بِلا زَحمة", "عَفواً / بِلا زَحمه", "ʿafwan / bilā zaḥma"),
        // ---- directions
        Phrase(D, "حرم امام حسین (ع) کجاست؟", "Where is the shrine of Imam Husayn?", "وين حَرَم الإمام الحُسين؟", "وین حَرَم الاِمام الحُسین؟", "wēn ḥaram al-imām al-ḥusayn?", "«وین» در عراق یعنی کجا"),
        Phrase(D, "حرم حضرت عباس (ع) کجاست؟", "Where is the shrine of Abbas?", "وين حَرَم أبو الفَضل العبّاس؟", "وین حَرَم اَبوالفَضل العبّاس؟", "wēn ḥaram abu l-faḍl al-ʿabbās?"),
        Phrase(D, "بین‌الحرمین از کدام طرف است؟", "Which way to Bayn al-Haramayn?", "بين الحَرَمين مِن يا صوب؟", "بین الحَرَمَین مِن یا صوب؟", "bayn al-ḥaramayn min yā ṣōb?"),
        Phrase(D, "عمود شمارهٔ ... کجاست؟", "Where is pole number ...?", "وين العَمود رَقَم ...؟", "وین العَمود رَقَم ...؟", "wēn al-ʿamūd raqam ...?", "در مسیر نجف–کربلا عمودها شماره دارند"),
        Phrase(D, "چقدر راه است؟", "How far is it?", "شگَد بَعيد؟", "شگَد بَعید؟", "shgad baʿīd?"),
        Phrase(D, "راست / چپ / مستقیم", "Right / left / straight on", "يَمين / يسار / گُبَل (عَدِل)", "یَمین / یسار / گُبَل (عَدِل)", "yamīn / yisār / gubal (ʿadil)"),
        Phrase(D, "من گم شده‌ام", "I am lost", "آني ضايِع", "آنی ضایِع", "āni ḍāyiʿ", "برای خانم‌ها: آني ضايعة (آنی ضایعه)"),
        Phrase(D, "ایستگاه ماشین به نجف/کربلا کجاست؟", "Where is the car station to Najaf/Karbala?", "وين الكَراج مال النَّجَف / كَربَلاء؟", "وین الکَراج مال النَّجَف / کَربَلاء؟", "wēn al-garāj māl an-najaf / karbalāʾ?", "«گراج» یعنی ترمینال ماشین"),
        Phrase(D, "سرویس بهداشتی کجاست؟", "Where is the toilet?", "وين الحَمّامات (المَرافِق)؟", "وین الحَمّامات (المَرافِق)؟", "wēn al-ḥammāmāt (al-marāfiq)?"),
        Phrase(D, "مرا به این آدرس ببرید", "Take me to this address", "وَدّيني لهَذا العُنوان", "وَدّینی لهَذا العُنوان", "waddīni l-hādha l-ʿunwān"),
        // ---- medical
        Phrase(M, "به دکتر نیاز دارم", "I need a doctor", "أحتاج طَبيب", "اَحتاج طَبیب", "aḥtāj ṭabīb"),
        Phrase(M, "نزدیک‌ترین درمانگاه/موکب پزشکی کجاست؟", "Where is the nearest clinic / medical tent?", "وين أقرَب مُستَوصَف (مَفرَزة طِبّية)؟", "وین اَقرَب مُستَوصَف (مَفرَزه طِبّیه)؟", "wēn aqrab mustawṣaf (mafraza ṭibbiyya)?", "«مفرزه طبیه» ایستگاه‌های پزشکی مسیر است"),
        Phrase(M, "پایم تاول زده / زخم شده", "My foot has blisters / is wounded", "رِجلي بيها جُروح (فقاعات)", "رِجلی بیها جُروح (فقاعات)", "rijli bīha jurūḥ (fuqāʿāt)"),
        Phrase(M, "سرم درد می‌کند / تب دارم", "I have a headache / a fever", "راسي يوجَعني / عِندي حُمّى (سخونة)", "راسی یوجَعنی / عِندی حُمّی (سخونه)", "rāsi yūjaʿni / ʿindi ḥummā (skhūna)"),
        Phrase(M, "گرمازده شده", "He/she has heatstroke", "عِندَه ضَربة شَمس", "عِندَه ضَربه شَمس", "ʿinda ḍarbat shams"),
        Phrase(M, "دیابت / فشار خون دارم", "I have diabetes / high blood pressure", "عِندي سُكَّر / ضَغط", "عِندی سُکَّر / ضَغط", "ʿindi sukkar / ḍaghṭ"),
        Phrase(M, "به ... حساسیت دارم", "I am allergic to ...", "عِندي حَساسِيّة مِن ...", "عِندی حَساسیّه مِن ...", "ʿindi ḥasāsiyya min ..."),
        Phrase(M, "داروخانه کجاست؟", "Where is a pharmacy?", "وين الصَّيدَلِيّة؟", "وین الصَّیدَلیّه؟", "wēn aṣ-ṣaydaliyya?"),
        // ---- food & water
        Phrase(F, "آب لطفاً", "Water, please", "ماي، رَجاءً", "مای، رَجاءً", "māy, rajāʾan", "«مای» = آب در لهجهٔ عراقی"),
        Phrase(F, "این آب آشامیدنی است؟", "Is this water drinkable?", "هَذا الماي صالِح لِلشُّرب؟", "هَذا المای صالِح لِلشُّرب؟", "hādha l-māy ṣāliḥ lish-shurb?"),
        Phrase(F, "غذا کِی آماده است؟", "When is the food ready?", "شوَكِت يِخلَص الأكِل؟", "شوَکِت یِخلَص الاَکِل؟", "shwakit yikhlaṣ al-akil?"),
        Phrase(F, "گیاه‌خوارم / گوشت نمی‌خورم", "I am vegetarian / I don't eat meat", "ما آكُل لَحَم", "ما آکُل لَحَم", "mā ākul laḥam"),
        Phrase(F, "چای / نان / خرما", "Tea / bread / dates", "چاي / خُبُز / تَمُر", "چای / خُبُز / تَمُر", "chāy / khubuz / tamur"),
        Phrase(F, "کافی است، ممنون", "That's enough, thank you", "بَس، شُكراً", "بَس، شُکراً", "bass, shukran"),
        // ---- mawkib & lodging
        Phrase(W, "جای خواب هست؟", "Is there a place to sleep?", "أكو مَكان لِلنّوم؟", "اَکو مَکان لِلنّوم؟", "aku makān lin-nōm?", "«اکو» = هست، «ماکو» = نیست"),
        Phrase(W, "برای چند نفر جا دارید؟", "Do you have room for ... people?", "عِدكُم مَكان لـ ... أشخاص؟", "عِدکُم مَکان لـ ... اَشخاص؟", "ʿidkum makān l- ... ashkhāṣ?"),
        Phrase(W, "جای خانم‌ها کجاست؟", "Where is the women's section?", "وين مَكان النِّساء (العَوائِل)؟", "وین مَکان النِّساء (العَوائِل)؟", "wēn makān an-nisāʾ (al-ʿawāʾil)?"),
        Phrase(W, "می‌توانم گوشی‌ام را شارژ کنم؟", "Can I charge my phone?", "أگدَر أشحَن موبايلي؟", "اَگدَر اَشحَن موبایلی؟", "agdar ashḥan mobāyli?"),
        Phrase(W, "حمام (دوش) هست؟", "Is there a shower?", "أكو حَمّام لِلسِّباحة (دوش)؟", "اَکو حَمّام لِلسِّباحه (دوش)؟", "aku ḥammām lis-sibāḥa (dūsh)?"),
        Phrase(W, "صاحب موکب کیست؟", "Who runs this mawkib?", "مِنو صاحِب المَوكِب؟", "مِنو صاحِب المَوکِب؟", "minu ṣāḥib al-mawkib?", "«منو» = چه کسی"),
        Phrase(W, "کفش‌هایم را کجا بگذارم؟", "Where do I leave my shoes?", "وين أخَلّي حِذائي؟", "وین اَخَلّی حِذائی؟", "wēn akhalli ḥidhāʾi?"),
        // ---- emergency
        Phrase(E, "کمک!", "Help!", "ساعدوني!", "ساعِدونی!", "sāʿdūni!"),
        Phrase(E, "بچه‌ام گم شده", "My child is lost", "اِبني (بِنتي) ضايِع", "اِبنی (بِنتی) ضایِع", "ibni (binti) ḍāyiʿ"),
        Phrase(E, "کیف/گذرنامه‌ام گم شده", "I lost my bag / passport", "ضاعَت جُنطَتي / جَوازي", "ضاعَت جُنطَتی / جَوازی", "ḍāʿat junṭati / jawāzi"),
        Phrase(E, "پلیس کجاست؟", "Where are the police?", "وين الشُّرطة؟", "وین الشُّرطه؟", "wēn ash-shurṭa?"),
        Phrase(E, "آمبولانس خبر کنید", "Call an ambulance", "اِتَّصِل بالإسعاف", "اِتَّصِل بالاِسعاف", "ittaṣil bil-isʿāf", "اورژانس یکپارچهٔ عراق: ۹۱۱ (رایگان، شبانه‌روزی). شماره‌های قدیمی ۱۲۲ آمبولانس، ۱۰۴ پلیس و ۱۱۵ آتش‌نشانی هم به ۹۱۱ وصل می‌شوند."),
        Phrase(E, "کنسولگری ایران کجاست؟", "Where is the Iranian consulate?", "وين القُنصُلِيّة الإيرانيّة؟", "وین القُنصُلیّه الاِیرانیّه؟", "wēn al-qunṣuliyya al-īrāniyya?"),
        Phrase(E, "این شمارهٔ همراه من است", "This is my companion's number", "هَذا رَقَم مُرافِقي", "هَذا رَقَم مُرافِقی", "hādha raqam murāfiqi"),
        // ---- money & shopping
        Phrase(P, "این چند است؟", "How much is this?", "هَذا بيش؟ (شگَد سِعرَه؟)", "هَذا بیش؟ (شگَد سِعرَه؟)", "hādha bēsh? (shgad siʿra?)"),
        Phrase(P, "گران است، تخفیف بدهید", "It's expensive, give me a discount", "غالي، نَزِّل شوَيّة", "غالی، نَزِّل شوَیّه", "ghāli, nazzil shwayya"),
        Phrase(P, "صرافی کجاست؟", "Where is a money exchange?", "وين الصَّيرَفة؟", "وین الصَّیرَفه؟", "wēn aṣ-ṣayrafa?"),
        Phrase(P, "دلار/تومان را به دینار عوض می‌کنید؟", "Do you change dollars/tomans to dinars?", "تصَرِّف دولار / تومان بالدّينار؟", "تصَرِّف دولار / تومان بالدّینار؟", "tṣarrif dōlār / tūmān bid-dīnār?"),
        Phrase(P, "خُرد ندارم", "I don't have change", "ما عِندي خُردة", "ما عِندی خُردَه", "mā ʿindi khurda"),
    )

    fun of(cat: Category) = all.filter { it.cat == cat }

    /** Offline search across meaning (fa/en), Arabic and both pronunciations. */
    fun search(q: String): List<Phrase> {
        val n = LostFound.fold(q.trim()); if (n.isEmpty()) return all
        return all.filter { p -> listOf(p.fa, p.en, p.ar, p.faPron, p.latin).any { LostFound.fold(it).contains(n) } }
    }
}
