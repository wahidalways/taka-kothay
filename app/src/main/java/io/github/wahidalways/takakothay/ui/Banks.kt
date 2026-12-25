package io.github.wahidalways.takakothay.ui

import io.github.wahidalways.takakothay.R

/** A bank or wallet in both languages, so a search finds it by either. The note is its full name, or the bank behind it. */
class Bank(val en: String, val bn: String, val noteEn: String = "", val noteBn: String = "") {
    fun matches(query: String) = listOf(en, bn, noteEn, noteBn).any { it.contains(query.trim(), ignoreCase = true) }
}

// Every name is docs/06-bangla-glossary.md's, checked against Bangladesh Bank's lists on 21 Dec 2026. Check them again
// before each release, since banks merge and rename.

/** Notes for the ones the app reads, whose names come from their rule files. */
val READ_NOTES: Map<String, Bank> = listOf(
    Bank("Dutch-Bangla Bank", "ডাচ্-বাংলা ব্যাংক", "Bank account and cards", "ব্যাংক অ্যাকাউন্ট আর কার্ড"),
    Bank("BRAC Bank", "ব্র্যাক ব্যাংক", "Bank account and cards", "ব্যাংক অ্যাকাউন্ট আর কার্ড"),
    Bank("ONE Bank", "ওয়ান ব্যাংক", "Bank account and cards", "ব্যাংক অ্যাকাউন্ট আর কার্ড"),
    Bank("Upay", "উপায়", "UCB", "ইউসিবি"),
).associateBy { it.en }

/** The others (R5), by kind. One the app reads by now is left out where they're shown. */
val BANKS: List<Pair<Int, List<Bank>>> = listOf(
    R.string.banks_mobile to listOf(
        Bank("Rocket", "রকেট", "Dutch-Bangla Bank", "ডাচ্-বাংলা ব্যাংক"),
        Bank("mCash", "এমক্যাশ", "Islami Bank", "ইসলামী ব্যাংক"),
        Bank("tap", "ট্যাপ", "Trust Bank", "ট্রাস্ট ব্যাংক"),
        Bank("MyCash", "মাইক্যাশ", "Mercantile Bank", "মার্কেন্টাইল ব্যাংক"),
        Bank("OK Wallet", "ওকে ওয়ালেট", "ONE Bank", "ওয়ান ব্যাংক"),
        Bank("TeleCash", "টেলিক্যাশ", "Southeast Bank", "সাউথইস্ট ব্যাংক"),
        Bank("FirstCash", "ফার্স্টক্যাশ", "Sammilito Islami Bank", "সম্মিলিত ইসলামী ব্যাংক"),
        Bank("Islamic Wallet", "ইসলামিক ওয়ালেট", "Al-Arafah Bank", "আল-আরাফাহ্ ব্যাংক"),
        Bank("RupaliCash", "রূপালীক্যাশ", "Rupali Bank", "রূপালী ব্যাংক"),
        Bank("Meghna Pay", "মেঘনা পে", "Meghna Bank", "মেঘনা ব্যাংক"),
        Bank("LENDEN", "লেনদেন ওয়ালেট", "Prime Bank", "প্রাইম ব্যাংক"),
        Bank("CellFin", "সেলফিন", "Islami Bank", "ইসলামী ব্যাংক"),
        Bank("TallyPay", "ট্যালিপে"),
        Bank("iPay", "আইপে"),
        Bank("Dmoney", "ডিমানি"),
    ),
    R.string.banks_state to listOf(
        Bank("Sonali Bank", "সোনালী ব্যাংক"),
        Bank("Janata Bank", "জনতা ব্যাংক"),
        Bank("Agrani Bank", "অগ্রণী ব্যাংক"),
        Bank("Rupali Bank", "রূপালী ব্যাংক"),
        Bank("BASIC Bank", "বেসিক ব্যাংক"),
        Bank("BDBL", "বিডিবিএল", "Bangladesh Development Bank", "বাংলাদেশ ডেভেলপমেন্ট ব্যাংক"),
    ),
    R.string.banks_private to listOf(
        Bank("AB Bank", "এবি ব্যাংক"),
        Bank("Bank Asia", "ব্যাংক এশিয়া"),
        Bank("Bengal Commercial Bank", "বেঙ্গল কমার্শিয়াল ব্যাংক"),
        Bank("Citizens Bank", "সিটিজেনস ব্যাংক"),
        Bank("City Bank", "সিটি ব্যাংক"),
        Bank("Commerce Bank", "কমার্স ব্যাংক", "Bangladesh Commerce Bank", "বাংলাদেশ কমার্স ব্যাংক"),
        Bank("Community Bank", "কমিউনিটি ব্যাংক"),
        Bank("Dhaka Bank", "ঢাকা ব্যাংক"),
        Bank("EBL", "ইবিএল", "Eastern Bank", "ইস্টার্ন ব্যাংক"),
        Bank("IFIC Bank", "আইএফআইসি ব্যাংক"),
        Bank("Jamuna Bank", "যমুনা ব্যাংক"),
        Bank("Meghna Bank", "মেঘনা ব্যাংক"),
        Bank("Mercantile Bank", "মার্কেন্টাইল ব্যাংক"),
        Bank("Midland Bank", "মিডল্যান্ড ব্যাংক"),
        Bank("Modhumoti Bank", "মধুমতি ব্যাংক"),
        Bank("MTB", "এমটিবি", "Mutual Trust Bank", "মিউচুয়াল ট্রাস্ট ব্যাংক"),
        Bank("National Bank", "ন্যাশনাল ব্যাংক"),
        Bank("NCC Bank", "এনসিসি ব্যাংক", "National Credit and Commerce Bank", "ন্যাশনাল ক্রেডিট অ্যান্ড কমার্স ব্যাংক"),
        Bank("NRB Bank", "এনআরবি ব্যাংক"),
        Bank("NRBC Bank", "এনআরবিসি ব্যাংক"),
        Bank("Padma Bank", "পদ্মা ব্যাংক"),
        Bank("Premier Bank", "প্রিমিয়ার ব্যাংক"),
        Bank("Prime Bank", "প্রাইম ব্যাংক"),
        Bank("Pubali Bank", "পূবালী ব্যাংক"),
        Bank("SBAC Bank", "এসবিএসি ব্যাংক"),
        Bank("Shimanto Bank", "সীমান্ত ব্যাংক"),
        Bank("Southeast Bank", "সাউথইস্ট ব্যাংক"),
        Bank("Trust Bank", "ট্রাস্ট ব্যাংক"),
        Bank("UCB", "ইউসিবি", "United Commercial Bank", "ইউনাইটেড কমার্শিয়াল ব্যাংক"),
        Bank("Uttara Bank", "উত্তরা ব্যাংক"),
    ),
    R.string.banks_islamic to listOf(
        Bank("Islami Bank", "ইসলামী ব্যাংক", "Islami Bank Bangladesh", "ইসলামী ব্যাংক বাংলাদেশ"),
        Bank("Al-Arafah Bank", "আল-আরাফাহ্ ব্যাংক", "Al-Arafah Islami Bank", "আল-আরাফাহ্ ইসলামী ব্যাংক"),
        Bank("Sammilito Islami Bank", "সম্মিলিত ইসলামী ব্যাংক", "Joined from First Security, Social Islami, Union, Global Islami and EXIM", "ফার্স্ট সিকিউরিটি, সোশ্যাল ইসলামী, ইউনিয়ন, গ্লোবাল ইসলামী আর এক্সিম মিলে"),
        Bank("Shahjalal Islami Bank", "শাহ্জালাল ইসলামী ব্যাংক"),
        Bank("Standard Islami Bank", "স্ট্যান্ডার্ড ইসলামী ব্যাংক"),
        Bank("ICB Islamic Bank", "আইসিবি ইসলামিক ব্যাংক"),
    ),
    R.string.banks_specialised to listOf(
        Bank("Krishi Bank", "কৃষি ব্যাংক", "Bangladesh Krishi Bank", "বাংলাদেশ কৃষি ব্যাংক"),
        Bank("RAKUB", "রাকাব", "Rajshahi Krishi Unnayan Bank", "রাজশাহী কৃষি উন্নয়ন ব্যাংক"),
        Bank("Probashi Kallyan Bank", "প্রবাসী কল্যাণ ব্যাংক"),
        Bank("Grameen Bank", "গ্রামীণ ব্যাংক"),
        Bank("Ansar-VDP Bank", "আনসার ভিডিপি ব্যাংক"),
        Bank("Karmasangsthan Bank", "কর্মসংস্থান ব্যাংক"),
        Bank("Palli Sanchay Bank", "পল্লী সঞ্চয় ব্যাংক"),
    ),
    R.string.banks_foreign to listOf(
        Bank("Standard Chartered", "স্ট্যান্ডার্ড চার্টার্ড"),
        Bank("HSBC", "এইচএসবিসি"),
        Bank("Citibank", "সিটিব্যাংক"),
        Bank("State Bank of India", "স্টেট ব্যাংক অব ইন্ডিয়া"),
        Bank("Habib Bank", "হাবিব ব্যাংক"),
        Bank("National Bank of Pakistan", "ন্যাশনাল ব্যাংক অব পাকিস্তান"),
        Bank("Woori Bank", "উরি ব্যাংক"),
        Bank("Commercial Bank of Ceylon", "কমার্শিয়াল ব্যাংক অব সিলন"),
        Bank("Bank Alfalah", "ব্যাংক আলফালাহ"),
    ),
)
