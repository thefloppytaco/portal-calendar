package com.portal.calendar

import android.content.Context
import android.util.Base64
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.util.UUID

/** One aisle or section of the shop, and the words that put an item there. */
data class Aisle(val name: String, val words: List<String>)

/** Works out which aisle an item belongs to. No Android here, so it can be unit tested. */
object AisleMatcher {
    /**
     * Index of the aisle for [text], or -1. The longest matching phrase wins ("peanut butter"
     * beats "butter"), then the one nearest the end ("apple juice" is juice, not an apple).
     */
    fun find(text: String, aisles: List<Aisle>): Int {
        val item = tokens(text)
        var best = -1
        var bestLength = 0
        var bestEnd = 0
        aisles.forEachIndexed { index, aisle ->
            for (word in aisle.words) {
                val phrase = tokens(word)
                if (phrase.isEmpty()) continue
                val start = (item.size - phrase.size downTo 0).firstOrNull {
                    item.subList(it, it + phrase.size) == phrase
                } ?: continue
                val end = start + phrase.size
                if (phrase.size > bestLength || (phrase.size == bestLength && end > bestEnd)) {
                    best = index; bestLength = phrase.size; bestEnd = end
                }
            }
        }
        return best
    }

    /** Moves an item to another aisle for good, forgetting where it was put before. */
    fun learn(text: String, to: Int, aisles: List<Aisle>): List<Aisle> {
        val phrase = tokens(text)
        if (phrase.isEmpty()) return aisles
        return aisles.mapIndexed { i, a ->
            val others = a.words.filter { tokens(it) != phrase }
            a.copy(words = if (i == to) others + phrase.joinToString(" ") else others)
        }
    }

    /** Lower-case words without amounts or plurals: "2 x Tomatoes (500g)" is just "tomato". */
    fun tokens(text: String): List<String> =
        text.lowercase().replace("'", "").replace("’", "").split(Regex("[^\\p{L}\\p{N}]+"))
            .filter { it.length > 1 && !it[0].isDigit() }.map(::singular)

    private fun singular(w: String) = when {
        w.length < 4 || w.endsWith("ss") -> w
        w.endsWith("ies") -> w.dropLast(3) + "y"
        listOf("oes", "ches", "shes", "xes", "sses").any { w.endsWith(it) } -> w.dropLast(2)
        w.endsWith("s") -> w.dropLast(1)
        else -> w
    }
}

/** One place the family shops, with its aisles in walking order. */
data class Shop(val id: String, val name: String, val aisles: List<Aisle>)

/** The family's shops, each optionally with a photo of its map. Every list can follow one of them. */
object Aisles {
    const val FILE = "shops.json"
    const val OTHER = "Other"
    private const val MAX_MAP = 4 * 1024 * 1024
    private const val MAX_AISLES = 60
    private const val MAX_SHOPS = 12

    private fun parse(a: JSONArray) = (0 until a.length()).map { a.getJSONObject(it) }.map { o ->
        val words = o.optJSONArray("words") ?: JSONArray()
        Aisle(o.getString("name").trim(), (0 until words.length()).map { words.getString(it).trim() }
            .filter { it.isNotEmpty() }.distinct())
    }

    private fun toJson(aisles: List<Aisle>) = JSONArray().apply {
        aisles.forEach { put(JSONObject().put("name", it.name).put("words", JSONArray(it.words))) }
    }

    private fun toJson(shop: Shop) =
        JSONObject().put("id", shop.id).put("name", shop.name).put("aisles", toJson(shop.aisles))

    /** Always at least one shop, so there's something to rename. */
    fun shops(ctx: Context): List<Shop> = Data.readArray(ctx, FILE).let { a ->
        (0 until a.length()).map { a.getJSONObject(it) }
            .map { Shop(it.getString("id"), it.getString("name"), parse(it.getJSONArray("aisles"))) }
    }.ifEmpty { listOf(Shop("main", "My shop", DEFAULTS)) }

    private fun shop(ctx: Context, id: String) = shops(ctx).find { it.id == id }
        ?: throw IllegalArgumentException("that shop has been removed")

    fun json(ctx: Context): String = JSONObject().put("shops", JSONArray(shops(ctx).map {
        toJson(it).put("hasMap", mapFile(ctx, it).exists())
    })).toString()

    /** One change at a time, or two phones moving items at once would lose one of the moves. */
    @Synchronized
    fun mutate(ctx: Context, action: JSONObject): String {
        val all = shops(ctx)
        fun named(name: String, except: String = ""): String {
            if (name.isBlank()) throw IllegalArgumentException("the shop needs a name")
            if (all.any { it.id != except && it.name.equals(name.trim(), ignoreCase = true) })
                throw IllegalArgumentException("there's already a shop with that name")
            return name.trim()
        }
        fun change(edit: (Shop) -> Shop) = shop(ctx, action.getString("shopId")).let { s ->
            all.map { if (it.id == s.id) edit(it) else it }
        }
        val shops = when (action.getString("action")) {
            "addShop" -> {
                if (all.size >= MAX_SHOPS) throw IllegalArgumentException("that's too many shops")
                all + Shop(UUID.randomUUID().toString(), named(action.getString("name")), DEFAULTS)
            }
            "deleteShop" -> {
                if (all.size == 1) throw IllegalArgumentException("keep at least one shop")
                val s = shop(ctx, action.getString("shopId"))
                mapFile(ctx, s).delete()
                all - s
            }
            "save" -> change { s ->
                val new = parse(action.getJSONArray("aisles"))
                if (new.isEmpty()) throw IllegalArgumentException("add at least one aisle")
                if (new.size > MAX_AISLES) throw IllegalArgumentException("that's too many aisles")
                if (new.any { it.name.isEmpty() }) throw IllegalArgumentException("every aisle needs a name")
                if (new.distinctBy { it.name.lowercase() }.size < new.size)
                    throw IllegalArgumentException("two aisles have the same name")
                s.copy(name = named(action.optString("name", s.name), except = s.id), aisles = new)
            }
            "reset" -> change { it.copy(aisles = DEFAULTS) }
            "move" -> change { s ->
                val to = s.aisles.indexOfFirst { it.name == action.getString("aisle") }
                if (to < 0) throw IllegalArgumentException("aisle not found")
                s.copy(aisles = AisleMatcher.learn(action.getString("text"), to, s.aisles))
            }
            else -> throw IllegalArgumentException("unknown action")
        }
        Data.writeArray(ctx, FILE, JSONArray(shops.map(::toJson)))
        FamilySync.pushIfSpoke(ctx, "aisles", action.toString())
        App.instance.notifyDataChanged()
        return json(ctx)
    }

    /**
     * Puts the items of each list that follows a shop in walking order, marked with their aisle.
     * A list whose shop has been removed goes back to its own order.
     */
    fun arrange(ctx: Context, lists: JSONArray): JSONArray {
        val following = (0 until lists.length()).map { lists.getJSONObject(it) }.filter { it.optString("shopId").isNotEmpty() }
        if (following.isEmpty()) return lists
        val shops = shops(ctx)
        for (list in following) {
            val shop = shops.find { it.id == list.getString("shopId") }
            if (shop == null) { list.remove("shopId"); continue }
            val items = list.getJSONArray("items")
            list.put("shop", shop.name).put("items", JSONArray((0 until items.length()).map { items.getJSONObject(it) }
                .map { it to AisleMatcher.find(it.optString("text"), shop.aisles) }
                .sortedBy { (_, i) -> if (i < 0) shop.aisles.size else i }
                .map { (item, i) -> item.put("aisle", shop.aisles.getOrNull(i)?.name ?: OTHER) }))
        }
        return lists
    }

    // ------------------------------------------------------------ the maps

    /** Photos stay on this Portal: they're too big to sync or put in a backup code. */
    private fun mapFile(ctx: Context, shop: Shop) = File(ctx.filesDir, "store_map_${shop.id}.jpg")

    fun map(ctx: Context, shopId: String): File? = mapFile(ctx, shop(ctx, shopId)).takeIf { it.exists() }

    /** Saves a JPEG, or removes the map when [b64] is empty. */
    fun setMap(ctx: Context, shopId: String, b64: String): String {
        val file = mapFile(ctx, shop(ctx, shopId))
        if (b64.isEmpty()) file.delete() else {
            val bytes = runCatching { Base64.decode(b64, Base64.DEFAULT) }.getOrNull()
            if (bytes == null || bytes.size < 3 || bytes[0] != 0xFF.toByte() || bytes[1] != 0xD8.toByte())
                throw IllegalArgumentException("that isn't a photo")
            if (bytes.size > MAX_MAP) throw IllegalArgumentException("that photo is too big")
            file.writeBytes(bytes)
        }
        return json(ctx)
    }

    /** Asks the AI to turn the map into aisles. Only a suggestion: nothing is saved. */
    fun readMap(ctx: Context, shopId: String): String {
        val file = map(ctx, shopId) ?: throw IllegalArgumentException("add a photo of the store map first")
        val current = shop(ctx, shopId).aisles
        val prompt = """
            The photo is a map, layout or aisle sign list of one supermarket.
            List its aisles in the order a shopper would walk them from the entrance.
            Respond with STRICT JSON only, exactly this shape:
            {"aisles":[{"name":string,"sections":[string],"words":[string]}]}
            name: short, with the aisle number if shown, e.g. "3 · Tins and pasta".
            sections: which of these belong in that aisle, copied exactly, each used once:
            ${JSONArray(current.map { it.name })}
            words: other products the photo says are there, in lower case.
            Only use what the photo shows. If it isn't a store layout, return no aisles.
        """.trimIndent()
        val reply = JSONObject(Gemini.generate(ctx, prompt, Base64.encodeToString(file.readBytes(), Base64.NO_WRAP), "image/jpeg"))
        val found = reply.optJSONArray("aisles") ?: JSONArray()
        if (found.length() == 0) throw IllegalArgumentException("no aisles found in that photo")
        return JSONObject().put("aisles", toJson(merge(current, (0 until found.length()).map {
            val o = found.getJSONObject(it)
            fun strings(key: String) = (o.optJSONArray(key) ?: JSONArray()).let { a -> (0 until a.length()).map(a::getString) }
            Suggested(o.optString("name").trim(), strings("sections"), strings("words"))
        }))).toString()
    }

    data class Suggested(val name: String, val sections: List<String>, val words: List<String>)

    /** Carries the known words over to the new aisles; sections with no place go at the end. */
    fun merge(current: List<Aisle>, found: List<Suggested>): List<Aisle> {
        val left = current.associateByTo(LinkedHashMap()) { it.name }
        val placed = found.filter { it.name.isNotEmpty() }.distinctBy { it.name.lowercase() }.take(MAX_AISLES).map { f ->
            Aisle(f.name, (f.sections.flatMap { left.remove(it)?.words.orEmpty() } + f.words).distinct())
        }
        val names = placed.map { it.name.lowercase() }
        return placed + left.values.filter { it.name.lowercase() !in names }
    }

    private fun aisle(name: String, words: String) = Aisle(name, words.split(", "))

    val DEFAULTS = listOf(
        aisle("Fruit & veg", "fruit, vegetable, veg, apple, banana, orange, lemon, lime, grape, berry, strawberry, " +
            "blueberry, raspberry, melon, mango, pear, peach, plum, kiwi, pineapple, avocado, tomato, potato, onion, " +
            "garlic, ginger, carrot, broccoli, cauliflower, cabbage, spinach, lettuce, salad, cucumber, pepper, chilli, " +
            "courgette, zucchini, aubergine, eggplant, mushroom, celery, leek, kale, sweetcorn, pumpkin, squash, " +
            "beetroot, radish, asparagus, green bean, spring onion, coriander, cilantro, parsley, mint, basil, okra"),
        aisle("Bakery", "bread, loaf, roll, bun, bagel, wrap, tortilla, pitta, pita, naan, croissant, muffin, crumpet, " +
            "cake, doughnut, donut, pastry, baguette, sourdough, pancake"),
        aisle("Meat & fish", "meat, chicken, beef, lamb, pork, bacon, ham, sausage, mince, steak, turkey, duck, burger, " +
            "salami, fish, salmon, cod, prawn, shrimp, haddock, chicken breast, chicken thigh"),
        aisle("Dairy & eggs", "milk, cheese, butter, yoghurt, yogurt, cream, egg, margarine, cheddar, mozzarella, feta, " +
            "custard, oat milk, almond milk, soya milk, cream cheese, sour cream, hummus, tofu"),
        aisle("Tins & jars", "tin, canned, soup, baked bean, bean, chickpea, lentil, chopped tomato, tinned tomato, " +
            "coconut milk, sweetcorn tin, tuna, olive, pickle, gherkin, passata, pasta sauce, tomato puree, pesto"),
        aisle("Pasta, rice & world foods", "pasta, spaghetti, penne, macaroni, lasagne, noodle, rice, couscous, quinoa, " +
            "curry paste, soy sauce, taco, poppadom"),
        aisle("Oils, sauces & spices", "oil, vinegar, ketchup, mayonnaise, mayo, mustard, sauce, gravy, stock cube, stock, " +
            "salt, black pepper, spice, cumin, turmeric, paprika, cinnamon, curry powder, herb, dressing, garlic powder"),
        aisle("Baking", "flour, sugar, baking powder, yeast, vanilla, icing, cocoa, baking soda, sprinkle, raisin, almond, " +
            "walnut, chocolate chip, food colouring"),
        aisle("Breakfast & spreads", "cereal, porridge, oat, granola, muesli, cornflake, weetabix, jam, honey, marmalade, " +
            "peanut butter, nutella, chocolate spread, maple syrup, syrup"),
        aisle("Snacks & sweets", "crisp, chip, chocolate, sweet, candy, biscuit, cookie, cracker, popcorn, nut, snack, " +
            "cereal bar, rice cake, chewing gum"),
        aisle("Drinks", "water, juice, squash drink, cola, coke, lemonade, tea, coffee, tea bag, drink, smoothie, " +
            "sparkling water, hot chocolate, orange juice, apple juice"),
        aisle("Frozen", "frozen, ice cream, ice, fish finger, frozen pea, pea, oven chip, pizza, ice lolly, waffle, nugget, " +
            "frozen pizza"),
        aisle("Household", "toilet roll, toilet paper, kitchen roll, tissue, washing up liquid, washing powder, detergent, " +
            "fabric softener, bleach, bin bag, bin liner, sponge, foil, cling film, baking paper, dishwasher tablet, " +
            "cleaner, cleaning, battery, light bulb, candle, napkin"),
        aisle("Toiletries & health", "shampoo, conditioner, soap, shower gel, toothpaste, toothbrush, deodorant, razor, " +
            "hand wash, sun cream, plaster, paracetamol, ibuprofen, vitamin, mouthwash, cotton wool, face cream, medicine"),
        aisle("Baby & pets", "nappy, diaper, baby wipe, wipe, baby food, formula, baby milk, cat food, dog food, cat litter, " +
            "pet food, dog treat"),
    )
}
