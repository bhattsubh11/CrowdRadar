package com.peopleradar.logger.core

data class BatteryHint(val brand: String, val steps: List<String>)

/**
 * Where each brand hides the settings that stop it killing background apps.
 * Menu names move between OS versions, so these are pointers, not exact paths.
 */
fun batteryHintFor(manufacturer: String): BatteryHint = when (manufacturer.lowercase()) {
    "xiaomi", "redmi", "poco" -> BatteryHint(
        "Xiaomi / Redmi / POCO",
        listOf(
            "Settings > Apps > Manage apps > Radar Logger > Battery saver > No restrictions",
            "In the same screen, turn on Autostart",
            "In recent apps, long-press Radar Logger and lock it",
        ),
    )
    "vivo", "iqoo" -> BatteryHint(
        "Vivo / iQOO",
        listOf(
            "Settings > Battery > Background power consumption management > Radar Logger > Allow",
            "Settings > Apps > Autostart > allow Radar Logger",
        ),
    )
    "oppo", "realme" -> BatteryHint(
        "Oppo / Realme",
        listOf(
            "Settings > Apps > App management > Radar Logger > Battery usage",
            "Turn on Allow background activity and Allow auto-launch",
        ),
    )
    "oneplus" -> BatteryHint(
        "OnePlus",
        listOf("Settings > Apps > Radar Logger > Battery usage > Allow background activity"),
    )
    "samsung" -> BatteryHint(
        "Samsung",
        listOf(
            "Settings > Apps > Radar Logger > Battery > Unrestricted",
            "Settings > Battery > Background usage limits: keep Radar Logger out of sleeping apps",
        ),
    )
    else -> BatteryHint(
        manufacturer.replaceFirstChar { it.uppercase() },
        listOf("Settings > Apps > Radar Logger > App battery usage > Unrestricted / allow background usage"),
    )
}
