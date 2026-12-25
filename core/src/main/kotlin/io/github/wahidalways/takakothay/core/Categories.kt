package io.github.wahidalways.takakothay.core

import java.time.Instant

/** A category (08 `category`). The 12 starter ones carry a [builtInKey], so the rules find Fees, Family support, Other and Saved or invested. */
data class Category(val id: Long, val builtInKey: String? = null, val name: String? = null, val deletedAt: Instant? = null) {
    /** One that came with the app is only turned off, never deleted (R13). */
    val canDelete: Boolean get() = builtInKey == null

    /** Charges go to Fees and a deleted category's entries to Other, so those two stay on. */
    val canTurnOff: Boolean get() = builtInKey != null && builtInKey !in STAY_ON

    companion object {
        /** R13's starter set, in order. */
        val STARTER = listOf("food", "groceries", "transport", "bills", "recharge", "shopping", "health", "education", "family", "fees", "other", "saved")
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
