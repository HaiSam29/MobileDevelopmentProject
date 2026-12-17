package com.example.mobiledevelopmentproject.data.location

import android.content.Context

private const val PREFS_NAME = "location_permission"
private const val KEY_HAS_ASKED = "has_asked"
private const val KEY_HAS_ASKED_PRECISE = "has_asked_precise"
private const val KEY_HAD_ANY = "had_any"
private const val KEY_HAD_PRECISE = "had_precise"

// Onthoudt of de klant het venster voor de locatie al eens beantwoord heeft (toegestaan of geweigerd).
// Een venster dat weggetikt werd, telt niet (zie MapViewModel.onPermissionResult).
//
// Waarom nodig? Android zegt niet rechtstreeks "definitief geweigerd". We weten het via
// shouldShowRequestPermissionRationale: false betekent "het venster komt niet meer".
// Maar die is ook false als we nog nooit gevraagd hebben. Met deze vlag houden we die twee uit elkaar.
//
// SharedPreferences: de vlag moet een herstart van de app overleven, en het is maar één boolean.
// Bij uitloggen wissen we hem niet: de toestemming hoort bij de app, niet bij de gebruiker.
class LocationPermissionStore(context: Context) {

    private val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    fun hasAsked(): Boolean = prefs.getBoolean(KEY_HAS_ASKED, false)

    fun markAsked() {
        prefs.edit().putBoolean(KEY_HAS_ASKED, true).apply()
    }

    // Hetzelfde voor de vraag van "Bij benadering" naar "Precies".
    // Apart nodig: na "Bij benadering" is shouldShowRequestPermissionRationale(FINE) ook false,
    // terwijl Android het venster om naar precies te gaan nog wél toont.
    fun hasAskedPrecise(): Boolean = prefs.getBoolean(KEY_HAS_ASKED_PRECISE, false)

    fun markAskedPrecise() {
        prefs.edit().putBoolean(KEY_HAS_ASKED_PRECISE, true).apply()
    }

    // Vergelijkt de toestemming van nu met die van de vorige keer. Is ze intussen ingetrokken (in de
    // instellingen, of "Alleen deze keer" is verlopen), dan mag Android het venster opnieuw tonen.
    // Onze vlaggen kloppen dan niet meer, dus we zetten ze opnieuw.
    //
    // canAskAgain (zie MapViewModel) zegt wat Android van vroeger onthoudt:
    // - false: niets, dus we beginnen alsof er nog nooit gevraagd is ("Altijd vragen" of verlopen).
    // - true: het intrekken telt als een eerste weigering ("Niet toestaan"). Het venster komt nog,
    //   maar een volgende weigering is meteen definitief. hasAsked blijft dan true, zodat we dat merken.
    //
    // Ook dit moet een herstart overleven: Android stopt de app als een toestemming ingetrokken wordt.
    fun onPermissionState(hasAny: Boolean, hasPrecise: Boolean, canAskAgain: Boolean) {
        val lostAny = prefs.getBoolean(KEY_HAD_ANY, false) && !hasAny
        val lostPrecise = prefs.getBoolean(KEY_HAD_PRECISE, false) && !hasPrecise

        val editor = prefs.edit()
        if (lostAny) editor.putBoolean(KEY_HAS_ASKED, canAskAgain)
        // Alles kwijt, of enkel van "Precies" naar "Bij benadering".
        if (lostAny || lostPrecise) editor.putBoolean(KEY_HAS_ASKED_PRECISE, hasAny && canAskAgain)
        editor.putBoolean(KEY_HAD_ANY, hasAny).putBoolean(KEY_HAD_PRECISE, hasPrecise).apply()
    }
}
