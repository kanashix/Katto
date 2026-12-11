package dev.katto.app

/** Keeps existing category and screen identifiers on Katto's shared Solar icon family. */
private val iconAliases = mapOf(
    "utensils" to "food",
    "house" to "home",
    "shopping-cart" to "cart",
    "briefcase-medical" to "health",
    "gamepad" to "gamepad",
    "shopping-bag" to "bag",
    "repeat" to "repeat",
    "check" to "check",
    "info" to "info",
    "wallet" to "wallet",
    "plane" to "plane",
    "book-open" to "school",
    "paw-print" to "pets",
    "coffee" to "coffee",
    "user" to "personal",
    "more-horizontal" to "dots",
    "chevron-right" to "right",
    "plus" to "plus",
    "credit-card" to "card",
    "receipt" to "receipt",
    "shield-check" to "shield",
    "search" to "search",
    "grip-horizontal" to "grip",
    "arrow-up" to "arrow-up",
    "arrow-down" to "arrow-down",
    "cloud" to "cloud",
    "car" to "car",
)

internal fun keylineIconVector(symbol: String) =
    kattoIconVector(iconAliases[symbol] ?: "grid")
