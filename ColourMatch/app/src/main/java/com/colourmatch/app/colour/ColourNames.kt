package com.colourmatch.app.colour

/** Human-friendly names for colours, biased towards the words used for clothing. */
object ColourNames {

    data class Named(val name: String, val colour: Int)

    private fun n(name: String, hex: Int) = Named(name, (0xFF shl 24) or hex)

    val palette: List<Named> = listOf(
        // Neutrals
        n("Black", 0x111111),
        n("Charcoal", 0x36454F),
        n("Dark grey", 0x4F4F4F),
        n("Mid grey", 0x808080),
        n("Light grey", 0xBDBDBD),
        n("Silver", 0xD0D2D4),
        n("White", 0xFAFAFA),
        n("Ivory", 0xF6F1E1),
        n("Cream", 0xF2E6C9),
        n("Stone", 0xC9BFAE),
        n("Taupe", 0x8B7D6B),
        // Browns / earth
        n("Beige", 0xD9C7A7),
        n("Tan", 0xC8A47E),
        n("Khaki", 0xB5A67A),
        n("Camel", 0xC19A6B),
        n("Brown", 0x7B5236),
        n("Chocolate brown", 0x4A2C1D),
        n("Rust", 0xA0441E),
        // Blues
        n("Navy", 0x1D2B4A),
        n("Midnight blue", 0x141B33),
        n("Dark blue", 0x203A72),
        n("Royal blue", 0x3557B7),
        n("Cobalt blue", 0x0047AB),
        n("Mid blue", 0x4F7FC0),
        n("Sky blue", 0x87BDE8),
        n("Light blue", 0xB6D0EA),
        n("Slate blue", 0x5A6F8C),
        n("Teal", 0x0F6E70),
        n("Turquoise", 0x3CC3C0),
        // Greens
        n("Bottle green", 0x0E4D32),
        n("Forest green", 0x2E6B34),
        n("Emerald", 0x1C9B5E),
        n("Olive", 0x6B6B2E),
        n("Sage", 0x9CAF88),
        n("Mint", 0xA8E6C1),
        n("Lime", 0x9ACD32),
        // Reds / pinks
        n("Burgundy", 0x6D1A2A),
        n("Wine", 0x5A1F2C),
        n("Maroon", 0x6E1414),
        n("Red", 0xC4161C),
        n("Scarlet", 0xE0301E),
        n("Coral", 0xF27B5E),
        n("Salmon", 0xF0A08C),
        n("Pale pink", 0xF3C9D0),
        n("Pink", 0xE98CA8),
        n("Dusty rose", 0xC08A8F),
        n("Hot pink", 0xE6458B),
        n("Magenta", 0xB0246C),
        // Oranges / yellows
        n("Burnt orange", 0xC25A1C),
        n("Orange", 0xF08A24),
        n("Peach", 0xF7C59F),
        n("Mustard", 0xC9A227),
        n("Gold", 0xD4AF37),
        n("Yellow", 0xF4D03F),
        n("Pale yellow", 0xF7EBA0),
        // Purples
        n("Purple", 0x5E2A84),
        n("Aubergine", 0x3B1E3F),
        n("Plum", 0x6E3466),
        n("Lavender", 0xB7A3D6),
        n("Lilac", 0xC8A2C8),
        n("Violet", 0x7F4FC9),
    )

    fun nameOf(colour: Int): String {
        val lab = ColourMath.toLab(colour)
        return palette.minBy { ColourMath.deltaE2000(lab, ColourMath.toLab(it.colour)) }.name
    }
}
