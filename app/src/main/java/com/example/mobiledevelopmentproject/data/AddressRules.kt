package com.example.mobiledevelopmentproject.data

// Kleine regels over adressen, zonder Android of netwerk: makkelijk te testen.
// Gebruikt door MyStoreViewModel bij "Toon op kaart" en bij opslaan.

// Een Belgische postcode: precies 4 cijfers, van 1000 tot 9999.
// "0999" heeft wel 4 cijfers, maar ligt onder 1000, dus ook fout.
fun isValidBelgianPostcode(postcode: String): Boolean {
    val text = postcode.trim()
    return text.length == 4 && text.all { it.isDigit() } && text.toInt() >= 1000
}

// Voorloopnullen in een getal: één of meer nullen aan het begin van een woord, gevolgd door een cijfer.
// "039" -> "39", "039B" -> "39B". Een losse "0" blijft staan (er volgt geen cijfer meer).
private val LEADING_ZEROS = Regex("""(?<=^|\s)0+(?=\d)""")

// Haalt voorloopnullen uit het huisnummer: "Ringlaan 039B" -> "Ringlaan 39B".
// Ook dubbele spaties en spaties aan de randen verdwijnen.
fun cleanStreet(street: String): String {
    val words = street.trim().split(Regex("""\s+""")).joinToString(" ")
    return words.replace(LEADING_ZEROS, "")
}
