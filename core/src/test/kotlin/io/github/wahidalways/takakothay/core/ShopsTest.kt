package io.github.wahidalways.takakothay.core

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class ShopsTest {
    private fun of(shop: String) = Shops.bundled.categoryOf(shop)

    @Test
    fun `shops as SMS name them`() {
        val shops = mapOf(
            "SHWAPNO-MIRPUR 10" to "groceries", "FOODPANDA BANGLADESH" to "food", "Food Panda" to "food", "Foodi" to "food", "CARTUP.COM 00 BD" to "shopping",
            "ROBI.COM.BD 00 BD" to "recharge", "Grameenphone Ltd-MyGP" to "recharge", "DESCO (POSTPAID)" to "bills", "SULTANS DINE-DHANMONDI" to "food",
            "Pathao Food" to "food", "PATHAO RIDES" to "transport", "Pathao" to "transport", "PAYPAL *SPOTIFY" to "bills", "GOOGLE *YouTubePremium" to "bills",
            "NETFLIX.COM" to "bills", "H&M" to "shopping", "UBER *TRIP HELP.UBER.COM" to "transport", "ALAM PHARMACY" to "health", "Nestlé Cafe" to "food",
        )
        assertEquals(shops, shops.mapValues { of(it.key) })
    }

    @Test
    fun `it says nothing when it isn't sure`() {
        // Words other shops start with, and names nobody listed
        listOf("Next Generation Travels", "YELLOW TAXI STAND", "Software Shop Limited", "MD RAHIM UDDIN", "bKash AddMoney", "", "***", "01700000482")
            .forEach { assertEquals(null, of(it), it) }
        assertEquals("shopping", of("Yellow"))
    }

    @Test
    fun `the lists are tidy`() {
        val lines = Shops::class.java.classLoader.getResource("shops/known.txt")!!.readText().lines()
        val names = lines.filter { it.isNotBlank() && it[0] !in "#[" }.map { it.lowercase().filter(Char::isLetterOrDigit) }
        assertEquals(emptyMap<String, Int>(), names.groupingBy { it }.eachCount().filter { it.value > 1 })
        val categories = lines.filter { it.startsWith("[") }.map { it.trim('[', ']') }
        assertTrue(categories.all { it in Category.STARTER }, categories.toString())
    }
}
