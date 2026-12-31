package com.portal.calendar

import android.content.Context
import android.util.Base64
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.util.UUID

/** One aisle or section of the shop, and the words that put an item there. */
data class Aisle(val name: String, val words: List<String>) {
    /** Split once, as every item on a list is compared with all of them. */
    val phrases by lazy { words.map(AisleMatcher::tokens).filter { it.isNotEmpty() } }
}

/** Works out which aisle an item belongs to. No Android here, so it can be unit tested. */
object AisleMatcher {
    private val SEPARATORS = Regex("[^\\p{L}\\p{M}\\p{N}]+")
    private val KEPT = setOf("frozen", "tinned", "canned")

    /**
     * Index of the aisle for [text], or -1. The longest matching phrase wins ("peanut butter"
     * beats "butter"), then the one nearest the end ("apple juice" is juice, not an apple).
     * How it's kept matters more than what it is: "frozen chicken breast" is with the frozen food.
     */
    fun find(text: String, aisles: List<Aisle>): Int {
        val item = tokens(text)
        var best = -1
        var bestSize = 0
        var bestEnd = 0
        aisles.forEachIndexed { index, aisle ->
            for (phrase in aisle.phrases) {
                val start = (item.size - phrase.size downTo 0).firstOrNull {
                    item.subList(it, it + phrase.size) == phrase
                } ?: continue
                val end = start + phrase.size
                val size = phrase.size + if (phrase.any { it in KEPT }) 100 else 0
                if (size > bestSize || (size == bestSize && end > bestEnd)) {
                    best = index; bestSize = size; bestEnd = end
                }
            }
        }
        return best
    }

    /** Moves an item to another aisle for good, forgetting where it was put before. */
    fun learn(text: String, to: Int, aisles: List<Aisle>): List<Aisle> {
        val phrase = tokens(text)
        if (phrase.isEmpty()) throw IllegalArgumentException("\"$text\" has no word to remember it by")
        return aisles.mapIndexed { i, a ->
            val others = a.words.filter { tokens(it) != phrase }
            a.copy(words = if (i == to) others + phrase.joinToString(" ") else others)
        }
    }

    /** Lower-case words without amounts or plurals: "2 x Tomatoes (500g)" is just "tomato". */
    fun tokens(text: String): List<String> =
        text.lowercase().replace("'", "").replace("’", "").split(SEPARATORS)
            // One letter is a unit or an "x", but in Chinese, Japanese and Korean it can be the whole word.
            .filter { it.isNotEmpty() && (it.length > 1 || it[0] >= '\u2E80') && !it[0].isDigit() }.map(::singular)

    private fun singular(w: String) = when {
        w.length < 4 || w.endsWith("ss") -> w
        w.endsWith("ies") && w.length > 4 -> w.dropLast(3) + "y"
        w.endsWith("ie") -> w.dropLast(2) + "y" // so "cookie" matches "cookies"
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
                // The id goes along to the hub, so the shop is the same one on every Portal.
                val id = UUID.fromString(action.optString("id").ifEmpty { UUID.randomUUID().toString() }).toString()
                if (all.any { it.id == id }) throw IllegalArgumentException("that shop has already been added")
                action.put("id", id)
                all + Shop(id, named(action.getString("name")), DEFAULTS)
            }
            "deleteShop" -> {
                if (all.size == 1) throw IllegalArgumentException("keep at least one shop")
                all - shop(ctx, action.getString("shopId"))
            }
            "save" -> change { s ->
                // "base" is what the page started from; without it, the save always goes through.
                if (action.optJSONArray("base")?.let { parse(it) != s.aisles } == true)
                    throw IllegalArgumentException("someone else changed this shop, so reload the page and try again")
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
        dropOldMaps(ctx)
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

    /** Deletes the photos of shops that have been removed, here or on another Portal. */
    fun dropOldMaps(ctx: Context) {
        val current = shops(ctx).map { mapFile(ctx, it).name }
        ctx.filesDir.listFiles()?.filter { it.name.startsWith("store_map_") && it.name !in current }?.forEach { it.delete() }
    }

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
            val sections = f.sections + current.map { it.name }.filter { it.equals(f.name, ignoreCase = true) }
            Aisle(f.name, (sections.flatMap { left.remove(it)?.words.orEmpty() } + f.words).distinct())
        }
        return placed + left.values
    }

    private fun aisle(name: String, words: String) = Aisle(name, words.split(", "))

    val DEFAULTS = listOf(
        aisle("Fruit & veg", "fruit, vegetable, veg, apple, banana, orange, clementine, satsuma, tangerine, " +
            "nectarine, grapefruit, lemon, lime, grape, berry, strawberry, blueberry, raspberry, blackberry, " +
            "cranberry, cherry, melon, watermelon, mango, pear, peach, plum, fig, kiwi, pineapple, avocado, tomato, " +
            "potato, onion, scallion, garlic, ginger, carrot, parsnip, turnip, swede, broccoli, cauliflower, " +
            "cabbage, brussels sprout, spinach, lettuce, rocket, arugula, salad, cucumber, pepper, chilli, " +
            "jalapeno, courgette, zucchini, aubergine, eggplant, mushroom, celery, leek, kale, collard green, " +
            "sweetcorn, corn on the cob, baby corn, pumpkin, butternut squash, beetroot, radish, asparagus, " +
            "green bean, runner bean, bean sprout, mangetout, snow pea, snap pea, spring onion, coriander, " +
            "cilantro, parsley, mint, basil, okra"),
        aisle("Bakery", "bread, loaf, roll, bun, bagel, wrap, tortilla, pitta, pita, naan, croissant, brioche, " +
            "muffin, crumpet, scone, cake, pie, doughnut, donut, pastry, hot dog bun, hot dog roll, baguette, " +
            "sourdough, pancake"),
        aisle("Meat & fish", "meat, chicken, beef, lamb, pork, bacon, ham, gammon, sausage, chorizo, pepperoni, " +
            "hot dog, mince, steak, turkey, duck, liver, burger, salami, fish, salmon, cod, prawn, shrimp, crab, " +
            "lobster, mackerel, trout, meatball, haddock"),
        aisle("Dairy & eggs", "milk, buttermilk, cheese, butter, yoghurt, yogurt, cream, creme fraiche, " +
            "crème fraîche, half and half, coffee creamer, egg, margarine, cheddar, mozzarella, parmesan, brie, " +
            "halloumi, feta, quiche, custard, oat milk, almond milk, soya milk, coconut yoghurt, hummus, houmous, " +
            "philadelphia, tofu"),
        aisle("Tins & jars", "tinned, canned, tin of, tin tomato, soup, baked bean, bean, chickpea, lentil, " +
            "chopped tomato, crushed tomato, dried tomato, coconut milk, tuna, sardine, spam, olive, pickle, " +
            "pickled onion, gherkin, passata, pasta sauce, tomato puree, tomato paste, pesto"),
        aisle("Pasta, rice & world foods", "pasta, spaghetti, penne, fusilli, macaroni, macaroni cheese, " +
            "mac and cheese, lasagne, lasagna, noodle, ramen, rice, couscous, quinoa, curry paste, soy sauce, taco, " +
            "salsa, poppadom"),
        aisle("Oils, sauces & spices", "oil, vinegar, ketchup, mayonnaise, mayo, mustard, sauce, gravy, stock cube, " +
            "stock, broth, salt, black pepper, ground pepper, spice, seasoning, cumin, turmeric, paprika, cinnamon, " +
            "oregano, thyme, nutmeg, bay leaf, bay leave, chilli powder, curry powder, garlic powder, onion powder, " +
            "chilli flake, ground ginger, herb, dried basil, dried parsley, dressing, salad cream, tahini"),
        aisle("Baking", "flour, cornflour, cornstarch, sugar, baking powder, yeast, vanilla, icing, cocoa, " +
            "cocoa powder, baking soda, bicarbonate of soda, sprinkle, raisin, sultana, ground almond, " +
            "condensed milk, evaporated milk, cake mix, chocolate chip, food colouring"),
        aisle("Breakfast & spreads", "cereal, porridge, oat, oatmeal, granola, muesli, cornflake, corn flake, " +
            "cheerio, rice krispies, weetabix, jam, jelly, honey, marmalade, lemon curd, marmite, peanut butter, " +
            "almond butter, nutella, chocolate spread, maple syrup, syrup"),
        aisle("Snacks & sweets", "crisp, chip, chocolate, sweet, candy, biscuit, digestive, cookie, " +
            "chocolate chip cookie, oreo, cracker, pretzel, popcorn, nut, peanut, cashew, almond, walnut, snack, " +
            "cereal bar, granola bar, rice cake, jaffa cake, cheese puff, marshmallow, haribo, gummy bear, " +
            "fruit pastille, chewing gum"),
        aisle("Drinks", "water, juice, squash, cola, coke, pepsi, sprite, soda, cream soda, lemonade, tonic, tea, " +
            "teabag, coffee, coffee bean, drink, smoothie, hot chocolate, ginger ale, ginger beer, beer, lager, " +
            "cider, wine, prosecco, whisky, rum, fanta, ribena, vodka, gin"),
        aisle("Frozen", "frozen, ice cream, ice, sorbet, popsicle, fish finger, pea, hash brown, french fry, " +
            "tater tot, oven chip, pizza, ice lolly, waffle, nugget"),
        aisle("Household", "toilet roll, loo roll, toilet paper, kitchen roll, paper towel, kitchen towel, tissue, " +
            "washing up liquid, fairy liquid, dish soap, washing powder, detergent, laundry, washing capsule, " +
            "fabric softener, fabric conditioner, dryer sheet, bleach, bin bag, trash bag, garbage bag, " +
            "freezer bag, sandwich bag, ziploc, bin liner, sponge, foil, cling film, plastic wrap, baking paper, " +
            "parchment paper, paper plate, dishwasher, dishwasher tablet, dishwasher salt, cleaner, cleaning, " +
            "cleaning wipe, disinfectant wipe, toilet duck, rubber glove, battery, light bulb, candle, match, " +
            "napkin, cake tin, muffin tin, cupcake case, ice cube tray"),
        aisle("Toiletries & health", "shampoo, conditioner, soap, shower gel, hair gel, body wash, toothpaste, " +
            "toothbrush, floss, deodorant, razor, shaving foam, shaving cream, hand cream, hand wash, " +
            "hand sanitizer, sun cream, suncream, sunscreen, face cream, antiseptic cream, nappy cream, " +
            "moisturiser, face wipe, lip balm, makeup, bath salt, epsom salt, tea tree oil, plaster, band aid, " +
            "paracetamol, ibuprofen, tylenol, calpol, vitamin, cough sweet, cough syrup, mouthwash, cotton wool, " +
            "cotton bud, cotton pad, tampon, sanitary towel, medicine"),
        aisle("Baby & pets", "nappy, diaper, baby wipe, wipe, baby food, formula, baby milk, baby rice, " +
            "baby porridge, baby shampoo, cat food, dog food, puppy food, fish food, bird seed, cat litter, " +
            "pet food, cat milk, cat treat, cat biscuit, dog treat, dog biscuit, dog chew, poo bag"),
    )
}
