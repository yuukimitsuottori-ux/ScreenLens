package com.screenlens

data class Lang(val code: String, val name: String, val ocr: Boolean)

object Languages {
    /** ocr = true -> bisa dibaca OCR (aksara Latin + Mandarin/Jepang/Korea). */
    val all = listOf(
        Lang("en", "Inggris", true),
        Lang("id", "Indonesia", true),
        Lang("ja", "Jepang", true),
        Lang("ko", "Korea", true),
        Lang("zh", "Mandarin", true),
        Lang("es", "Spanyol", true),
        Lang("fr", "Prancis", true),
        Lang("de", "Jerman", true),
        Lang("pt", "Portugis", true),
        Lang("it", "Italia", true),
        Lang("nl", "Belanda", true),
        Lang("tr", "Turki", true),
        Lang("vi", "Vietnam", true),
        Lang("ru", "Rusia", false),
        Lang("ar", "Arab", false),
        Lang("hi", "Hindi", false),
        Lang("th", "Thai", false),
    )

    val sources: List<Lang> get() = all.filter { it.ocr }

    fun name(code: String): String =
        if (code == "auto") "Deteksi otomatis" else all.firstOrNull { it.code == code }?.name ?: code
}
