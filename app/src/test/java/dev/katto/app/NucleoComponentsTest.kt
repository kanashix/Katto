package dev.katto.app

import android.graphics.Bitmap
import android.graphics.Canvas
import android.os.Looper
import android.provider.Settings
import android.view.View
import android.view.ViewGroup
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsOwner
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import java.io.File
import java.time.LocalDate
import java.time.YearMonth
import java.util.concurrent.TimeUnit
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import org.robolectric.shadows.ShadowDialog

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "w390dp-h820dp-mdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class NucleoComponentsTest {
    private var reducedMotion = false
    private val month = YearMonth.now()
    private val date = month.atDay(1).toString()
    private val home = Entry(id = "home-test", title = "Aluguel", amount = 145000, kind = "expense", date = date, category = "home")
    private val food = Entry(id = "food-test", title = "Feira do mês", amount = 38000, kind = "expense", date = date, category = "food", paid = true)
    private val income = Entry(id = "income-test", title = "Salário", amount = 520000, kind = "income", date = date, category = "income", paid = true)
    private val card = Card(id = "card-test", name = "Cartão do dia a dia", limit = 0, closingDay = 5, dueDay = 10,
        color = AppearanceTone.TINTED.key, texture = CardTexture.DOTS)
    private val purchase = home.copy(id = "purchase-test", title = "Fones de ouvido", amount = 8970, cardId = card.id,
        date = month.atDay(10).toString(), purchaseDate = month.minusMonths(1).atDay(16).toString(),
        purchaseId = "series-test", installment = 1, installmentCount = 3)
    private val book = Recurring("sub-test", "Google One", 12000, "expense", "subscriptions", 24, subscription = true,
        startMonth = month.toString(), annual = true, payment = SubscriptionPayment.PIX)
    private val snapshot = Snapshot(
        entries = listOf(home, food, income, purchase), cards = listOf(card), recurring = listOf(book),
        categories = listOf(Category("home", "Moradia"), Category("food", "Alimentação"), Category("subscriptions", "Assinaturas")),
        bankBalance = 232890, investments = listOf(Investment(name = "Tesouro Selic", contributed = 100000, current = 113285)),
    )

    @Test fun categoryLegendOpensMatchingMonthAndFilterInBothModes() = checkCategoryFilter()

    @Test fun savedCardAndCategoryAppearancesRenderInBothModes() {
        val savedColors = listOf("#04704E", "#FFF3C3", "#DEE9E3", "#032F32")
        val names = listOf("Tingida", "Elevada", "Neutra", "Inversa")
        val saved = snapshot.copy(
            cards = savedColors.zip(names).mapIndexed { index, (color, name) ->
                card.copy(id = "card-$index", name = name, color = color)
            },
            categories = savedColors.zip(names).mapIndexed { index, (color, name) ->
                Category("category-$index", name, color, index)
            },
        )
        for (mode in listOf(ThemeMode.LIGHT, ThemeMode.DARK)) {
            withScreen(mode, "b1-cartoes", content = { CardsScreen(saved, month, {}, {}, {}, { _, _ -> }, {}, {}, {}) })
            withScreen(mode, "b1-categorias", content = { CategoriesScreen(saved, {}, {}, { _, _ -> }) })
        }
    }

    @Test fun appearanceEditorsSelectAndPreserveSavedTonesInBothModes() {
        val savedCard = card.copy(color = "#032f32")
        val savedCategory = Category("home", "Moradia", color = "#DEE9E3")
        for (mode in listOf(ThemeMode.LIGHT, ThemeMode.DARK)) {
            var savedCardColor: String? = null
            withScreen(mode, "editar-cartao", content = {
                Text("Configurações")
                CardForm(savedCard, {}) { savedCardColor = it.color }
            }) {
                val sheet = appearanceSheet()
                assertTrue(sheet.nodes().any { "Inversa, selecionada" in it.labels() })
                capture(sheet, mode, "b1-editar-cartao")
                sheet.press("Salvar")
                assertEquals(savedCard.color, savedCardColor)
            }

            var savedCategoryColor: String? = null
            withScreen(mode, "editar-categoria", content = {
                Text("Configurações")
                CategoryForm(savedCategory, {}) { _, color, _, _ -> savedCategoryColor = color }
            }) {
                val sheet = appearanceSheet()
                assertTrue(sheet.nodes().any { "Neutra, selecionada" in it.labels() })
                sheet.press("Salvar")
                assertEquals(savedCategory.color, savedCategoryColor)

                val scroller = sheet.nodes().first { it.config.getOrNull(SemanticsActions.ScrollBy) != null }
                assertTrue(requireNotNull(scroller.config[SemanticsActions.ScrollBy].action).invoke(0f, 1800f))
                settle(sheet)
                capture(sheet, mode, "b1-editar-categoria")
                sheet.press("Tingida")
                settle(sheet)
                sheet.press("Salvar")
                assertEquals(AppearanceTone.TINTED.key, savedCategoryColor)
            }
        }
    }

    private fun appearanceSheet(): View {
        val window = checkNotNull(ShadowDialog.getLatestDialog().window)
        settle(window.decorView)
        return checkNotNull(window.findViewById<View>(android.R.id.content))
    }

    @Test fun balanceVisibilityPersistsWithoutExposingValuesInBothThemes() {
        val context = RuntimeEnvironment.getApplication()
        val demo = snapshot.copy(goals = listOf(Goal(name = "Reserva", target = 100000, saved = 50000)))
        val content: @Composable () -> Unit = { Overview(demo, month, {}, {}, widgets = listOf("accounts")) }
        val labels = listOf("Saldo manual realizado hoje", "Saldo bancário", "Seu dinheiro")
        for (mode in listOf(ThemeMode.LIGHT, ThemeMode.DARK)) {
            ThemeSettings.saveBalancesHidden(context, false)
            try {
                withScreen(mode, "saldos-visiveis", content = content) { root ->
                    assertTrue(root.nodes().any { money(232890) in it.labels() })
                    capture(root, mode, "saldos-visiveis")
                    root.press("Ocultar saldos")
                    assertTrue(ThemeSettings.balancesHidden(context))
                }
                withScreen(mode, "saldos-ocultos", content = content) { root ->
                    val rendered = root.nodes().flatMap { it.labels().asSequence() }.toList()
                    assertTrue(labels.all { it in rendered })
                    assertTrue("Mostrar saldos" in rendered)
                    assertTrue(rendered.count { it == "Saldo oculto" } >= 6)
                    assertFalse(rendered.any { "R$" in it })
                    val eye = root.nodes().first {
                        "Mostrar saldos" in it.labels() && it.config.getOrNull(SemanticsActions.OnClick) != null
                    }
                    assertTrue(eye.touchBoundsInRoot.width >= 48 && eye.touchBoundsInRoot.height >= 48)
                    assertEquals("Saldos ocultos", eye.config.getOrNull(SemanticsProperties.StateDescription))
                    capture(root, mode, "saldos-ocultos")
                    root.press("Mostrar saldos")
                    assertFalse(ThemeSettings.balancesHidden(context))
                }
                withScreen(mode, "saldos-restaurados", content = content) { root ->
                    assertTrue(root.nodes().any { money(232890) in it.labels() })
                }
            } finally {
                ThemeSettings.saveBalancesHidden(context, false)
            }
        }
    }

    @Test fun projectedBalanceDisplaysAChevronInBothThemes() {
        for (mode in listOf(ThemeMode.LIGHT, ThemeMode.DARK)) {
            withScreen(mode, "saldo-previsto", content = {
                Overview(snapshot, month, {}, {}, widgets = listOf("upcoming"))
            }) { root ->
                val tile = root.nodes().first {
                    it.config.getOrNull(SemanticsActions.OnClick)?.label == "Como foi calculado o saldo previsto?"
                }
                val bounds = tile.boundsInRoot
                val x = bounds.right.toInt() - 24
                val y = bounds.top.toInt() + 8
                val bitmap = Bitmap.createBitmap(root.width, root.height, Bitmap.Config.ARGB_8888)
                try {
                    root.draw(Canvas(bitmap))
                    val pixels = IntArray(16 * 16)
                    bitmap.getPixels(pixels, 0, 16, x, y, 16, 16)
                    assertTrue("$mode: closed chevron is visible", pixels.toSet().size > 2)
                } finally {
                    bitmap.recycle()
                }
            }
        }
    }

    private fun checkCategoryFilter() {
        for (mode in listOf(ThemeMode.LIGHT, ThemeMode.DARK)) {
            var selected: String? = null
            withScreen(mode, "categorias", content = {
                Column(Modifier.padding(Space.lg)) { SpendingChart(snapshot, month) { selected = it } }
            }) { root ->
                capture(root, mode, "categorias")
                root.press("Moradia")
            }
            assertEquals("home", selected)
            withScreen(mode, "extrato", content = {
                Ledger(snapshot, month, null, null, false, mapOf("Banco de exemplo" to "2026-12-08T12:41:00Z"),
                    {}, null, {}, {}, spendingCategory = selected, onEntry = {})
            }) { root ->
                capture(root, mode, "extrato")
                val labels = root.nodes().flatMap { it.labels().asSequence() }.toSet()
                assertTrue(labels.any { "Moradia" in it })
                assertTrue("Aluguel should be visible after filtering: $labels", "Aluguel" in labels)
                assertFalse("Feira do mês" in labels)
            }
        }
    }

    @Test fun appearanceControlsKeepTheModeAndPaletteIndependent() = checkAppearance()

    private fun checkAppearance() {
        withScreen(ThemeMode.LIGHT, "aparencia", content = {
            Column(Modifier.padding(Space.lg)) { AppearanceSettings() }
        }) { root ->
            root.press("Maré")
            settle(root)
            root.press("Escuro")
            settle(root)
            assertEquals(ThemePalette.MARE, ThemeSettings.readPalette(root.context))
            assertEquals(ThemeMode.DARK, ThemeSettings.read(root.context))
            root.press("Claro")
            settle(root)
            assertEquals(ThemePalette.MARE, ThemeSettings.readPalette(root.context))
        }
        for (mode in listOf(ThemeMode.LIGHT, ThemeMode.DARK)) {
            withScreen(mode, "aparencia", palette = ThemePalette.MARE, content = {
                Column(Modifier.padding(Space.lg)) { AppearanceSettings() }
            }) { root ->
                assertTrue(root.nodes().any { "Maré" in it.labels() && it.config.getOrNull(SemanticsProperties.Selected) == true })
                capture(root, mode, "aparencia")
            }
        }
    }

    @Test fun renderScreensWithNormalMotion() = checkScreens()

    @Test fun reducedMotionKeepsBothThemesAndTheSameContent() {
        reducedMotion = true
        checkCategoryFilter()
        checkAppearance()
        checkScreens()
    }

    private fun checkScreens() {
        for (mode in listOf(ThemeMode.LIGHT, ThemeMode.DARK)) {
            withScreen(mode, "resumo", content = { Overview(snapshot, month, {}, {}, widgets = listOf("upcoming")) })
            withScreen(mode, "agenda", content = { CalendarScreen(snapshot, month) {} })
            withScreen(mode, "cartoes", content = { CardsScreen(snapshot, month, {}, {}, {}, { _, _ -> }, {}, {}, {}) })
            withScreen(mode, "fatura", content = {
                Column(Modifier.padding(Space.lg)) {
                    CardInvoiceSummary(Finance.CardInvoice(listOf(purchase), purchase.amount, null), month.atDay(10))
                    EntryRow(purchase, snapshot, isPending = true, showDate = false, installmentSummary = "Parcela 1 de 3") {}
                }
            }) { root ->
                val labels = root.nodes().flatMap { it.labels().asSequence() }.toSet()
                assertTrue(labels.any { "0%" in it && "fatura paga" in it })
                assertTrue(labels.any { "Compra em" in it && LocalDate.parse(purchase.purchaseDate).displayDate() in it })
                assertTrue(labels.any { "Parcela 1 de 3" in it })
                capture(root, mode, "fatura")
            }
            withScreen(mode, "assinaturas", content = { RecurringScreen(snapshot, true, month, {}, {}, {}, {}, {}) })
            withScreen(mode, "cofrinho", content = {
                Column(Modifier.padding(Space.lg)) {
                    GoalProgressCard(Goal(name = "Reserva de emergência", target = 600000, saved = 235000,
                        targetDate = LocalDate.now().plusMonths(6).toString()), {}, {})
                }
            })
            withScreen(mode, "investimentos", content = { InvestmentsScreen(snapshot, {}, {}) })
            val pair = DuplicatePair(BankTransactionKey("test-bank", "test-transaction"), home.id)
            withScreen(mode, "avisos", content = {
                DuplicateNotifications(emptyList(), true, null, false,
                    OpenFinanceStore.DuplicateUndo(pair, null, null, true), {}, { _, _ -> })
            }) { root ->
                assertTrue(root.nodes().any { "Desfazer" in it.labels() })
                capture(root, mode, "avisos")
            }
        }
    }

    private fun withScreen(
        mode: ThemeMode, name: String, palette: ThemePalette = ThemePalette.ORIGINAL,
        content: @Composable () -> Unit, inspect: ((View) -> Unit)? = null,
    ) {
        val controller = Robolectric.buildActivity(ComponentActivity::class.java).setup()
        val activity = controller.get()
        val resolver = activity.contentResolver
        val previous = Settings.Global.getFloat(resolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f)
        try {
            val scale = if (reducedMotion) 0f else 1f
            Settings.Global.putFloat(resolver, Settings.Global.ANIMATOR_DURATION_SCALE, scale)
            ThemeSettings.savePalette(activity, palette)
            ThemeSettings.save(activity, mode)
            var effectiveScale = -1f
            activity.setContent {
                KattoTheme {
                    effectiveScale = LocalKattoMotionScale.current
                    Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background, content = content)
                }
            }
            val root = activity.window.decorView
            settle(root)
            assertEquals(scale, effectiveScale)
            assertTrue("$name / $mode", root.nodes().any { it.labels().isNotEmpty() })
            if (inspect == null) capture(root, mode, name) else inspect(root)
        } finally {
            controller.destroy()
            Settings.Global.putFloat(resolver, Settings.Global.ANIMATOR_DURATION_SCALE, previous)
        }
    }

    private fun settle(root: View) {
        repeat(4) {
            root.measure(View.MeasureSpec.makeMeasureSpec(390, View.MeasureSpec.EXACTLY),
                View.MeasureSpec.makeMeasureSpec(820, View.MeasureSpec.EXACTLY))
            root.layout(0, 0, 390, 820)
            shadowOf(Looper.getMainLooper()).idleFor(120, TimeUnit.MILLISECONDS)
        }
    }

    private fun capture(root: View, mode: ThemeMode, name: String) {
        val destination = System.getenv("KATTO_PHASE3_CAPTURES") ?: return
        val directory = File(destination, if (reducedMotion) "reduzido" else "normal").apply { mkdirs() }
        val bitmap = Bitmap.createBitmap(root.width, root.height, Bitmap.Config.ARGB_8888)
        try {
            root.draw(Canvas(bitmap))
            File(directory, "$name-${mode.name.lowercase()}.png").outputStream().use {
                assertTrue(bitmap.compress(Bitmap.CompressFormat.PNG, 100, it))
            }
        } finally {
            bitmap.recycle()
        }
    }

    private fun View.press(label: String) {
        val node = nodes().first { label in it.labels() && it.config.getOrNull(SemanticsActions.OnClick) != null }
        assertTrue(requireNotNull(node.config[SemanticsActions.OnClick].action).invoke())
    }

    private fun View.nodes(): Sequence<SemanticsNode> = sequence {
        val owner = this@nodes.javaClass.methods.firstOrNull { it.name == "getSemanticsOwner" }?.invoke(this@nodes) as? SemanticsOwner
        if (owner != null) yieldAll(owner.rootSemanticsNode.subtree())
        if (this@nodes is ViewGroup) for (index in 0 until childCount) yieldAll(getChildAt(index).nodes())
    }

    private fun SemanticsNode.subtree(): Sequence<SemanticsNode> = sequence {
        yield(this@subtree)
        children.forEach { yieldAll(it.subtree()) }
    }

    private fun SemanticsNode.labels(): List<String> =
        config.getOrNull(SemanticsProperties.Text).orEmpty().map { it.text } +
            config.getOrNull(SemanticsProperties.ContentDescription).orEmpty()
}
