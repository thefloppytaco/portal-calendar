package com.portal.calendar

import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test

class AisleMatcherTest {
    private val shop = Aisles.DEFAULTS
    private fun where(text: String, aisles: List<Aisle> = shop) =
        aisles.getOrNull(AisleMatcher.find(text, aisles))?.name

    @Test fun `amounts, capitals and plurals don't matter`() {
        assertEquals("Fruit & veg", where("2 x Tomatoes (500g)"))
        assertEquals("Fruit & veg", where("strawberries"))
        assertEquals("Dairy & eggs", where("12 Eggs"))
        assertEquals("Baby & pets", where("Nappies size 4"))
    }

    @Test fun `the most specific phrase wins`() {
        assertEquals("Breakfast & spreads", where("crunchy peanut butter"))
        assertEquals("Drinks", where("Apple juice"))
        assertEquals("Tins & jars", where("chicken soup"))
        assertEquals("Household", where("toilet rolls"))
        assertEquals("Tins & jars", where("coconut milk"))
    }

    @Test fun `everyday items are where people look for them`() {
        mapOf(
            "Fruit & veg" to "runner beans, sugar snap peas, cherries",
            "Dairy & eggs" to "crème fraîche, parmesan",
            "Tins & jars" to "canned tomatoes, 2 tins tomatoes, tin of peaches, tinned salmon",
            "Oils, sauces & spices" to "chilli powder, chicken broth, salad cream",
            "Baking" to "condensed milk",
            "Snacks & sweets" to "cookies",
            "Drinks" to "orange squash, ginger beer, coffee beans",
            "Frozen" to "frozen berries, frozen chicken breasts",
            "Household" to "loo roll, dish soap, paper towels, trash bags",
            "Toiletries & health" to "shaving cream, cough syrup",
            "Baby & pets" to "dog biscuits",
        ).forEach { (aisle, items) -> items.split(", ").forEach { assertEquals(it, aisle, where(it)) } }
    }

    @Test fun `every alphabet can be moved, and an item with no words says so`() {
        for (item in listOf("दूध", "米", "молоко", "ข้าว"))
            assertEquals("Drinks", where("$item 500g", AisleMatcher.learn(item, shop.indexOfFirst { it.name == "Drinks" }, shop)))
        assertThrows(IllegalArgumentException::class.java) { AisleMatcher.learn("7up", 0, shop) }
    }

    @Test fun `a frozen item can still be moved`() {
        val meat = shop.indexOfFirst { it.name == "Meat & fish" }
        assertEquals("Meat & fish", where("Frozen chicken", AisleMatcher.learn("frozen chicken", meat, shop)))
    }

    @Test fun `parts of words don't count, and unknown items have no aisle`() {
        assertEquals(null, where("eggcup"))
        assertEquals(null, where("birthday card"))
        assertEquals(null, where("500"))
    }

    @Test fun `moving an item is remembered, and can be changed`() {
        val household = shop.indexOfFirst { it.name == "Household" }
        val once = AisleMatcher.learn("Birthday cards", household, shop)
        assertEquals("Household", where("birthday card", once))
        val again = AisleMatcher.learn("birthday card", 0, once)
        assertEquals("Fruit & veg", where("Birthday card", again))
        assertEquals("Drinks", where("milk", AisleMatcher.learn("Milk", shop.indexOfFirst { it.name == "Drinks" }, shop)))
    }

    @Test fun `reading a map keeps known words and loses no section`() {
        val now = listOf(Aisle("Dairy", listOf("milk")), Aisle("Frozen", listOf("pea")), Aisle("Pets", listOf("cat food")))
        val new = Aisles.merge(now, listOf(Aisles.Suggested("1 Chilled", listOf("Frozen", "Dairy"), listOf("dips"))))
        assertEquals(listOf("1 Chilled", "Pets"), new.map { it.name })
        assertEquals(listOf("pea", "milk", "dips"), new[0].words)
        val sameName = Aisles.merge(now, listOf(Aisles.Suggested("DAIRY", emptyList(), listOf("brie"))))
        assertEquals(listOf("milk", "brie"), sameName.first { it.name == "DAIRY" }.words)
    }
}
