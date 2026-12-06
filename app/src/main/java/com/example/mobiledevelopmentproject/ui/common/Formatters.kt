package com.example.mobiledevelopmentproject.ui.common

import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

// Gedeelde opmaak voor bedragen, afstanden en uren.
// Gebruikt door de lijst (BagCard) en het pakketdetail, zo zien ze er overal hetzelfde uit.

// Belgische notatie: een komma als decimaalteken, ook als het toestel in het Engels staat.
private val BelgianLocale = Locale.forLanguageTag("nl-BE")

// 0.42 wordt "0,4". De eenheid (km) staat in strings.xml.
fun formatDistance(distanceKm: Double): String {
    return String.format(BelgianLocale, "%.1f", distanceKm)
}

// 3.99 wordt "3,99". Het euroteken staat in strings.xml.
fun formatPrice(price: Double): String {
    return String.format(BelgianLocale, "%.2f", price)
}

// SimpleDateFormat en Calendar, want java.time werkt pas vanaf Android 8 (API 26) en minSdk is 24.
fun formatTime(date: Date): String {
    return SimpleDateFormat("HH:mm", Locale.ROOT).format(date)
}

fun formatDate(date: Date): String {
    return SimpleDateFormat("dd/MM", Locale.ROOT).format(date)
}

fun isToday(date: Date): Boolean {
    val today = Calendar.getInstance()
    val day = Calendar.getInstance().apply { time = date }
    return today.get(Calendar.YEAR) == day.get(Calendar.YEAR) &&
        today.get(Calendar.DAY_OF_YEAR) == day.get(Calendar.DAY_OF_YEAR)
}
