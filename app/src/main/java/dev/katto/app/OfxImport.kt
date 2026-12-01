package dev.katto.app

import java.io.ByteArrayOutputStream
import java.io.InputStream
import java.math.BigDecimal
import java.nio.charset.Charset
import java.nio.charset.StandardCharsets
import java.security.MessageDigest
import java.time.LocalDate

internal data class OfxRow(
    val id: String,
    val title: String,
    val date: LocalDate,
    /** Signed cents: debit negative, credit positive. */
    val amount: Long,
    val hasFitId: Boolean,
)

/** Small, offline reader for OFX bank statement files. */
internal object OfxImport {
    private const val MAX_FILE_BYTES = 5 * 1024 * 1024
    private const val MAX_TRANSACTIONS = 10_000

    private val transactionPattern = Regex("<STMTTRN\\b[^>]*>([\\s\\S]*?)</STMTTRN>", RegexOption.IGNORE_CASE)
    private val accountPattern = Regex("<BANKACCTFROM\\b[^>]*>([\\s\\S]*?)</BANKACCTFROM>", RegexOption.IGNORE_CASE)
    private val cardAccountPattern = Regex("<CCACCTFROM\\b[^>]*>", RegexOption.IGNORE_CASE)
    private val tagPattern = Regex("<([A-Z0-9.]+)\\b[^>]*>([^<\\r\\n]*)", RegexOption.IGNORE_CASE)

    fun read(input: InputStream): List<OfxRow> {
        val bytes = readBounded(input)
        require(bytes.isNotEmpty()) { "O arquivo OFX está vazio." }
        val content = decode(bytes)
        require(Regex("(?is)<OFX(?:\\s[^>]*)?>").containsMatchIn(content) &&
            content.trimEnd().endsWith("</OFX>", ignoreCase = true)) { "O arquivo não contém um documento OFX válido." }
        require(Regex("<CURDEF>\\s*BRL\\s*(?=<)", RegexOption.IGNORE_CASE).containsMatchIn(content)) {
            "Esta importação aceita apenas extratos em reais (BRL)."
        }

        require(Regex("<BANKACCTFROM\\b", RegexOption.IGNORE_CASE).findAll(content).take(2).count() == 1 &&
            !cardAccountPattern.containsMatchIn(content)) {
            "A primeira versão aceita apenas um extrato de conta corrente ou poupança por arquivo."
        }
        val accountBlock = requireNotNull(accountPattern.find(content)) { "A conta do extrato está incompleta." }.groupValues[1]
        val accountFields = fields(accountBlock)
        require(accountFields["ACCTTYPE"]?.uppercase() in setOf("CHECKING", "SAVINGS")) {
            "A primeira versão aceita apenas contas correntes ou poupança. Extratos de cartão precisam de conciliação própria."
        }
        val accountId = listOf("BANKID", "BRANCHID", "ACCTID", "ACCTTYPE")
            .mapNotNull { key -> accountFields[key]?.takeIf(String::isNotBlank)?.let { "$key:$it" } }
            .joinToString("|")
        require("ACCTID:" in accountId) { "O extrato não informa o identificador da conta." }

        val ledgerMarker = Regex("<BANKTRANLIST\\b", RegexOption.IGNORE_CASE)
        require(ledgerMarker.findAll(content).take(2).count() == 1) { "O arquivo deve conter uma única lista de lançamentos bancários." }
        val ledger = requireNotNull(Regex("<BANKTRANLIST\\b[^>]*>([\\s\\S]*?)</BANKTRANLIST>", RegexOption.IGNORE_CASE)
            .find(content)) { "A lista de lançamentos OFX está incompleta." }.groupValues[1]
        var count = 0
        var open = false
        val markers = Regex("</?STMTTRN(?=\\s|>)", RegexOption.IGNORE_CASE).findAll(ledger)
        for (marker in markers) {
            val closing = marker.value.startsWith("</")
            require(closing == open) { "A lista possui um lançamento OFX incompleto." }
            open = !closing
            if (closing) require(++count <= MAX_TRANSACTIONS) { "O extrato excede o limite de 10.000 lançamentos." }
        }
        require(!open && count > 0) { "A lista está incompleta ou não contém lançamentos." }
        val transactions = transactionPattern.findAll(ledger).toList()
        require(transactions.size == count) { "A lista possui um lançamento OFX inválido." }

        val fileFingerprint = sha256(bytes)
        val seenIds = HashSet<String>(transactions.size)
        return transactions.mapIndexedNotNull { index, match ->
            val values = fields(match.groupValues[1])
            val posted = values["DTPOSTED"] ?: error("Um lançamento não informa a data de postagem.")
            val dateText = posted.take(8)
            require(dateText.length == 8 && dateText.all { it in '0'..'9' }) { "Um lançamento informa uma data inválida." }
            val date = runCatching {
                LocalDate.of(dateText.substring(0, 4).toInt(), dateText.substring(4, 6).toInt(), dateText.substring(6, 8).toInt())
            }.getOrElse { error("Um lançamento informa uma data inválida.") }

            val rawAmount = values["TRNAMT"] ?: error("Um lançamento não informa o valor.")
            require(Regex("[+-]?[0-9]{1,14}(?:[.][0-9]{1,6})?").matches(rawAmount)) {
                "Um lançamento informa um valor inválido."
            }
            val amount = runCatching {
                BigDecimal(rawAmount.trim()).setScale(2).movePointRight(2).longValueExact()
            }.getOrElse { error("Um lançamento informa um valor inválido.") }
            require(amount != 0L && amount in -Finance.MAX_AMOUNT..Finance.MAX_AMOUNT) {
                "Um lançamento informa um valor fora do limite aceito."
            }

            val fitId = values["FITID"]?.trim()?.takeIf(String::isNotEmpty)
            // FITID separates two legitimate purchases even when merchant, date and amount match.
            // Files without FITID can only be recognized when the exact same bytes are re-imported.
            val identity = if (fitId != null) "$accountId|FITID:$fitId" else "$fileFingerprint|ROW:$index"
            val id = "ofx:${sha256(identity.toByteArray(StandardCharsets.UTF_8))}"
            if (!seenIds.add(id)) return@mapIndexedNotNull null

            val title = (values["NAME"] ?: values["MEMO"] ?: "Lançamento OFX")
                .replace(Regex("\\s+"), " ").trim().take(160).ifBlank { "Lançamento OFX" }
            OfxRow(id, title, date, amount, fitId != null)
        }
    }

    private fun fields(block: String): Map<String, String> = tagPattern.findAll(block)
        .associate { it.groupValues[1].uppercase() to decodeEntities(it.groupValues[2].trim()) }

    private fun readBounded(input: InputStream): ByteArray {
        val output = ByteArrayOutputStream()
        val buffer = ByteArray(8_192)
        while (true) {
            val count = input.read(buffer)
            if (count < 0) break
            require(output.size() + count <= MAX_FILE_BYTES) { "O arquivo OFX excede o limite de 5 MB." }
            output.write(buffer, 0, count)
        }
        return output.toByteArray()
    }

    private fun decode(bytes: ByteArray): String = when {
        bytes.size >= 2 && bytes[0] == 0xFF.toByte() && bytes[1] == 0xFE.toByte() ->
            String(bytes, 2, bytes.size - 2, StandardCharsets.UTF_16LE)
        bytes.size >= 2 && bytes[0] == 0xFE.toByte() && bytes[1] == 0xFF.toByte() ->
            String(bytes, 2, bytes.size - 2, StandardCharsets.UTF_16BE)
        bytes.size >= 3 && bytes[0] == 0xEF.toByte() && bytes[1] == 0xBB.toByte() && bytes[2] == 0xBF.toByte() ->
            String(bytes, 3, bytes.size - 3, StandardCharsets.UTF_8)
        else -> {
            val declaration = Regex("ENCODING\\s*:\\s*([^\\s<]+)|encoding\\s*=\\s*[\\\"']([^\\\"']+)[\\\"']", RegexOption.IGNORE_CASE)
                .find(String(bytes, 0, minOf(bytes.size, 512), StandardCharsets.ISO_8859_1))
            val name = declaration?.groupValues?.drop(1)?.firstOrNull(String::isNotEmpty)
            val charsetHint = Regex("(?im)^CHARSET\\s*:\\s*([^\\s<]+)").find(String(bytes, 0, minOf(bytes.size, 512), StandardCharsets.ISO_8859_1))
                ?.groupValues?.get(1)
            val resolved = when {
                name.equals("USASCII", true) && charsetHint == "1252" -> "windows-1252"
                name.equals("USASCII", true) && charsetHint == "8859-1" -> "ISO-8859-1"
                name.equals("USASCII", true) -> "UTF-8"
                else -> name
            }
            val charset = resolved?.let { runCatching { Charset.forName(it) }.getOrNull() } ?: StandardCharsets.UTF_8
            String(bytes, charset)
        }
    }

    private fun decodeEntities(text: String): String = text
        .replace("&amp;", "&", ignoreCase = true)
        .replace("&lt;", "<", ignoreCase = true)
        .replace("&gt;", ">", ignoreCase = true)
        .replace("&quot;", "\"", ignoreCase = true)
        .replace("&apos;", "'", ignoreCase = true)

    private fun sha256(bytes: ByteArray): String = MessageDigest.getInstance("SHA-256")
        .digest(bytes).joinToString("") { "%02x".format(it) }
}
