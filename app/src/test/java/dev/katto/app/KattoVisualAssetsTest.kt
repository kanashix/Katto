package dev.katto.app

import androidx.compose.ui.graphics.vector.VectorGroup
import org.junit.Assert.*
import org.junit.Test

class KattoVisualAssetsTest {
    @Test fun opticalOffsetsMatchTheApprovedPreview() {
        val expected = mapOf(
            "edit" to (0f to -0.5f),
            "delete" to (0f to 0.25f),
            "moon" to (0.5f to -0.5f),
            "download" to (0f to -0.75f),
            "chart" to (-0.5f to -0.5f),
            "upload" to (0f to -0.75f),
            "bank" to (0f to -0.5f),
            "home" to (0f to -0.5f),
            "cart" to (0.75f to -0.25f),
            "plane" to (0f to -0.75f),
        )
        val actual = solarLinearPaths.keys.mapNotNull { name ->
            val icon = kattoIconVector(name)
            assertEquals(24f, icon.viewportWidth, 0f)
            assertEquals(24f, icon.viewportHeight, 0f)
            val artwork = icon.root[0] as? VectorGroup
            val translation = (artwork?.translationX ?: 0f) to (artwork?.translationY ?: 0f)
            (name to translation).takeUnless { translation == (0f to 0f) }
        }.toMap()
        assertEquals(expected, actual)
    }

    @Test fun identifiesSpecificSubscriptionButNotAmbiguousOrTransfers() {
        assertEquals("netflix", subscriptionFor("NETFLIX.COM", "subscriptions", "expense")?.id)
        assertEquals("spotify", subscriptionFor("SPOTIFY PREMIUM", "other", "expense", true)?.id)
        assertNull(subscriptionFor("APPLE.COM/BILL", "subscriptions", "expense"))
        assertNull(subscriptionFor("NETFLIX", "other", "expense"))
        assertNull(subscriptionFor("ESTORNO NETFLIX", "subscriptions", "expense"))
        assertNull(subscriptionFor("NETFLIX", "subscriptions", "transfer"))
        assertNull(subscriptionFor("NETFLIX SPOTIFY", "subscriptions", "expense"))
    }

    @Test fun bankServiceBrandIconDoesNotChangeFinancialClassification() {
        assertNull(subscriptionFor("Google One", "bank-services", "expense"))
        assertEquals("googleone", subscriptionVisualFor("Google One", "bank-services", "expense")?.id)
        assertEquals("googleone", subscriptionVisualFor("GOOGLE *GOOGLE ONE", "bank-services", "expense")?.id)
        assertNull(subscriptionVisualFor("GOOGLE ONE", "bank-services", "transfer"))
        assertNull(subscriptionVisualFor("ESTORNO GOOGLE ONE", "bank-services", "expense"))
        assertNull(subscriptionVisualFor("Google One", "bank-fees", "expense"))
    }

    @Test fun ledgerRowsUseIconsThatMatchTheirFinancialCategory() {
        assertEquals("receipt", ledgerEntryIcon("bank-fees", "expense", false))
        assertEquals("card", ledgerEntryIcon(BankLedger.CARD_PAYMENT, "transfer", true))
        assertEquals("bag", ledgerEntryIcon("bank-shopping", "expense", false))
        assertEquals("cloud", ledgerEntryIcon("bank-services", "expense", false))
        assertEquals("repeat", ledgerEntryIcon(BankLedger.OWN_TRANSFER, "transfer", false))
        assertEquals("down", ledgerEntryIcon("bank-salary", "income", false))
    }

    @Test fun keylineIconsPreserveTheCategoryAndTransactionMeaning() {
        val choices = categoryIconChoices.map { (key, _) -> keylineCategorySymbol(key, "") }
        assertEquals(choices.size, choices.toSet().size)
        assertTrue(choices.all { keylineIconVector(it).root.size > 0 })
        assertEquals("utensils", keylineCategorySymbol("shopping-cart", "food"))
        assertEquals("more-horizontal", keylineCategorySymbol("category", "other"))

        val symbols = mapOf(
            "bank-fees" to "receipt",
            "bank-services" to "cloud",
            "bank-shopping" to "shopping-bag",
            BankLedger.CARD_PAYMENT to "credit-card",
            BankLedger.OWN_TRANSFER to "repeat",
        )
        symbols.forEach { (id, expected) ->
            val entry = Entry(title = "Teste", amount = 100, date = "2026-12-01", category = id,
                kind = if (id == BankLedger.OWN_TRANSFER) "transfer" else "expense")
            val category = BankLedger.categories.firstOrNull { it.id == id }
            val symbol = keylineLedgerSymbol(entry, category)
            assertEquals(expected, symbol)
            assertTrue(keylineIconVector(symbol).root.size > 0)
        }
    }

    @Test fun catalogAndAnalyticalColorsRemainStable() {
        assertEquals(46, subscriptionCatalog.size)
        assertEquals(subscriptionCatalog.size, subscriptionCatalog.map { it.id }.toSet().size)
        assertTrue(subscriptionCatalog.all { it.hasIcon })
        assertEquals("netflix", searchSubscriptions("Netflix").single().id)
        assertEquals("protondrive", searchSubscriptions("Proton Drive").single().id)
        assertEquals("claude", subscriptionFor("ANTHROPIC CLAUDE", "subscriptions", "expense")?.id)
        assertEquals("audible", subscriptionVisualFor("AUDIBLE", "bank-services", "expense")?.id)
        assertNull(subscriptionVisualFor("AMAZON", "bank-services", "expense"))
        assertTrue(searchSubscriptions("qqqzzzz").isEmpty())
        assertEquals(6, listOf("home","leisure","food","health","transport","subscriptions").map{categoryChartColor(it,true)}.toSet().size)
        assertEquals(6, listOf("home","leisure","food","health","transport","subscriptions").map{categoryChartColor(it,false)}.toSet().size)
        assertEquals(categoryChartColor("custom-id",true),categoryChartColor("custom-id",true))
    }
    @Test fun legacyStoredColorsMapWithoutChangingValues() {
        assertEquals("#F22F16",paletteHex("#04704E"))
        assertEquals("#E2E7EA",paletteHex("#FFF3C3"))
        assertEquals("#3F3F3F",paletteHex("#DEE9E3"))
        assertEquals("#0A0A11",paletteHex("#032F32"))
    }
    @Test fun categoryPickerUsesADistinctIconForEveryChoice() {
        val icons = categoryIconChoices.map { (key, _) -> categoryIcon(key) }
        assertEquals(categoryIconChoices.size, icons.map { it.name }.toSet().size)
        assertTrue(icons.all { it.name != "grid" && it.root.size > 0 })
        assertEquals("personal", categoryIcon(CategoryStyles.defaultIcon("personal-spending")).name)
    }

    @Test fun allBundledIconPathsParseBeforeDisplay() {
        val names=listOf("cloud","target","flag","dashboard","receipt","calendar","wallet","card","grid","grip","home","food","cart","car","heart","play","health","plane","bag","trend","pig","repeat","chart","bank","sun","moon","eye","eyeoff","plus","left","right","up","down","back","close","clock","check","edit","search","settings","shield","info","download","bell","dots","contactless","delete","upload","tune","arrow-up","arrow-down")
        assertEquals(names.toSet(), solarLinearPaths.keys)
        names.forEach { name ->
            val icon = kattoIconVector(name)
            assertEquals(name, icon.name)
            assertTrue("Paths for $name", icon.root.size > 0)
        }
        assertSame(kattoIconVector("grid"), kattoIconVector("unknown"))
        subscriptionCatalog.flatMap { it.paths }.forEach { path -> assertTrue(androidx.compose.ui.graphics.vector.PathParser().parsePathString(path).toNodes().isNotEmpty()) }
    }

}
