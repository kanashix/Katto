package dev.katto.app

import android.graphics.Bitmap
import android.graphics.Canvas
import android.os.Looper
import android.os.SystemClock
import android.provider.Settings
import android.view.View
import android.view.ViewGroup
import android.view.MotionEvent
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.BroadcastFrameClock
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Recomposer
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.snapshots.Snapshot as ComposeSnapshot
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Density
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsOwner
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogWindowProvider
import java.io.File
import java.time.LocalDate
import java.time.YearMonth
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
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
    private var testClock: BroadcastFrameClock? = null
    private var frameNanos = 0L
    private val month = YearMonth.now()
    private val date = month.atDay(1).toString()
    private val home = Entry(id = "home-test", title = "Aluguel", amount = 145000, kind = "expense", date = date, category = "home")
    private val food = Entry(id = "food-test", title = "Feira do mês", amount = 38000, kind = "expense", date = date, category = "food", paid = true)
    private val income = Entry(id = "income-test", title = "Salário", amount = 520000, kind = "income", date = date, category = "income", paid = true)
    private val card = Card(id = "card-test", name = "Cartão do dia a dia", limit = 0, closingDay = 5, dueDay = 10,
        color = AppearanceTone.TINTED.key, texture = CardTexture.DOTS)
    private val purchase = home.copy(id = "purchase-test", title = "Fones de ouvido", amount = 8970, cardId = card.id, category = "shopping",
        date = month.atDay(10).toString(), purchaseDate = month.minusMonths(1).atDay(16).toString(),
        purchaseId = "series-test", installment = 1, installmentCount = 3)
    private val book = Recurring("sub-test", "Google One", 12000, "expense", "subscriptions", 24, subscription = true,
        startMonth = month.toString(), annual = true, payment = SubscriptionPayment.PIX)
    private val snapshot = Snapshot(
        entries = listOf(home, food, income, purchase), cards = listOf(card), recurring = listOf(book),
        categories = listOf(Category("home", "Moradia"), Category("food", "Alimentação", icon = "shopping-cart"),
            Category("subscriptions", "Assinaturas"), Category("shopping", "Compras", icon = "shopping-bag")),
        bankBalance = 232890, investments = listOf(Investment(name = "Tesouro Selic", contributed = 100000, current = 113285)),
    )

    @Test fun categoryLegendOpensMatchingMonthAndFilterInBothModes() = checkCategoryFilter()

    @Test fun dashboardEditorMakesSavingVisibleAndReenablesControlsInBothModes() {
        for (mode in listOf(ThemeMode.LIGHT, ThemeMode.DARK)) {
            val busy = mutableStateOf(false)
            var changes = 0
            withScreen(mode, "personalizar-resumo", controlledFrames = true, content = {
                Text("Resumo")
                CompositionLocalProvider(LocalFormOperation provides FormOperation(busy.value)) {
                    DashboardEditor(listOf("accounts", "categories"), emptySet(), { _, _ -> changes++ },
                        { changes++; busy.value = true }, {})
                }
            }) {
                val sheet = appearanceSheet()
                fun checkbox() = sheet.nodes().first {
                    it.config.getOrNull(SemanticsProperties.Role) == androidx.compose.ui.semantics.Role.Checkbox
                }
                fun checkboxOffset() = checkbox().boundsInRoot.top -
                    sheet.nodes().first { "Seu resumo, do seu jeito" in it.labels() }.boundsInRoot.top
                sheet.readPixels()
                val initialOffset = checkboxOffset()
                capture(sheet, mode, "personalizar-resumo")
                assertTrue(requireNotNull(checkbox().config[SemanticsActions.OnClick].action).invoke())
                appearanceSheet()
                assertEquals(1, changes)
                assertTrue(checkbox().config.contains(SemanticsProperties.Disabled))
                assertTrue(sheet.nodes().filter { it.labels().any { label -> label == "Subir" || label == "Descer" } }
                    .all { it.config.contains(SemanticsProperties.Disabled) })
                assertTrue(sheet.nodes().any { "Salvando o resumo…" in it.labels() })
                assertEquals(initialOffset, checkboxOffset(), 1f)
                capture(sheet, mode, "personalizar-salvando")
                busy.value = false
                appearanceSheet()
                assertFalse(checkbox().config.contains(SemanticsProperties.Disabled))
                assertTrue(requireNotNull(checkbox().config[SemanticsActions.OnClick].action).invoke())
                assertEquals(2, changes)
            }
        }
    }

    @Test fun goalsPillTracksIntermediatePagerPositionInBothModes() {
        for ((isReduced, mode) in listOf(false, true).flatMap { scale ->
            listOf(ThemeMode.LIGHT, ThemeMode.DARK).map { scale to it }
        }) {
            reducedMotion = isReduced
            val colors = paletteScheme(ThemePalette.ORIGINAL, mode == ThemeMode.DARK)
            for (position in listOf(0f, 0.5f, 1f)) {
                withScreen(mode, "posicao-da-aba", content = {
                    Column {
                        KattoTabs(listOf("Reservas", "Metas"), if (position > 0.5f) 1 else 0, {},
                            KattoTabStyle.PILL, pillPosition = { position })
                    }
                }) { root ->
                    val bitmap = Bitmap.createBitmap(root.width, root.height, Bitmap.Config.ARGB_8888)
                    try {
                        root.draw(Canvas(bitmap))
                        assertEquals(if (position == 0f) colors.primary.toArgb() else colors.surfaceContainerLow.toArgb(),
                            bitmap.getPixel(52, 14))
                        val expectedRight = when (position) {
                            0f -> colors.surfaceContainerLow
                            0.5f -> colors.primaryContainer
                            else -> colors.primary
                        }
                        assertEquals(expectedRight.toArgb(), bitmap.getPixel(254, 14))
                        capture(root, mode, "d7-aba-${(position * 100).toInt()}")
                    } finally {
                        bitmap.recycle()
                    }
                }
            }
        }
    }

    @Test fun swipeFromReservesToGoalsInBothThemesAndMotionModes() {
        val demo = snapshot.copy(goals = listOf(
            Goal(name = "Reserva de emergência", saved = 152_000, target = 450_000),
            Goal(name = "Viagem", saved = 60_000, target = 320_000,
                targetDate = month.plusMonths(5).atEndOfMonth().toString()),
        ))
        for (isReduced in listOf(false, true)) {
            reducedMotion = isReduced
            for (mode in listOf(ThemeMode.LIGHT, ThemeMode.DARK)) {
                val selected = mutableStateOf(false)
                withScreen(mode, "cofrinhos-deslize", controlledFrames = true, content = {
                    GoalsScreen(demo, selected.value, { selected.value = it }, {}, {}, {})
                }) { root ->
                    assertTrue(root.nodes().any { "Reserva de emergência" in it.labels() })
                    capture(root, mode, "d7-reservas")
                    val downAt = SystemClock.uptimeMillis()
                    fun send(action: Int, step: Int) {
                        val event = MotionEvent.obtain(downAt, SystemClock.uptimeMillis(), action,
                            344f - step * 36f, 266f, 0)
                        try {
                            root.dispatchTouchEvent(event)
                        } finally {
                            event.recycle()
                        }
                    }
                    send(MotionEvent.ACTION_DOWN, 0)
                    for (step in 1..8) {
                        advanceFrames(1)
                        send(MotionEvent.ACTION_MOVE, step)
                    }
                    advanceFrames(1)
                    send(MotionEvent.ACTION_UP, 8)
                    settle(root)
                    assertTrue("The swipe must select Metas in $mode, reduced=$isReduced", selected.value)
                    assertTrue(root.nodes().any { "Viagem" in it.labels() })
                    capture(root, mode, "d7-metas")
                }
            }
        }
    }

    @Test fun categoryAfterTheFirstFiveStillOpensItsOwnFilter() {
        val names = listOf("Moradia", "Alimentação", "Saúde", "Compras", "Transporte", "Lazer", "Assinaturas")
        val icons = listOf("home", "shopping-cart", "health", "shopping-bag", "bus", "gamepad", "repeat")
        val categories = names.zip(icons).mapIndexed { index, (name, icon) -> Category("chart-$index", name, icon = icon) }
        val entries = categories.mapIndexed { index, category ->
            home.copy(id = category.id, category = category.id, amount = 95000L - index * 10000)
        }
        val demo = snapshot.copy(entries = entries, categories = categories)
        for (mode in listOf(ThemeMode.LIGHT, ThemeMode.DARK)) {
            var opened: String? = null
            withScreen(mode, "gastos-por-categoria", content = {
                Column(Modifier.padding(Space.lg)) { SpendingChart(demo, month) { opened = it } }
            }) { root ->
                root.press("Lazer")
                assertEquals("chart-5", opened)
                capture(root, mode, "gastos-por-categoria")
            }
        }
    }

    @Test fun bankErrorsKeepTheirTextInBothModes() {
        for (mode in listOf(ThemeMode.LIGHT, ThemeMode.DARK)) {
            withScreen(mode, "open-finance-feedback", content = {
                Column(Modifier.padding(Space.lg), verticalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(Space.md)) {
                    BankFeedbackPanel(BankFeedback("Conexão pendente", "Aguarde a resposta da instituição.", BankFeedbackTone.ATTENTION))
                    BankFeedbackPanel(BankFeedback("Falha ao atualizar", "Tente sincronizar novamente.", BankFeedbackTone.ERROR))
                }
            }) { root ->
                val labels = root.nodes().flatMap { it.labels() }.toSet()
                assertTrue(labels.containsAll(setOf("Conexão pendente", "Falha ao atualizar", "Tente sincronizar novamente.")))
                capture(root, mode, "open-finance-feedback")
            }
        }
    }

    @Test fun bankLedgerKeepsMerchantAndCategoryRowsReadableInBothModes() {
        val bankEntries = listOf("Google One", "Spotify", "Netflix", "Deezer", "Feira do mês").mapIndexed { index, title ->
            Entry(id = "bank-$index", title = title, amount = 3490L + index, kind = "expense", date = date,
                category = if (index == 4) "food" else "subscriptions", bankAccountId = "demo", bankStatus = "PENDING")
        }
        for (mode in listOf(ThemeMode.LIGHT, ThemeMode.DARK)) {
            withScreen(mode, "extrato-bancario", content = {
                Column {
                    bankEntries.forEach { EntryRow(it, snapshot, isPending = true) {} }
                }
            }) { root ->
                val labels = root.nodes().flatMap { it.labels() }.toList()
                assertTrue("Google One" in labels && "Feira do mês" in labels)
                assertEquals(5, labels.count { "Pendente no banco" in it })
                capture(root, mode, "extrato-bancario")
            }
        }
    }

    @Test fun subscriptionBadgeUsesThemeFallbackForUnlistedCatalogColors() {
        val service = subscriptionCatalog.first { it.id == "netflix" }
        val unlisted = service.copy(color = "#010203", plate = "#040506")
        val malformed = service.copy(color = "invalid", plate = "#0")
        for (mode in listOf(ThemeMode.LIGHT, ThemeMode.DARK)) {
            withScreen(mode, "cores-do-catalogo", content = {
                Column {
                    Text("Catálogo de serviços")
                    SubscriptionBadge(unlisted)
                    SubscriptionBadge(malformed)
                }
            }) { root ->
                val colors = paletteScheme(ThemePalette.ORIGINAL, dark = mode == ThemeMode.DARK)
                val pixels = root.readPixels()
                assertTrue(pixels.count { it == colors.surfaceVariant.toArgb() } > 100)
                assertTrue(pixels.count { it == colors.onSurfaceVariant.toArgb() } > 10)
                assertFalse(0xFF010203.toInt() in pixels || 0xFF040506.toInt() in pixels)
            }
        }
    }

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

    @Test fun materialCardEditorStaysUsableWithAnimationDisabled() {
        reducedMotion = true
        for (mode in listOf(ThemeMode.LIGHT, ThemeMode.DARK)) {
            var saved: Card? = null
            withScreen(mode, "painel-sem-animacao", content = {
                Text("Cartões")
                CardForm(card, {}) { saved = it }
            }) {
                val sheet = appearanceSheet()
                val window = checkNotNull(ShadowDialog.getLatestDialog().window)
                assertEquals(0, window.attributes.windowAnimations)
                settle(sheet)
                capture(sheet, mode, "painel-sem-animacao")
                sheet.press("Salvar")
                assertEquals(card, saved)
            }
        }
    }

    @Test fun closingDialogDoesNotRestoreWindowAnimationWithReducedMotion() {
        reducedMotion = true
        withScreen(ThemeMode.LIGHT, "fechar-dialogo-sem-animacao", content = {
            Text("Cartões")
            Dialog(onDismissRequest = {}) {
                val host = LocalView.current
                val window = remember(host) {
                    generateSequence(host) { it.parent as? View }
                        .filterIsInstance<DialogWindowProvider>().first()
                        .window.apply { setWindowAnimations(android.R.style.Animation_Dialog) }
                }
                KattoDialogMotionOwner()
                Text(window.context.getString(android.R.string.ok))
            }
        }) { root ->
            val dialog = ShadowDialog.getLatestDialog()
            val window = checkNotNull(dialog.window)
            settle(window.decorView)
            assertEquals(0, window.attributes.windowAnimations)
            val activityContent = root.findViewById<ViewGroup>(android.R.id.content)
            (activityContent.getChildAt(0) as ComposeView).disposeComposition()
            assertFalse(dialog.isShowing)
            assertEquals(0, window.attributes.windowAnimations)
        }
    }

    @Test fun materialSheetsAndDialogsRespectSystemMotionScaleInBothThemes() {
        for (isReduced in listOf(false, true)) {
            reducedMotion = isReduced
            for (mode in listOf(ThemeMode.LIGHT, ThemeMode.DARK)) {
                withScreen(mode, "d1-sheet-${if (isReduced) "snap" else "normal"}", controlledFrames = true, content = {
                    Column {
                        Text("Tela de teste")
                        FormSheet(title = "Novo lançamento", onClose = {}, onSave = {}) {
                            Text("Conteúdo do painel")
                        }
                    }
                }, inspect = {
                    assertTrue(ShadowDialog.getLatestDialog().isShowing)
                    val sheet = appearanceSheet()
                    val labels = sheet.nodes().flatMap { it.labels().asSequence() }.toSet()
                    assertTrue("$mode / reduced=$isReduced", "Novo lançamento" in labels)
                    assertTrue("$mode / reduced=$isReduced", "Conteúdo do painel" in labels)
                    assertRenderedPixels(sheet)
                    capture(sheet, mode, "d1-sheet-${if (isReduced) "snap" else "normal"}")
                })

                withScreen(mode, "d1-dialog-${if (isReduced) "snap" else "normal"}", content = {
                    Column {
                        Text("Tela de teste")
                        androidx.compose.material3.AlertDialog(
                            onDismissRequest = {},
                            title = {
                                val host = LocalView.current
                                val window = remember(host) {
                                    generateSequence(host) { it.parent as? View }
                                        .filterIsInstance<DialogWindowProvider>().first()
                                        .window.apply { setWindowAnimations(android.R.style.Animation_Dialog) }
                                }
                                KattoDialogMotionOwner()
                                Text("Confirmar ação")
                            },
                            text = { Text("A animação não altera o conteúdo nem as ações.") },
                            confirmButton = { Text("Confirmar") },
                            dismissButton = { Text("Cancelar") },
                        )
                    }
                }, inspect = {
                    val dialog = ShadowDialog.getLatestDialog()
                    val window = checkNotNull(dialog.window)
                    val expectedWindowAnimation = if (isReduced) 0 else android.R.style.Animation_Dialog
                    assertEquals(expectedWindowAnimation, window.attributes.windowAnimations)
                    val labels = window.decorView.nodes().flatMap { it.labels().asSequence() }.toSet()
                    assertTrue("$mode / reduced=$isReduced", "Confirmar ação" in labels)
                    assertTrue("$mode / reduced=$isReduced", "Confirmar" in labels)
                    assertTrue("$mode / reduced=$isReduced", "Cancelar" in labels)
                    val dialogContent = checkNotNull(window.findViewById<View>(android.R.id.content))
                    assertRenderedPixels(dialogContent)
                    capture(dialogContent, mode, "d1-dialog-${if (isReduced) "snap" else "normal"}")
                })
            }
        }
    }

    @Test fun liveOdometerAnimatesAndRetargetsOrSnapsInBothThemes() {
        val first = 482_025L
        val second = 536_840L
        val reversal = 421_120L
        for (isReduced in listOf(false, true)) {
            reducedMotion = isReduced
            for (mode in listOf(ThemeMode.LIGHT, ThemeMode.DARK)) {
                val amount = mutableLongStateOf(first)
                val content: @Composable () -> Unit = {
                    Column(Modifier.padding(Space.lg)) {
                        AnimatedMoney(amount.longValue, MaterialTheme.typography.displaySmall)
                    }
                }
                var settled = IntArray(0)
                withScreen(mode, "odometro-em-execucao", controlledFrames = true, content = content) { root ->
                    val before = root.readPixels()
                    amount.longValue = second
                    advanceFrames(8)
                    val midway = root.readPixels()
                    assertFalse(before.contentEquals(midway))
                    assertTrue(root.nodes().any { money(second) in it.labels() })

                    amount.longValue = reversal
                    advanceFrames(2)
                    val afterRetarget = root.readPixels()
                    assertTrue(root.nodes().any { money(reversal) in it.labels() })
                    settle(root)
                    settled = root.readPixels()
                    assertEquals(isReduced, afterRetarget.contentEquals(settled))
                    assertFalse(midway.contentEquals(settled))
                }
                withScreen(mode, "odometro-no-destino", content = content) { root ->
                    assertTrue(settled.contentEquals(root.readPixels()))
                }
            }
        }
    }

    private fun View.readPixels(): IntArray {
        val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        return try {
            draw(Canvas(bitmap))
            IntArray(width * height).also { bitmap.getPixels(it, 0, width, 0, 0, width, height) }
        } finally {
            bitmap.recycle()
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
                withScreen(mode, "saldos-visiveis", controlledFrames = true, content = content) { root ->
                    assertTrue(root.nodes().any { money(232890) in it.labels() })
                    capture(root, mode, "saldos-visiveis")
                    root.press("Ocultar saldos")
                    assertTrue(ThemeSettings.balancesHidden(context))
                    advanceFrames(2)
                    val hiddenDuringTransition = root.nodes().flatMap { it.labels().asSequence() }.toList()
                    assertTrue("The first recomposed frame must announce the hidden state", "Saldo oculto" in hiddenDuringTransition)
                    assertFalse("The outgoing amount must not remain in merged accessibility semantics",
                        hiddenDuringTransition.any { "R$" in it })
                    advanceFrames(4)
                    val partialFade = root.nodes().flatMap { it.labels().asSequence() }.toList()
                    assertTrue("Hidden state must remain announced during the fade", "Saldo oculto" in partialFade)
                    assertFalse("The amount must remain inaccessible during the fade", partialFade.any { "R$" in it })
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

    @Test
    @Config(qualifiers = "w360dp-h820dp-mdpi")
    fun hidingBalanceDrawsOnlyTheMaskInTheFirstFrame() {
        val context = RuntimeEnvironment.getApplication()
        val amount = money(12_345)
        val demo = snapshot.copy(entries = listOf(income.copy(amount = 12_345)), bankBalance = null)
        val previous = ThemeSettings.balancesHidden(context)
        try {
            for (motionOff in listOf(false, true)) {
                reducedMotion = motionOff
                for (mode in listOf(ThemeMode.LIGHT, ThemeMode.DARK)) {
                    ThemeSettings.saveBalancesHidden(context, false)
                    withScreen(mode, "saldo-privacidade-360", controlledFrames = true, width = 360, content = {
                        Overview(demo, month, {}, {}, widgets = emptyList())
                    }) { root ->
                        assertEquals(360, root.width)
                        val bounds = root.nodes().first { amount in it.labels() }.boundsInRoot
                        val visible = root.balancePixels(bounds)
                        capture(root, mode, "saldo-12345-visivel")

                        root.press("Ocultar saldos")
                        advanceFrames(1)
                        assertTrue(root.nodes().any { "Saldo oculto" in it.labels() })
                        assertFalse(root.nodes().any { amount in it.labels() })
                        val firstFrame = root.balancePixels(bounds)
                        capture(root, mode, "saldo-12345-oculto-primeiro-quadro")

                        settle(root, width = 360)
                        assertFalse(visible.contentEquals(firstFrame))
                        assertTrue("The first hidden frame must match the settled mask at $mode, reduced=$motionOff",
                            firstFrame.contentEquals(root.balancePixels(bounds)))

                        root.press("Mostrar saldos")
                        advanceFrames(1)
                        root.press("Ocultar saldos")
                        advanceFrames(1)
                        assertTrue("Hiding again must cancel the reveal", firstFrame.contentEquals(root.balancePixels(bounds)))
                    }
                }
            }
        } finally {
            ThemeSettings.saveBalancesHidden(context, previous)
        }
    }

    @Test
    fun dashboardWidgetsAnimateTheirVisibilityAndCanReverseWhileMoving() {
        for (motionOff in listOf(false, true)) {
            reducedMotion = motionOff
            for (mode in listOf(ThemeMode.LIGHT, ThemeMode.DARK)) {
                val hideAccounts = mutableStateOf(false)
                withScreen(mode, "widgets-do-resumo", controlledFrames = true, content = {
                    Overview(snapshot, month, {}, {},
                        widgets = listOf("accounts", "upcoming"),
                        hiddenWidgets = if (hideAccounts.value) setOf("accounts") else emptySet())
                }) { root ->
                    fun nextWidgetTop() = root.nodes().first { "Próximos compromissos" in it.labels() }.boundsInRoot.top

                    val expanded = nextWidgetTop()
                    capture(root, mode, "widget-visivel")
                    hideAccounts.value = true
                    val exitFrames = List(8) {
                        advanceFrames(1)
                        root.layoutForCapture()
                        root.readPixels()
                        nextWidgetTop()
                    }
                    capture(root, mode, "widget-saida")
                    settle(root)
                    val collapsed = nextWidgetTop()
                    assertTrue("Collapsed position $collapsed must be above $expanded. Exit: $exitFrames", collapsed < expanded)
                    if (motionOff) assertEquals(collapsed, exitFrames.last())
                    else assertTrue("Exit $expanded → $collapsed: $exitFrames", exitFrames.any { it > collapsed && it < expanded })
                    assertFalse(root.nodes().any { "Seu dinheiro" in it.labels() })
                    capture(root, mode, "widget-oculto")

                    hideAccounts.value = false
                    val enterFrames = List(8) {
                        advanceFrames(1)
                        root.layoutForCapture()
                        root.readPixels()
                        nextWidgetTop().also { top ->
                            if (top > collapsed && top < expanded) capture(root, mode, "widget-entrada")
                        }
                    }
                    if (motionOff) assertEquals(expanded, enterFrames.last())
                    else assertTrue("Enter $collapsed → $expanded: $enterFrames", enterFrames.any { it > collapsed && it < expanded })
                    hideAccounts.value = true
                    advanceFrames(3)
                    hideAccounts.value = false
                    settle(root)
                    root.readPixels()
                    assertEquals(expanded, nextWidgetTop())
                    assertEquals(1, root.nodes().count { "Seu dinheiro" in it.labels() })
                }
            }
        }
    }

    @Test
    fun overviewAdaptsToCompactWindowsLargeTextAndLandscapeNavigation() {
        val tabs = listOf("Resumo", "Extrato", "Agenda", "Planejar")
        for (mode in listOf(ThemeMode.LIGHT, ThemeMode.DARK)) {
            for ((width, height) in listOf(320 to 820, 840 to 400, 1000 to 820)) {
                val largeText = width == 320
                val selected = mutableStateOf("Resumo")
                val select: (String) -> Unit = { selected.value = it }
                withScreen(mode, "resumo-adaptavel", controlledFrames = true, width = width, height = height, content = {
                    CompositionLocalProvider(LocalDensity provides Density(LocalDensity.current.density, if (largeText) 1.5f else 1f)) {
                        KattoAdaptiveFrame(rail = { KattoNavigationRail(tabs, selected.value, select) }) { rail ->
                            Scaffold(bottomBar = {
                                if (!rail) KattoExpandableNavigation(tabs, selected.value, select)
                            }) { padding ->
                                Box(Modifier.padding(padding)) {
                                    Overview(snapshot, month, {}, {}, widgets = emptyList())
                                }
                            }
                        }
                    }
                }) { root ->
                    val nav = root.nodes().filter { it.config.getOrNull(SemanticsProperties.Selected) != null }.toList()
                    assertEquals(4, nav.size)
                    assertTrue(nav.all { it.touchBoundsInRoot.width >= 48 && it.touchBoundsInRoot.height >= 48 })
                    val heading = root.nodes().first { "Seu resumo" in it.labels() }.boundsInRoot
                    fun actionBounds(label: String) =
                        root.nodes().first { it.config.getOrNull(SemanticsActions.OnClick)?.label == label }.boundsInRoot
                    val projection = actionBounds("Como foi calculado o saldo previsto?")
                    val bank = actionBounds("Contas conectadas")
                    if (largeText) {
                        val customize = root.nodes().first { "Personalizar" in it.labels() }.boundsInRoot
                        assertTrue(customize.top >= heading.bottom - 1f)
                        assertEquals(projection.left, bank.left)
                        assertTrue(bank.top >= projection.bottom)
                    } else {
                        assertEquals(projection.top, bank.top)
                        assertTrue(heading.left >= (width - 720) / 2)
                    }
                    if (height < 480) {
                        assertTrue(nav.all { it.boundsInRoot.right <= heading.left })
                        assertTrue(tabs.all { tab ->
                            root.nodes().any { node -> node.config.getOrNull(SemanticsProperties.Text).orEmpty().any { it.text == tab } }
                        })
                    } else assertTrue(nav.all { it.boundsInRoot.top >= height - 100 })
                    capture(root, mode, "resumo-adaptavel-${width}x$height")
                    assertTrue(requireNotNull(nav[2].config[SemanticsActions.OnClick].action).invoke())
                    assertEquals("Agenda", selected.value)
                    settle(root, width, height)
                    root.readPixels()
                    val updated = root.nodes().filter { it.config.getOrNull(SemanticsProperties.Selected) != null }.toList()
                    assertEquals(true, updated[2].config[SemanticsProperties.Selected])
                }
            }
        }
    }

    @Test
    fun compactLedgerRowPlacesTheAmountBelowTheTitle() {
        val title = "Compra de supermercado para a semana"
        val entry = home.copy(title = title, amount = 123_456_789)
        withScreen(ThemeMode.DARK, "extrato-compacto", width = 320, content = {
            CompositionLocalProvider(LocalDensity provides Density(LocalDensity.current.density, 1.5f)) {
                KattoAdaptiveFrame { EntryRow(entry, snapshot) {} }
            }
        }) { root ->
            capture(root, ThemeMode.DARK, "extrato-compacto-320")
            val labels = root.nodes().flatMap { it.labels() }.toSet()
            assertTrue(title in labels)
            assertTrue("−${money(entry.amount)}" in labels)
            val colors = paletteScheme(ThemePalette.ORIGINAL, dark = true)
            val pixels = root.readPixels()
            // ListItem exposes the same semantic bounds for each merged label. Compare the rendered lines.
            fun textRows(color: Int) = (0 until root.height).filter { y ->
                (root.width / 4 until root.width).any { x -> pixels[y * root.width + x] == color }
            }
            val titleRows = textRows(colors.onSurface.toArgb())
            val supportingRows = textRows(colors.onSurfaceVariant.toArgb())
            assertTrue("The amount and details must start below the title", supportingRows.first() > titleRows.last())
        }
    }

    @Test
    fun monthlyChartPreservesItsDateAndBankFilters() {
        val bank = home.copy(id = "posted", amount = 1_600, bankAccountId = "checking",
            bankCurrency = "BRL", bankStatus = "POSTED")
        val entries = listOf(
            home.copy(amount = 2_300),
            bank,
            bank.copy(id = "pending", amount = 7_000, bankStatus = "PENDING"),
            bank.copy(id = "linked", amount = 8_000, bankManualEntryId = home.id),
            bank.copy(id = "foreign", amount = 9_000, bankCurrency = "USD"),
            home.copy(id = "previous-month", amount = 5_000, date = month.atDay(1).minusDays(1).toString()),
        )
        withScreen(ThemeMode.LIGHT, "gastos-mensais-filtrados", content = {
            CumulativeSpending(snapshot.copy(entries = entries), month)
        }) { root ->
            assertTrue(root.nodes().any { money(3_900) in it.labels() })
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

    @Test fun bankBalanceTileShowsAndOpensItsDestinationInBothThemes() {
        for (mode in listOf(ThemeMode.LIGHT, ThemeMode.DARK)) {
            var destination: String? = null
            withScreen(mode, "saldo-bancario", content = {
                Overview(snapshot, month, { destination = it }, {}, widgets = listOf("accounts"))
            }) { root ->
                val tile = root.nodes().first {
                    it.config.getOrNull(SemanticsActions.OnClick)?.label == "Contas conectadas"
                }
                assertTrue("$mode: the bank balance tile must have a usable target",
                    tile.touchBoundsInRoot.width >= 48 && tile.touchBoundsInRoot.height >= 48)
                capture(root, mode, "saldo-bancario")
                assertTrue(requireNotNull(tile.config[SemanticsActions.OnClick].action).invoke())
                assertEquals("Open Finance", destination)
            }
        }
    }

    @Test fun cardAndAppliedLedgerFilterExposeLargeActionTargetsInBothThemes() {
        for (mode in listOf(ThemeMode.LIGHT, ThemeMode.DARK)) {
            var addedCard = false
            withScreen(mode, "cartoes-alvos-toque", controlledFrames = true, content = {
                CardsScreen(snapshot, month, { addedCard = true }, {}, {}, { _, _ -> }, {}, {}, {})
            }) { root ->
                val add = root.nodes().first {
                    "Adicionar cartão" in it.labels() && it.config.getOrNull(SemanticsActions.OnClick) != null
                }
                assertTrue("$mode: the add-card button must have a 48 dp target",
                    add.touchBoundsInRoot.width >= 48 && add.touchBoundsInRoot.height >= 48)

                val cardAction = root.nodes().first {
                    it.config.getOrNull(SemanticsActions.OnClick)?.label == "Ver detalhes de " + card.name
                }
                assertTrue("$mode: the card cover must be a clear, tappable detail entry",
                    cardAction.touchBoundsInRoot.width >= 48 && cardAction.touchBoundsInRoot.height >= 48)
                capture(root, mode, "cartoes")
                assertTrue(requireNotNull(add.config[SemanticsActions.OnClick].action).invoke())
                assertTrue(addedCard)
                assertTrue(requireNotNull(cardAction.config[SemanticsActions.OnClick].action).invoke())
                settle(root)

                val sheet = appearanceSheet()
                val detailLabels = sheet.nodes().flatMap { it.labels().asSequence() }.toSet()
                assertTrue("Parcelas nesta fatura" in detailLabels)
                assertTrue(purchase.title in detailLabels)
                capture(sheet, mode, "cartao-detalhes")
            }

            var cleared = false
            withScreen(mode, "extrato-filtro-aplicado", content = {
                Ledger(
                    s = snapshot,
                    m = month,
                    bankPhase = null,
                    bankIssue = null,
                    bankPartial = false,
                    bankDates = emptyMap(),
                    onRefreshBanks = {},
                    projection = null,
                    onClearProjection = {},
                    onCards = {},
                    spendingCategory = "home",
                    onClearSpendingCategory = { cleared = true },
                    onEntry = {},
                )
            }) { root ->
                val chip = root.nodes().first {
                    "Remover filtro" in (it.config.getOrNull(SemanticsProperties.ContentDescription)?.joinToString().orEmpty())
                }
                assertTrue("$mode: the applied-filter chip must have a 48 dp target",
                    chip.touchBoundsInRoot.width >= 48 && chip.touchBoundsInRoot.height >= 48)
                capture(root, mode, "extrato-chip-filtro")
                assertTrue(requireNotNull(chip.config[SemanticsActions.OnClick].action).invoke())
                assertTrue(cleared)
            }
        }
    }

    private fun checkCategoryFilter() {
        for (mode in listOf(ThemeMode.LIGHT, ThemeMode.DARK)) {
            var selected: String? = null
            withScreen(mode, "categorias", content = {
                Column(Modifier.padding(Space.lg)) { SpendingChart(snapshot, month) { selected = it } }
            }) { root ->
                val category = root.nodes().first {
                    "Moradia" in it.labels() && it.config.getOrNull(SemanticsActions.OnClick) != null
                }
                assertEquals(root.context.getString(R.string.spending_open_category_month), category.config[SemanticsActions.OnClick].label)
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
                assertTrue(labels.any { "Moradia ·" in it && "/${month.year}" in it })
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
                listOf("Claro", "Escuro", "Sistema").forEach { label ->
                    val segment = root.nodes().first { label in it.labels() && it.config.getOrNull(SemanticsActions.OnClick) != null }
                    assertTrue("$mode: $label segment should have a 48 dp target",
                        segment.touchBoundsInRoot.width >= 48 && segment.touchBoundsInRoot.height >= 48)
                }
                capture(root, mode, "aparencia")
            }
        }
    }

    @Test fun goalsCreateActionHasLargeTargetInBothThemes() {
        for (mode in listOf(ThemeMode.LIGHT, ThemeMode.DARK)) {
            for (planned in listOf(false, true)) {
                var createdPlannedGoal: Boolean? = null
                withScreen(mode, "metas-componentes", content = {
                    GoalsScreen(snapshot, planned, {}, { createdPlannedGoal = it }, {}, {})
                }) { root ->
                    val label = if (planned) "Criar meta" else "Criar reserva"
                    val create = root.nodes().first {
                        label in it.labels() && it.config.getOrNull(SemanticsActions.OnClick) != null
                    }
                    assertTrue("$mode: $label should have a 48 dp target",
                        create.touchBoundsInRoot.width >= 48 && create.touchBoundsInRoot.height >= 48)
                    capture(root, mode, if (planned) "metas-componentes" else "reservas-componentes")
                    assertTrue(requireNotNull(create.config[SemanticsActions.OnClick].action).invoke())
                    assertEquals(planned, createdPlannedGoal)
                }
            }
        }
    }

    @Test fun planningAndBackupActionsHaveLargeTargetsInBothThemes() {
        for (mode in listOf(ThemeMode.LIGHT, ThemeMode.DARK)) {
            withScreen(mode, "planejar-componentes", content = { Planner {} }) { root ->
                val cards = root.nodes().first { "Cartões" in it.labels() && it.config.getOrNull(SemanticsActions.OnClick) != null }
                assertTrue(cards.touchBoundsInRoot.width >= 48 && cards.touchBoundsInRoot.height >= 48)
                capture(root, mode, "planejar-componentes")
            }
            withScreen(mode, "dados-componentes", content = {
                SettingsScreen({}, false, {}, {}, false, false, true, {}, {}, {}, {})
            }) { root ->
                val backup = root.nodes().first {
                    "Exportar backup" in it.labels() && it.config.getOrNull(SemanticsActions.OnClick) != null
                }
                assertTrue(backup.touchBoundsInRoot.width >= 48 && backup.touchBoundsInRoot.height >= 48)
                capture(root, mode, "dados-componentes")
            }
            withScreen(mode, "etiqueta-recorrencia", content = {
                Text("Recorrências")
                RecurringForm(snapshot, false, {}) { _, _, _, _, _, _, _, _ -> }
            }) {
                val sheet = appearanceSheet()
                val tag = sheet.nodes().first { "Escolher etiqueta" in it.labels() && it.config.getOrNull(SemanticsActions.OnClick) != null }
                assertTrue(tag.touchBoundsInRoot.width >= 48 && tag.touchBoundsInRoot.height >= 48)
            }
        }
    }

    @Test fun busyEntryDetailsKeepDisabledActionsVisibleWithNeutralFill() {
        for (mode in listOf(ThemeMode.LIGHT, ThemeMode.DARK)) {
            withScreen(mode, "lancamento-ocupado", content = {
                Text("Extrato")
                CompositionLocalProvider(LocalFormOperation provides FormOperation(busy = true)) {
                    EntryDetail(home, snapshot, {}, {}, {}, {})
                }
            }) {
                val dialog = appearanceSheet()
                val actions = dialog.nodes().filter { it.config.contains(SemanticsProperties.Disabled) }.toList()
                assertEquals(4, actions.size)
                val fill = nucleoColors(ThemePalette.ORIGINAL, mode == ThemeMode.DARK).disabledContainer.toArgb()
                val bitmap = Bitmap.createBitmap(dialog.width, dialog.height, Bitmap.Config.ARGB_8888)
                try {
                    dialog.draw(Canvas(bitmap))
                    for (action in actions) {
                        val bounds = action.boundsInRoot
                        assertTrue(bounds.height >= 48 && bounds.width >= 48)
                        assertEquals(fill, bitmap.getPixel(bounds.center.x.toInt(), bounds.top.toInt() + 4))
                    }
                } finally {
                    bitmap.recycle()
                }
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
            withScreen(mode, "agenda", content = { CalendarScreen(snapshot, month) {} }) { root ->
                val labels = root.nodes().flatMap { it.labels() }.toSet()
                val weekdays = java.time.DayOfWeek.entries.map { it.getDisplayName(java.time.format.TextStyle.FULL, br) }
                assertTrue(labels.containsAll(weekdays))
                assertTrue("Dia 1, com compromisso pendente" in labels)
                capture(root, mode, "agenda")
            }
            withScreen(mode, "cartoes", content = { CardsScreen(snapshot, month, {}, {}, {}, { _, _ -> }, {}, {}, {}) })
            withScreen(mode, "fatura", content = {
                Column(Modifier.padding(Space.lg)) {
                    CardInvoiceSummary(Finance.CardInvoice(listOf(purchase), purchase.amount, null), month.atDay(10))
                    EntryRow(purchase, snapshot, isPending = true, showDate = false, installmentSummary = "Parcela 1 de 3") {}
                }
            }) { root ->
                val labels = root.nodes().flatMap { it.labels().asSequence() }.toSet()
                assertTrue(labels.any { "0%" in it && "fatura paga" in it })
                assertTrue(labels.any { "Compras" in it })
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
        controlledFrames: Boolean = false,
        width: Int = 390,
        height: Int = 820,
        content: @Composable () -> Unit, inspect: ((View) -> Unit)? = null,
    ) {
        val controller = Robolectric.buildActivity(ComponentActivity::class.java).setup()
        val activity = controller.get()
        val resolver = activity.contentResolver
        val previous = Settings.Global.getFloat(resolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f)
        val clock = if (controlledFrames) BroadcastFrameClock() else null
        val compositionContext = clock?.let { Dispatchers.Main.immediate + it }
        val recomposer = compositionContext?.let(::Recomposer)
        val recomposition = recomposer?.let {
            CoroutineScope(requireNotNull(compositionContext)).launch(start = CoroutineStart.UNDISPATCHED) {
                it.runRecomposeAndApplyChanges()
            }
        }
        try {
            testClock = clock
            frameNanos = 0L
            val scale = if (reducedMotion) 0f else 1f
            Settings.Global.putFloat(resolver, Settings.Global.ANIMATOR_DURATION_SCALE, scale)
            ThemeSettings.savePalette(activity, palette)
            ThemeSettings.save(activity, mode)
            var effectiveScale = -1f
            activity.setContent(parent = recomposer) {
                KattoTheme {
                    effectiveScale = LocalKattoMotionScale.current
                    Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background, content = content)
                }
            }
            val root = activity.window.decorView
            settle(root, width, height)
            assertEquals(scale, effectiveScale)
            assertTrue("$name / $mode", root.nodes().any { it.labels().isNotEmpty() })
            if (inspect == null) capture(root, mode, name) else inspect(root)
        } finally {
            controller.destroy()
            recomposer?.cancel()
            recomposition?.cancel()
            testClock = null
            Settings.Global.putFloat(resolver, Settings.Global.ANIMATOR_DURATION_SCALE, previous)
        }
    }

    private fun advanceFrames(count: Int) {
        val looper = shadowOf(Looper.getMainLooper())
        repeat(count) {
            ComposeSnapshot.sendApplyNotifications()
            looper.idle()
            frameNanos += 16_000_000
            testClock?.sendFrame(frameNanos)
            looper.idleFor(16, TimeUnit.MILLISECONDS)
        }
    }

    private fun settle(root: View, width: Int = 390, height: Int = 820) {
        repeat(4) {
            root.layoutForCapture(width, height)
            if (testClock == null) shadowOf(Looper.getMainLooper()).idleFor(120, TimeUnit.MILLISECONDS)
            else advanceFrames(8)
        }
    }

    private fun View.layoutForCapture(width: Int = 390, height: Int = 820) {
        measure(View.MeasureSpec.makeMeasureSpec(width, View.MeasureSpec.EXACTLY),
            View.MeasureSpec.makeMeasureSpec(height, View.MeasureSpec.EXACTLY))
        layout(0, 0, width, height)
    }

    private fun View.balancePixels(bounds: androidx.compose.ui.geometry.Rect): IntArray {
        val left = bounds.left.toInt()
        val top = bounds.top.toInt()
        val sampleWidth = bounds.right.toInt() - left
        val sampleHeight = bounds.bottom.toInt() - top
        val pixels = IntArray(sampleWidth * sampleHeight)
        val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        try {
            draw(Canvas(bitmap))
            bitmap.getPixels(pixels, 0, sampleWidth, left, top, sampleWidth, sampleHeight)
            return pixels
        } finally {
            bitmap.recycle()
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

    private fun assertRenderedPixels(view: View) {
        assertTrue(view.width > 0 && view.height > 0)
        val bitmap = Bitmap.createBitmap(view.width, view.height, Bitmap.Config.ARGB_8888)
        try {
            view.draw(Canvas(bitmap))
            val pixels = IntArray(bitmap.width * bitmap.height)
            bitmap.getPixels(pixels, 0, bitmap.width, 0, 0, bitmap.width, bitmap.height)
            assertTrue("expected visible UI pixels", pixels.any { it ushr 24 != 0 })
            assertTrue("expected rendered UI, not a uniform blank capture", pixels.toSet().size > 2)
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
