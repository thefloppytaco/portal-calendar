package com.portal.calendar

import org.junit.Assert.assertEquals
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
    }
}
