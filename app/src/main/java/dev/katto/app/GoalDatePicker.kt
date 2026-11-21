package dev.katto.app

import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.DisplayMode
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.SelectableDates
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset

internal fun goalDateToUtcMillis(date: LocalDate): Long = date.atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli()
internal fun goalUtcMillisToDate(millis: Long): LocalDate = Instant.ofEpochMilli(millis).atZone(ZoneOffset.UTC).toLocalDate()
internal fun goalDateAllowed(date: LocalDate, today: LocalDate, previous: LocalDate?): Boolean =
    !date.isBefore(today) || date == previous

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun GoalDatePicker(current: String, previous: String?, onDismiss: () -> Unit, onConfirm: (String) -> Unit) {
    val today = LocalDate.now()
    val oldDate = remember(previous) { runCatching { LocalDate.parse(previous) }.getOrNull() }
    val selected = remember(current) { runCatching { LocalDate.parse(current) }.getOrNull() }
    val dates = remember(today, oldDate) {
        object : SelectableDates {
            override fun isSelectableDate(utcTimeMillis: Long): Boolean = goalDateAllowed(goalUtcMillisToDate(utcTimeMillis), today, oldDate)
            override fun isSelectableYear(year: Int): Boolean = year >= today.year || year == oldDate?.year
        }
    }
    val years = minOf(1900, today.year, oldDate?.year ?: today.year)..maxOf(2100, today.year, oldDate?.year ?: today.year)
    val state = rememberDatePickerState(
        initialSelectedDateMillis = selected?.let(::goalDateToUtcMillis),
        initialDisplayedMonthMillis = goalDateToUtcMillis(selected ?: today),
        yearRange = years,
        initialDisplayMode = DisplayMode.Picker,
        selectableDates = dates,
    )
    DatePickerDialog(
        onDismissRequest = onDismiss,
        confirmButton = { TextButton(enabled = state.selectedDateMillis != null, onClick = {
            state.selectedDateMillis?.let { onConfirm(goalUtcMillisToDate(it).toString()) }
        }) { Text("Confirmar") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancelar") } },
    ) { DatePicker(state = state, showModeToggle = false) }
}
