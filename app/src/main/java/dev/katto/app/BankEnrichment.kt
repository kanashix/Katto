package dev.katto.app

import java.text.Normalizer
import java.time.LocalDate
import java.time.YearMonth
import java.time.format.DateTimeFormatter
import java.util.Locale

data class BankInstallment(
    val number: Int?,
    val total: Int?,
    val purchaseDate: String?,
    val billMonth: String?,
) {
    fun summary(occurredOn: String): String {
        val remaining = if (total != null && number != null) total - number else null
        if (remaining == null) return "Parcelada · quantidade não informada pelo banco"
        val month = billMonth?.let(YearMonth::parse)
            ?: YearMonth.from(LocalDate.parse(occurredOn)).takeUnless {
                number != 1 && (purchaseDate == null || purchaseDate >= occurredOn)
            }
        val ending = month?.plusMonths(remaining.toLong())?.format(DateTimeFormatter.ofPattern("MM/yyyy"))
        val count = when (remaining) {
            0 -> "última parcela"
            1 -> "falta 1 após esta"
            else -> "faltam $remaining após esta"
        }
        return "Parcela $number/$total · $count" +
            (ending?.let { " · fim estimado $it" } ?: " · fim não informado")
    }
}

private val marks = Regex("\\p{M}+")
private val separators = Regex("[^\\p{L}0-9]+")
internal fun movementName(value: String): String = marks.replace(
    Normalizer.normalize(value, Normalizer.Form.NFD), "",
).lowercase(Locale.ROOT).replace(separators, " ").trim()

enum class RecurringTag(val label: String, val category: String, private val cues: Regex) {
    SALARY("Salário", "bank-salary", Regex("^(?:(?:credito|cred|pagamento|pagto) (?:de )?)?(?:meu salario|salario|folha de pagamento|portabilidade salarial)\\b")),
    MOBILE("Plano de celular", "bank-services", Regex("\\b(?:plano (?:de )?celular|telefonia movel|mobile)\\b")),
    INTERNET("Internet", "bank-services", Regex("\\b(?:internet|banda larga)\\b")),
    RENT("Aluguel", "home", Regex("\\b(?:aluguel|rent)\\b")),
    CONDO("Condomínio", "home", Regex("\\b(?:condominio|condominium)\\b")),
    ELECTRICITY("Energia elétrica", "home", Regex("\\b(?:energia eletrica|conta de luz|electricity)\\b")),
    WATER("Água", "home", Regex("^(?:agua|water)$|\\b(?:conta de agua|agua e esgoto)\\b")),
    GAS("Gás", "home", Regex("^(?:gas)$|\\b(?:conta de gas|gas encanado)\\b"));

    fun accepts(kind: String) = if (this == SALARY) kind == "income" else kind == "expense"

    companion object {
        fun fromKey(key: String) = entries.firstOrNull { it.name == key }

        fun detect(kind: String, vararg labels: String): RecurringTag? {
            val normalized = labels.map(::movementName)
            return entries.filter { tag -> tag.accepts(kind) && normalized.any(tag.cues::containsMatchIn) }.singleOrNull()
        }
    }
}
