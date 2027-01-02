package com.portal.calendar

import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Test

class RoutineEditTest {
    private fun c(id: String, who: String, title: String) =
        JSONObject().put("id", id).put("memberId", who).put("title", title).put("section", "morning")

    private fun edited(vararg people: String): List<String> {
        val arr = JSONArray().put(c("1", "a", "Brush hair")).put(c("2", "b", "brush hair")).put(c("3", "b", "Shoes on"))
        Routines.edit(arr, "1", people.toList()) { id, who -> c(id, who, "New") }
        return (0 until arr.length()).map { arr.getJSONObject(it) }
            .map { (if (it.getString("id").length > 1) "+" else it.getString("id")) + it.getString("memberId") + " " + it.getString("title") }
    }

    @Test fun `one person changes only their own`() =
        assertEquals(listOf("1a New", "2b brush hair", "3b Shoes on"), edited("a"))

    @Test fun `others get a copy, or theirs changed if they have it`() =
        assertEquals(listOf("1a New", "2b New", "3b Shoes on", "+c New"), edited("c", "b", "a"))

    @Test fun `it can move to someone else`() =
        assertEquals(listOf("1c New", "2b brush hair", "3b Shoes on"), edited("c"))

    @Test(expected = IllegalArgumentException::class) fun `a removed item is refused`() =
        Routines.edit(JSONArray(), "1", listOf("a")) { id, who -> c(id, who, "New") }
}
