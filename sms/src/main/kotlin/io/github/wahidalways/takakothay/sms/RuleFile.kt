package io.github.wahidalways.takakothay.sms

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

/** One sender's rule file, or `shared.toml`, which has no `[sender]` (07 section 3). */
@Serializable
data class RuleFile(
    val sender: Sender? = null,
    val ignore: List<IgnoreRule> = emptyList(),
    val entry: List<EntryRule> = emptyList(),
    val sample: List<Sample> = emptyList(),
)

@Serializable
data class Sender(
    val name: String,
    @SerialName("name_bn") val nameBn: String,
    /** Official sender names and short codes, case ignored (R59). */
    val addresses: List<String>,
    val currency: String = "BDT",
    /** Text that, sent from a phone number, makes an SMS a fake of this brand (R59). */
    @SerialName("fake_hints") val fakeHints: List<String> = emptyList(),
    /** Its wording comes from other open projects, not from an SMS we've seen, so the app says it's new (07 section 3). */
    val trial: Boolean = false,
)

@Serializable
data class IgnoreRule(val why: String, val match: String)

@Serializable
data class EntryRule(val type: EntryType, val direction: Direction, val match: String)

@Serializable
enum class Direction { @SerialName("in") IN, @SerialName("out") OUT }

/** R7's types. */
@Serializable
enum class EntryType {
    @SerialName("payment") PAYMENT,
    @SerialName("send_money") SEND_MONEY,
    @SerialName("cash_out") CASH_OUT,
    @SerialName("cash_in") CASH_IN,
    @SerialName("received") RECEIVED,
    @SerialName("bill_pay") BILL_PAY,
    @SerialName("mobile_recharge") MOBILE_RECHARGE,
    @SerialName("card_purchase") CARD_PURCHASE,
    @SerialName("card_bill_payment") CARD_BILL_PAYMENT,
    @SerialName("atm_withdrawal") ATM_WITHDRAWAL,
    @SerialName("add_money") ADD_MONEY,
    @SerialName("transfer") TRANSFER,
    ;

    val tomlName: String get() = serializer().descriptor.getElementName(ordinal)
}

@Serializable
data class Sample(
    val text: String,
    val expect: Expect,
    /** A phone number for a fake (R59); otherwise the sender's first address. */
    val from: String? = null,
    /** Real wording unless said; only real samples count for "every rule has a sample" (09 section 4.1). */
    @SerialName("made_up") val madeUp: Boolean = false,
)

/** What a sample must read as: the result, then every field the rule captures. */
@Serializable
data class Expect(
    val result: String,
    val type: String? = null,
    val amount: String? = null,
    val who: String? = null,
    val what: String? = null,
    val fee: String? = null,
    val balance: String? = null,
    val trxid: String? = null,
    val account: String? = null,
    val card: String? = null,
    val why: String? = null,
) {
    fun asMap(): Map<String, String> = listOf(
        "result" to result, "type" to type, "amount" to amount, "who" to who, "what" to what, "fee" to fee,
        "balance" to balance, "trxid" to trxid, "account" to account, "card" to card, "why" to why,
    ).mapNotNull { (k, v) -> v?.let { k to it } }.toMap()
}
