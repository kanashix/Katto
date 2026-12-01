package dev.katto.app

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayInputStream
import java.nio.charset.Charset
import java.time.LocalDate

class OfxImportTest {
    @Test fun `account scoped FITID is stable and same valued purchases remain distinct`() {
        val content = statement(
            transaction("store-a", "-18.90", "Café & Padaria", "20261201120000[-3:BRT]"),
            transaction("store-b", "-18.90", "Café & Padaria", "20261201120000[-3:BRT]"),
        )

        val first = OfxImport.read(ByteArrayInputStream(content.toByteArray()))
        val second = OfxImport.read(ByteArrayInputStream(content.toByteArray()))

        assertEquals(2, first.size)
        assertEquals(first, second)
        assertNotEquals(first[0].id, first[1].id)
        assertTrue(first.all { it.id.startsWith("ofx:") })
        assertEquals(listOf(-1_890L, -1_890L), first.map { it.amount })
        assertEquals(LocalDate.of(2026, 12, 1), first.first().date)
        assertEquals("Café & Padaria", first.first().title)
    }

    @Test fun `transactions without FITID use repeatable exact file row identity`() {
        val content = statement(transaction("", "125.00", "Reembolso", "20261202100000"))
        val first = OfxImport.read(ByteArrayInputStream(content.toByteArray())).single()
        val second = OfxImport.read(ByteArrayInputStream(content.toByteArray())).single()
        assertEquals(first.id, second.id)
        assertEquals(12_500L, first.amount)
    }

    @Test fun `bank account scope prevents identical FITID collision across accounts`() {
        val first = OfxImport.read(ByteArrayInputStream(statement(transaction("same", "1.25", "Compra", "20261201"), account = "123").toByteArray())).single()
        val second = OfxImport.read(ByteArrayInputStream(statement(transaction("same", "1.25", "Compra", "20261201"), account = "456").toByteArray())).single()
        assertNotEquals(first.id, second.id)
    }

    @Test fun `XML envelope and declared Windows encoding are accepted`() {
        val xml = """<?xml version="1.0" encoding="windows-1252"?><OFX><BANKMSGSRSV1><STMTTRNRS><STMTRS><CURDEF>BRL</CURDEF><BANKACCTFROM><BANKID>001</BANKID><ACCTID>123</ACCTID><ACCTTYPE>CHECKING</ACCTTYPE></BANKACCTFROM><BANKTRANLIST>${transaction("cafe", "-4.50", "Café", "20261201000000")}</BANKTRANLIST></STMTRS></STMTTRNRS></BANKMSGSRSV1></OFX>"""
        val row = OfxImport.read(ByteArrayInputStream(xml.toByteArray(Charset.forName("windows-1252")))).single()
        assertEquals("Café", row.title)
    }

    @Test fun `rejects credit card and multi account files`() {
        val card = "<OFX><CURDEF>BRL<CCACCTFROM><ACCTID>123</ACCTID></CCACCTFROM>${transaction("card", "-2.00", "Cartão", "20261201")}</OFX>"
        assertTrue(runCatching { OfxImport.read(ByteArrayInputStream(card.toByteArray())) }.isFailure)
        val multi = statement(transaction("x", "-2.00", "Compra", "20261201"))
            .replace("</BANKMSGSRSV1>", "<BANKACCTFROM><ACCTID>456</ACCTID><ACCTTYPE>CHECKING</ACCTTYPE></BANKACCTFROM></BANKMSGSRSV1>")
        assertTrue(runCatching { OfxImport.read(ByteArrayInputStream(multi.toByteArray())) }.isFailure)
    }

    @Test fun `rejects non BRL documents and oversized files`() {
        val malformed = statement(transaction("incompleto", "-1.00", "Café", "20261201")).replace("</STMTTRN>", "")
        assertTrue(runCatching { OfxImport.read(ByteArrayInputStream(malformed.toByteArray())) }.isFailure)
        val invalidCurrency = statement(transaction("prefix", "-1.00", "Café", "20261201")).replace("<CURDEF>BRL", "<CURDEF>BRLZZ")
        assertTrue(runCatching { OfxImport.read(ByteArrayInputStream(invalidCurrency.toByteArray())) }.isFailure)
        val usd = statement(transaction("usd", "1.00", "Purchase", "20261201")).replace("<CURDEF>BRL", "<CURDEF>USD")
        assertTrue(runCatching { OfxImport.read(ByteArrayInputStream(usd.toByteArray())) }.isFailure)

        val oversized = ByteArray(5 * 1024 * 1024 + 1)
        assertTrue(runCatching { OfxImport.read(ByteArrayInputStream(oversized)) }.isFailure)
    }

    private fun statement(vararg transactions: String, account: String = "123") =
        "<OFX><BANKMSGSRSV1><STMTTRNRS><STMTRS><CURDEF>BRL<BANKACCTFROM><BANKID>001</BANKID><ACCTID>$account</ACCTID><ACCTTYPE>CHECKING</BANKACCTFROM><BANKTRANLIST>${transactions.joinToString("")}</BANKTRANLIST></STMTRS></STMTTRNRS></BANKMSGSRSV1></OFX>"

    private fun transaction(id: String, amount: String, name: String, date: String) =
        "<STMTTRN><TRNTYPE>DEBIT<DTPOSTED>$date<TRNAMT>$amount<FITID>$id<NAME>$name</STMTTRN>"
}
