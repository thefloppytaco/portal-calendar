package com.portal.calendar

/**
 * The sticker shapes (on a 100 by 100 square) and menu icons (24 by 24). Paths only use the
 * absolute commands M L C Q Z, which is all [Art.path] reads.
 */
internal object StickerShapes {
    /** Each shape is drawn in the metal's dark colour, or its light one where [light]. */
    class Part(val path: String, val light: Boolean)
    class Shape(val name: String, vararg val parts: Part)

    private fun dark(path: String) = Part(path, false)
    private fun light(path: String) = Part(path, true)

    val ALL = listOf(
        Shape("Rocket",
            dark("M40 66 Q50 98 60 66 L40 66 Z"),
            dark("M35 50 L19 74 L37 70 L35 50 Z M65 50 L81 74 L63 70 L65 50 Z"),
            dark("M50 8 C67 24 71 44 65 70 L35 70 C29 44 33 24 50 8 Z"),
            light("M41 40 C41 45 45 49 50 49 C55 49 59 45 59 40 C59 35 55 31 50 31 C45 31 41 35 41 40 Z")),
        Shape("Lucky star",
            dark("M50 10 L62 36 L90 40 L69 59 L75 87 L50 73 L25 87 L31 59 L10 40 L38 36 L50 10 Z"),
            light("M37 51 C37 53.2 38.8 55 41 55 C43.2 55 45 53.2 45 51 C45 48.8 43.2 47 41 47 C38.8 47 37 48.8 37 51 Z M55 51 C55 53.2 56.8 55 59 55 C61.2 55 63 53.2 63 51 C63 48.8 61.2 47 59 47 C56.8 47 55 48.8 55 51 Z M39 60 Q50 74 61 60 Q50 66 39 60 Z")),
        Shape("Fish",
            dark("M12 50 Q38 16 70 45 L90 28 L90 74 L70 57 Q38 86 12 50 Z"),
            light("M50 31 Q58 50 50 69 L59 65 Q66 50 59 36 L50 31 Z"),
            light("M26 46 C26 48.8 28.2 51 31 51 C33.8 51 36 48.8 36 46 C36 43.2 33.8 41 31 41 C28.2 41 26 43.2 26 46 Z")),
        Shape("Rainbow",
            dark("M10 72 C10 49.9 27.9 32 50 32 C72.1 32 90 49.9 90 72 L10 72 Z"),
            light("M18 72 C18 54.3 32.3 40 50 40 C67.7 40 82 54.3 82 72 L18 72 Z"),
            dark("M26 72 C26 58.7 36.7 48 50 48 C63.3 48 74 58.7 74 72 L26 72 Z"),
            light("M34 72 C34 63.2 41.2 56 50 56 C58.8 56 66 63.2 66 72 L34 72 Z"),
            dark("M42 72 C42 67.6 45.6 64 50 64 C54.4 64 58 67.6 58 72 L42 72 Z"),
            light("M6 72 C6 77.5 10.5 82 16 82 C21.5 82 26 77.5 26 72 C26 66.5 21.5 62 16 62 C10.5 62 6 66.5 6 72 Z M20 76 C20 80.4 23.6 84 28 84 C32.4 84 36 80.4 36 76 C36 71.6 32.4 68 28 68 C23.6 68 20 71.6 20 76 Z M74 72 C74 77.5 78.5 82 84 82 C89.5 82 94 77.5 94 72 C94 66.5 89.5 62 84 62 C78.5 62 74 66.5 74 72 Z M64 76 C64 80.4 67.6 84 72 84 C76.4 84 80 80.4 80 76 C80 71.6 76.4 68 72 68 C67.6 68 64 71.6 64 76 Z")),
        Shape("Cat",
            dark("M23 48 L23 14 L47 30 L23 48 Z M77 48 L77 14 L53 30 L77 48 Z"),
            dark("M19 56 C19 73.1 32.9 87 50 87 C67.1 87 81 73.1 81 56 C81 38.9 67.1 25 50 25 C32.9 25 19 38.9 19 56 Z"),
            light("M34 53 C34 55.8 36.2 58 39 58 C41.8 58 44 55.8 44 53 C44 50.2 41.8 48 39 48 C36.2 48 34 50.2 34 53 Z M56 53 C56 55.8 58.2 58 61 58 C63.8 58 66 55.8 66 53 C66 50.2 63.8 48 61 48 C58.2 48 56 50.2 56 53 Z"),
            light("M44 63 L56 63 L50 70 L44 63 Z")),
        Shape("Planet",
            dark("M23 50 C23 64.9 35.1 77 50 77 C64.9 77 77 64.9 77 50 C77 35.1 64.9 23 50 23 C35.1 23 23 35.1 23 50 Z"),
            light("M35 40 C35 43.3 37.7 46 41 46 C44.3 46 47 43.3 47 40 C47 36.7 44.3 34 41 34 C37.7 34 35 36.7 35 40 Z M56 46 C56 48.2 57.8 50 60 50 C62.2 50 64 48.2 64 46 C64 43.8 62.2 42 60 42 C57.8 42 56 43.8 56 46 Z"),
            dark("M6 64 Q30 86 94 36 Q96 26 80 30 Q88 36 56 56 Q24 72 20 58 Q4 58 6 64 Z")),
        Shape("Dinosaur",
            dark("M22 52 L26 36 L37 48 L22 52 Z M38 47 L42 31 L52 38 L38 47 Z"),
            dark("M10 76 Q8 50 36 48 Q48 46 51 30 Q54 14 70 14 Q90 14 90 29 Q90 39 75 39 Q73 60 69 80 L58 80 L58 66 L37 66 L37 80 L26 80 L26 70 Q18 70 10 76 Z"),
            light("M69 25 C69 27.2 70.8 29 73 29 C75.2 29 77 27.2 77 25 C77 22.8 75.2 21 73 21 C70.8 21 69 22.8 69 25 Z")),
        Shape("Crown",
            dark("M14 32 L33 50 L50 16 L67 50 L86 32 L79 82 L21 82 L14 32 Z"),
            dark("M23 70 L77 70 L79 82 L21 82 L23 70 Z"),
            light("M44 58 C44 61.3 46.7 64 50 64 C53.3 64 56 61.3 56 58 C56 54.7 53.3 52 50 52 C46.7 52 44 54.7 44 58 Z"),
            dark("M29 61 C29 63.2 30.8 65 33 65 C35.2 65 37 63.2 37 61 C37 58.8 35.2 57 33 57 C30.8 57 29 58.8 29 61 Z M63 61 C63 63.2 64.8 65 67 65 C69.2 65 71 63.2 71 61 C71 58.8 69.2 57 67 57 C64.8 57 63 58.8 63 61 Z")))

    /** A gem is facets in four tones of its colour, 0 the lightest. */
    val ROUND = listOf(2 to "M30 16 L70 16 L92 42 L50 92 L8 42 L30 16 Z",
        1 to "M30 16 L36 42 L8 42 L30 16 Z",
        0 to "M30 16 L70 16 L64 42 L36 42 L30 16 Z",
        1 to "M36 42 L64 42 L50 92 L36 42 Z",
        3 to "M64 42 L92 42 L50 92 L64 42 Z")
    val STEP = listOf(2 to "M32 8 L68 8 L88 28 L88 72 L68 92 L32 92 L12 72 L12 28 L32 8 Z",
        1 to "M32 8 L68 8 L60 26 L40 26 L32 8 Z",
        1 to "M12 28 L28 38 L28 62 L12 72 L12 28 Z",
        3 to "M68 92 L32 92 L40 74 L60 74 L68 92 Z",
        3 to "M88 28 L88 72 L72 62 L72 38 L88 28 Z",
        0 to "M40 26 L60 26 L72 38 L72 62 L60 74 L40 74 L28 62 L28 38 L40 26 Z")
}

/** Menu icons, drawn as lines. */
internal object KidsIcons {
    const val HOME = "M4 11 L12 4 L20 11 L20 19 C20 19.6 19.6 20 19 20 L15 20 L15 14 L9 14 L9 20 L5 20 C4.4 20 4 19.6 4 19 L4 11 Z"
    const val CALENDAR = "M6 5 L18 5 C19.1 5 20 5.9 20 7 L20 18 C20 19.1 19.1 20 18 20 L6 20 C4.9 20 4 19.1 4 18 L4 7 C4 5.9 4.9 5 6 5 Z M4 10 L20 10 M8 3 L8 7 M16 3 L16 7"
    const val STAR = "M12 4 L14.5 9 L20 9.8 L16 13.7 L16.9 19.2 L12 16.6 L7.1 19.2 L8 13.7 L4 9.8 L9.5 9 L12 4 Z"
    const val TICK = "M5 12.5 L9.5 17 L19 7.5"
    const val LIST = "M9 6 L20 6 M9 12 L20 12 M9 18 L20 18 M4 6 L4 6 M4 12 L4 12 M4 18 L4 18"
    const val MEALS = "M7 3 L7 21 M4 3 L4 8 C4 9.7 5.3 11 7 11 C8.7 11 10 9.7 10 8 L10 3 M17 21 L17 14 M17 14 C13 12 14 4 17 3 L17 14 Z"
    const val SETTINGS = "M9 12 C9 13.7 10.3 15 12 15 C13.7 15 15 13.7 15 12 C15 10.3 13.7 9 12 9 C10.3 9 9 10.3 9 12 Z M12 3 L12 6 M12 18 L12 21 M3 12 L6 12 M18 12 L21 12 M5.6 5.6 L7.8 7.8 M16.2 16.2 L18.4 18.4 M18.4 5.6 L16.2 7.8 M7.8 16.2 L5.6 18.4"
    const val MIC = "M12 3 L12 3 C13.7 3 15 4.3 15 6 L15 11 C15 12.7 13.7 14 12 14 L12 14 C10.3 14 9 12.7 9 11 L9 6 C9 4.3 10.3 3 12 3 Z M5 11 C5 14.9 8.1 18 12 18 C15.9 18 19 14.9 19 11 M12 18 L12 21"
    const val PLUS = "M12 5 L12 19 M5 12 L19 12"
    const val ROUTINE = "M4 7 L6 9 L9 5 M4 17 L6 19 L9 15 M13 7 L20 7 M13 17 L20 17"
    const val BACK = "M15 5 L8 12 L15 19"
    const val FORWARD = "M9 5 L16 12 L9 19"
    const val MORE = "M5 12 L5 12 M12 12 L12 12 M19 12 L19 12"
    const val CLOSE = "M6 6 L18 18 M18 6 L6 18"
}
