package dev.katto.app

import org.junit.Assert.*
import org.junit.Test

class KattoVisualAssetsTest {
    @Test fun identifiesSpecificSubscriptionButNotAmbiguousOrTransfers() {
        assertEquals("netflix", subscriptionFor("NETFLIX.COM", "subscriptions", "expense")?.id)
        assertEquals("spotify", subscriptionFor("SPOTIFY PREMIUM", "other", "expense", true)?.id)
        assertNull(subscriptionFor("APPLE.COM/BILL", "subscriptions", "expense"))
        assertNull(subscriptionFor("NETFLIX", "other", "expense"))
        assertNull(subscriptionFor("ESTORNO NETFLIX", "subscriptions", "expense"))
        assertNull(subscriptionFor("NETFLIX", "subscriptions", "transfer"))
        assertNull(subscriptionFor("NETFLIX SPOTIFY", "subscriptions", "expense"))
    }
    @Test fun catalogAndAnalyticalColorsRemainStable() {
        assertEquals(34, subscriptionCatalog.size)
        assertEquals(34, subscriptionCatalog.map { it.id }.toSet().size)
        assertEquals("netflix", searchSubscriptions("Netflix").single().id)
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
    @Test fun allBundledIconPathsParseBeforeDisplay() {
        val names=listOf("target","flag","dashboard","receipt","calendar","wallet","card","grid","grip","home","food","cart","car","heart","play","health","plane","bag","trend","pig","repeat","chart","bank","sun","moon","eye","eyeoff","plus","left","right","up","down","back","close","check","edit","search","settings","shield","info","download","bell","dots","contactless","delete","upload","tune","arrow-up","arrow-down")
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
