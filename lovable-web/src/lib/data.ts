import s1 from "@/assets/shrine-1.jpg";
import s2 from "@/assets/shrine-2.jpg";
import s3 from "@/assets/shrine-3.jpg";
import s4 from "@/assets/shrine-4.jpg";

export const gallery = [
  { id: "g1", src: s1, title: "حرم مطهر امام حسین (ع)", sub: "نمای شبانه صحن" },
  { id: "g2", src: s2, title: "بین‌الحرمین", sub: "میان دو حرم در شب" },
  { id: "g3", src: s3, title: "ایوان طلا", sub: "آینه‌کاری و کتیبه‌ها" },
  { id: "g4", src: s4, title: "گلدسته طلایی", sub: "غروب کربلا" },
];

export type Cat =
  | "food"
  | "water"
  | "rest"
  | "medical"
  | "pharmacy"
  | "toilet"
  | "charging"
  | "stay"
  | "lost"
  | "senior"
  | "shrine";
export const cats: { id: Cat; label: string; icon: string }[] = [
  { id: "food", label: "غذا", icon: "🍲" },
  { id: "water", label: "آب", icon: "💧" },
  { id: "rest", label: "استراحت", icon: "🛏️" },
  { id: "medical", label: "درمانی", icon: "🩺" },
  { id: "pharmacy", label: "داروخانه", icon: "💊" },
  { id: "toilet", label: "سرویس", icon: "🚻" },
  { id: "charging", label: "شارژ", icon: "🔋" },
  { id: "stay", label: "اسکان", icon: "🏨" },
  { id: "lost", label: "گمشدگان", icon: "🧭" },
  { id: "senior", label: "سالمندان", icon: "🧓" },
];
export const catOf = (c: Cat) =>
  cats.find((x) => x.id === c) ?? { id: "shrine", label: "حرم", icon: "🕌" };

export type Place = {
  id: string;
  name: string;
  cat: Cat;
  x: number;
  y: number;
  dist: string;
  hours: string;
  desc: string;
};
export const places: Place[] = [
  {
    id: "p0",
    name: "حرم امام حسین (ع)",
    cat: "shrine",
    x: 30,
    y: 45,
    dist: "۴۰۰ متر",
    hours: "شبانه‌روزی",
    desc: "حرم مطهر سیدالشهدا (ع)",
  },
  {
    id: "p00",
    name: "حرم حضرت عباس (ع)",
    cat: "shrine",
    x: 72,
    y: 45,
    dist: "۶۰۰ متر",
    hours: "شبانه‌روزی",
    desc: "حرم مطهر قمر بنی‌هاشم (ع)",
  },
  {
    id: "p1",
    name: "موکب خدام اصفهان",
    cat: "food",
    x: 50,
    y: 30,
    dist: "۲۰۰ متر",
    hours: "۶ تا ۲۴",
    desc: "غذای گرم و چای رایگان",
  },
  {
    id: "p2",
    name: "ایستگاه آب سرد ۳",
    cat: "water",
    x: 44,
    y: 60,
    dist: "۱۵۰ متر",
    hours: "شبانه‌روزی",
    desc: "آب آشامیدنی تصفیه‌شده",
  },
  {
    id: "p3",
    name: "موکب استراحت الزهرا",
    cat: "rest",
    x: 18,
    y: 70,
    dist: "۷۰۰ متر",
    hours: "شبانه‌روزی",
    desc: "جای خواب برای ۲۰۰ نفر",
  },
  {
    id: "p4",
    name: "درمانگاه هلال احمر",
    cat: "medical",
    x: 62,
    y: 72,
    dist: "۵۰۰ متر",
    hours: "شبانه‌روزی",
    desc: "پزشک عمومی و اورژانس سرپایی",
  },
  {
    id: "p5",
    name: "داروخانه شفا",
    cat: "pharmacy",
    x: 80,
    y: 25,
    dist: "۹۰۰ متر",
    hours: "۸ تا ۲۳",
    desc: "داروهای عمومی",
  },
  {
    id: "p6",
    name: "سرویس بهداشتی باب‌القبله",
    cat: "toilet",
    x: 25,
    y: 28,
    dist: "۳۰۰ متر",
    hours: "شبانه‌روزی",
    desc: "با بخش ویژه بانوان",
  },
  {
    id: "p7",
    name: "ایستگاه شارژ موبایل",
    cat: "charging",
    x: 55,
    y: 50,
    dist: "۱۰۰ متر",
    hours: "۶ تا ۲۴",
    desc: "۴۰ درگاه شارژ رایگان",
  },
  {
    id: "p8",
    name: "زائرسرای کوثر",
    cat: "stay",
    x: 88,
    y: 65,
    dist: "۱.۲ کیلومتر",
    hours: "پذیرش ۲۴ ساعته",
    desc: "اسکان خانوادگی (نمونه)",
  },
  {
    id: "p9",
    name: "دفتر گمشدگان",
    cat: "lost",
    x: 38,
    y: 82,
    dist: "۶۵۰ متر",
    hours: "شبانه‌روزی",
    desc: "اشیا و افراد گمشده",
  },
  {
    id: "p10",
    name: "ویلچر و کمک سالمندان",
    cat: "senior",
    x: 66,
    y: 36,
    dist: "۳۵۰ متر",
    hours: "۶ تا ۲۲",
    desc: "امانت ویلچر و همراه",
  },
];

export const surahs = [
  { n: 1, name: "الفاتحه", ayat: 7, type: "مکی" },
  { n: 36, name: "یس", ayat: 83, type: "مکی" },
  { n: 55, name: "الرحمن", ayat: 78, type: "مدنی" },
  { n: 56, name: "الواقعه", ayat: 96, type: "مکی" },
  { n: 67, name: "الملک", ayat: 30, type: "مکی" },
  { n: 89, name: "الفجر", ayat: 30, type: "مکی" },
  { n: 112, name: "الاخلاص", ayat: 4, type: "مکی" },
];
// Only Al-Fatiha and Al-Ikhlas full text are included (well-known, verified). Others show a demo notice.
export const surahText: Record<number, string[]> = {
  1: [
    "بِسْمِ اللَّهِ الرَّحْمَٰنِ الرَّحِيمِ",
    "الْحَمْدُ لِلَّهِ رَبِّ الْعَالَمِينَ",
    "الرَّحْمَٰنِ الرَّحِيمِ",
    "مَالِكِ يَوْمِ الدِّينِ",
    "إِيَّاكَ نَعْبُدُ وَإِيَّاكَ نَسْتَعِينُ",
    "اهْدِنَا الصِّرَاطَ الْمُسْتَقِيمَ",
    "صِرَاطَ الَّذِينَ أَنْعَمْتَ عَلَيْهِمْ غَيْرِ الْمَغْضُوبِ عَلَيْهِمْ وَلَا الضَّالِّينَ",
  ],
  112: [
    "بِسْمِ اللَّهِ الرَّحْمَٰنِ الرَّحِيمِ",
    "قُلْ هُوَ اللَّهُ أَحَدٌ",
    "اللَّهُ الصَّمَدُ",
    "لَمْ يَلِدْ وَلَمْ يُولَدْ",
    "وَلَمْ يَكُن لَّهُ كُفُوًا أَحَدٌ",
  ],
};
export const ziyarat = [
  {
    id: "ashura",
    name: "زیارت عاشورا",
    excerpt:
      "اَلسَّلامُ عَلَیْکَ یا اَباعَبْدِاللّٰهِ، اَلسَّلامُ عَلَیْکَ یَا ابْنَ رَسُولِ اللّٰهِ",
  },
  {
    id: "arbaeen",
    name: "زیارت اربعین",
    excerpt:
      "اَلسَّلامُ عَلی وَلِیِّ اللّٰهِ وَحَبیبِهِ، اَلسَّلامُ عَلی خَلیلِ اللّٰهِ وَنَجیبِهِ",
  },
  {
    id: "warith",
    name: "زیارت وارث",
    excerpt:
      "اَلسَّلامُ عَلَیْکَ یا وارِثَ آدَمَ صِفْوَةِ اللّٰهِ، اَلسَّلامُ عَلَیْکَ یا وارِثَ نُوحٍ نَبِیِّ اللّٰهِ",
  },
  {
    id: "faraj",
    name: "دعای فرج",
    excerpt: "اِلٰهی عَظُمَ الْبَلاءُ وَبَرِحَ الْخَفاءُ وَانْکَشَفَ الْغِطاءُ",
  },
];

export const announcements = [
  { t: "تغییر مسیر ورود بانوان از باب‌الرجاء", d: "۲ ساعت پیش" },
  { t: "توزیع آب و خرما در بین‌الحرمین تا نیمه‌شب", d: "امروز" },
  { t: "ساعت حضور پزشک در درمانگاه شماره ۲", d: "دیروز" },
];