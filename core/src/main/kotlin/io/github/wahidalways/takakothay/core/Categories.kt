package io.github.wahidalways.takakothay.core

import java.time.Instant

/** A category (08 `category`). The starter ones carry a [builtInKey], so the rules find Fees, Family support, Other and Saved or invested. */
data class Category(val id: Long, val builtInKey: String? = null, val name: String? = null, val deletedAt: Instant? = null) {
    /** One that came with the app is only turned off, never deleted (R13). */
    val canDelete: Boolean get() = builtInKey == null

    /** Charges go to Fees and a deleted category's entries to Other, so those two stay on. */
    val canTurnOff: Boolean get() = builtInKey != null && builtInKey !in STAY_ON

    companion object {
        /** R13's starter set, in order. */
        val STARTER = listOf("food", "groceries", "transport", "bills", "recharge", "shopping", "health", "education", "family", "fees", "other", "saved") +
            listOf("snacks", "fuel", "rent", "house", "help", "clothes", "care", "sports", "gadgets", "subscriptions", "fun", "trips", "children", "gifts", "giving") +
            listOf("breakfast", "lunch", "dinner")

        /**
         * The starter ones that came later and are a closer look at an earlier one (owner, 26 Dec): with only Bills in the plan,
         * rent comes out of that part, and nothing is kept twice.
         */
        val WITHIN = mapOf(
            "snacks" to "food", "breakfast" to "food", "lunch" to "food", "dinner" to "food", "fuel" to "transport", "rent" to "bills", "help" to "bills", "subscriptions" to "bills",
            "house" to "shopping", "clothes" to "shopping", "care" to "shopping", "gadgets" to "shopping",
        )

        /** What an older phone gets, each with the names someone may have made it by already: theirs stays, and no second one comes beside it. */
        val LATER = mapOf(
            "snacks" to listOf("tea, snacks", "snacks", "tea", "চা-নাস্তা", "নাস্তা", "চা"), "fuel" to listOf("fuel, car", "fuel", "car", "তেল, গাড়ি", "তেল"), "rent" to listOf("rent", "house rent", "বাসা ভাড়া", "ভাড়া", "বাড়ি ভাড়া"),
            "house" to listOf("home things", "ঘরের জিনিস"), "help" to listOf("house help", "maid", "কাজের লোক", "বুয়া"), "clothes" to listOf("clothes", "পোশাক", "জামাকাপড়"),
            "care" to listOf("personal care", "সাজ ও যত্ন"), "sports" to listOf("sports, gym", "gym", "sports", "খেলা, জিম", "জিম"), "gadgets" to listOf("gadgets", "গ্যাজেট"),
            "subscriptions" to listOf("subscriptions", "সাবস্ক্রিপশন"), "fun" to listOf("fun", "entertainment", "বিনোদন"), "trips" to listOf("trips", "travel", "tour", "ঘোরাঘুরি", "ভ্রমণ"),
            "children" to listOf("children", "kids", "বাচ্চা"), "gifts" to listOf("gifts", "gift", "উপহার"), "giving" to listOf("giving", "charity", "zakat", "দান, যাকাত", "দান", "যাকাত"),
        )

        /** The same for the day's meals, which came after those (owner, 28 Dec). */
        val MEALS = mapOf(
            "breakfast" to listOf("breakfast", "সকালের নাস্তা", "ব্রেকফাস্ট"), "lunch" to listOf("lunch", "দুপুরের খাবার", "লাঞ্চ"), "dinner" to listOf("dinner", "রাতের খাবার", "ডিনার"),
        )
        private val STAY_ON = setOf("fees", "other")
    }
}

/** The app's categories by id, with the built-in ones found by key. */
class Categories(list: List<Category>) {
    val byId: Map<Long, Category> = list.associateBy { it.id }
    private fun key(k: String) = byId.values.first { it.builtInKey == k }.id
    val other: Long = key("other")
    val fees: Long = key("fees")
    val family: Long = key("family")

    /** Money put into savings, a DPS or an investment: still yours, so it's never in Spent (owner, 23 Dec). */
    val saved: Long = key("saved")

    /** [saved], and your own with a name like DPS: there's only one Savings, and those are parts of it (owner, 25 Dec). */
    val savings: Set<Long> = byId.values.filter { it.id == saved || it.canDelete && it.deletedAt == null && soundsLikeSaving(it.name.orEmpty()) }.map { it.id }.toSet()

    /** While a category waits in Recently deleted, its entries keep their categoryId and count as Other (R13, R66). */
    fun countedAs(categoryId: Long?): Long? = categoryId?.let { if (byId[it]?.deletedAt != null) other else it }
}

/** One rule per receiver: the category its new entries get (08 `receiver_rule`, R14). */
data class ReceiverRule(val receiverId: Long, val categoryId: Long, val deletedAt: Instant? = null)

/** A new entry's category: its receiver's rule, unless the rule is in Recently deleted; then it arrives untagged (08). */
fun List<ReceiverRule>.categoryFor(receiverId: Long?): Long? =
    firstOrNull { it.receiverId == receiverId && it.deletedAt == null }?.categoryId

/** Tag once (R14): makes the receiver's rule, or changes it, or brings it back from Recently deleted with the new category. */
fun List<ReceiverRule>.tag(receiverId: Long, categoryId: Long): List<ReceiverRule> =
    if (any { it.receiverId == receiverId }) map { if (it.receiverId == receiverId) it.copy(categoryId = categoryId, deletedAt = null) else it }
    else this + ReceiverRule(receiverId, categoryId)

/** "Also tag the N earlier ones?" (R14): the receiver's entries that can have a category, not set one-off (R15) and not already in this one. */
fun List<Entry>.earlierToTag(receiverId: Long, categoryId: Long): List<Entry> =
    filter { it.receiverId == receiverId && it.live && hasCategory(it.countAs, it.kind) && !it.categoryOneOff && it.categoryId != categoryId }

/** A one-off change (R15): this entry only; the rule stays. */
fun Entry.oneOff(categoryId: Long): Entry = copy(categoryId = categoryId, categoryOneOff = true)
