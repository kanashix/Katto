package dev.katto.app

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDefaults
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.DisplayMode
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.SelectableDates
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter

private val displayDateFormat = DateTimeFormatter.ofPattern("dd/MM/uuuu")
internal fun LocalDate.displayDate(): String = format(displayDateFormat)

internal fun pickerDateToUtcMillis(date: LocalDate): Long = date.atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli()
internal fun pickerUtcMillisToDate(millis: Long): LocalDate = Instant.ofEpochMilli(millis).atZone(ZoneOffset.UTC).toLocalDate()
internal fun goalDateAllowed(date: LocalDate, today: LocalDate, previous: LocalDate?): Boolean =
    !date.isBefore(today) || date == previous

internal enum class CalendarContext(val label: String) {
    ENTRY("Data prevista"),
    PURCHASE("Data da compra"),
    GOAL("Data do objetivo"),
    ANNUAL_SUBSCRIPTION("Primeiro vencimento");

    fun guidance(today: LocalDate, previous: LocalDate?): String = when (this) {
        ENTRY -> "Escolha a data do lançamento, mesmo que já tenha passado."
        PURCHASE -> "Compras anteriores também podem ser registradas."
        ANNUAL_SUBSCRIPTION -> "Mês e dia serão usados nas próximas cobranças anuais."
        GOAL -> if (previous != null && previous < today) {
            "Mantenha ${previous.displayDate()} ou escolha hoje ou uma data futura."
        } else "Escolha hoje ou uma data futura."
    }
}

@Composable
internal fun CalendarDateField(
    context: CalendarContext,
    value: LocalDate?,
    previous: LocalDate? = null,
    onChange: (LocalDate) -> Unit,
) {
    var open by remember { mutableStateOf(false) }
    var restoreFocus by remember { mutableStateOf(false) }
    val trigger = remember { FocusRequester() }
    val label = context.label
    val today = LocalDate.now()
    val guidance = context.guidance(today, previous)
    val issues = LocalFormIssues.current
    val message = issues?.message(label)
    LaunchedEffect(open) {
        if (!open && restoreFocus) {
            trigger.requestFocus()
            restoreFocus = false
        }
    }
    val focus = LocalFocusManager.current
    val keyboard = LocalSoftwareKeyboardController.current
    val display = value?.displayDate() ?: "Selecionar data"

    Column(modifier = Modifier.fieldIssue(message), verticalArrangement = Arrangement.spacedBy(Space.sm)) {
        Text(label, style = MaterialTheme.typography.labelLarge)
        OutlinedButton(
            onClick = {
                focus.clearFocus()
                keyboard?.hide()
                restoreFocus = true
                open = true
            },
            enabled = !LocalFormOperation.current.busy,
            modifier = Modifier.fillMaxWidth().heightIn(min = Space.xxl)
                .focusRequester(trigger).semantics { contentDescription = "$label, $display" }.kattoFocusRing(CircleShape),
        ) {
            Icon(kattoIconVector("calendar"), contentDescription = null)
            Spacer(Modifier.width(Space.sm))
            Text(display)
        }
        if (message != null) FieldIssueText(message)
        else Text(guidance, color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodySmall)
    }
    if (open) CalendarDateDialog(
        value, today, today.takeIf { context == CalendarContext.GOAL }, previous, label, guidance,
        onDismiss = { open = false },
    ) {
        issues?.clear(label)
        onChange(it)
        open = false
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun CalendarDateDialog(
    selected: LocalDate?,
    today: LocalDate,
    minimum: LocalDate?,
    previous: LocalDate?,
    label: String,
    guidance: String,
    onDismiss: () -> Unit,
    onConfirm: (LocalDate) -> Unit,
) {
    val dates = remember(minimum, previous) {
        if (minimum == null) DatePickerDefaults.AllDates else object : SelectableDates {
            override fun isSelectableDate(utcTimeMillis: Long): Boolean =
                goalDateAllowed(pickerUtcMillisToDate(utcTimeMillis), minimum, previous)

            override fun isSelectableYear(year: Int): Boolean = year >= minimum.year || year == previous?.year
        }
    }
    val month = selected ?: maxOf(today, minimum ?: today)
    val firstYear = minOf(1900, month.year, previous?.year ?: month.year)
    val lastYear = maxOf(2100, month.year, previous?.year ?: month.year, minimum?.year ?: month.year)
    val state = rememberDatePickerState(
        initialSelectedDateMillis = selected?.let(::pickerDateToUtcMillis)?.takeIf(dates::isSelectableDate),
        initialDisplayedMonthMillis = pickerDateToUtcMillis(month),
        yearRange = firstYear..lastYear,
        initialDisplayMode = DisplayMode.Picker,
        selectableDates = dates,
    )
    DatePickerDialog(
        onDismissRequest = onDismiss,
        confirmButton = { TextButton(enabled = state.selectedDateMillis != null, onClick = {
            state.selectedDateMillis?.let { onConfirm(pickerUtcMillisToDate(it)) }
        }, modifier = Modifier.kattoFocusRing(CircleShape)) { Text("Confirmar") } },
        dismissButton = { TextButton(onClick = onDismiss, modifier = Modifier.kattoFocusRing(CircleShape)) { Text("Cancelar") } },
    ) {
        KattoDialogMotionOwner()
        DatePicker(
            state = state,
            showModeToggle = false,
            title = {
                Column(Modifier.padding(start = Space.lg, end = Space.lg, top = Space.md), verticalArrangement = Arrangement.spacedBy(Space.xs)) {
                    Text(label, style = MaterialTheme.typography.labelLarge)
                    Text(guidance, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            },
        )
    }
}
