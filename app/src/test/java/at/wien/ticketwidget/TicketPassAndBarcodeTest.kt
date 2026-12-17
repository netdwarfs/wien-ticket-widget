package at.wien.ticketwidget

import at.wien.ticketwidget.data.BarcodeEngine
import at.wien.ticketwidget.data.BarcodeKind
import at.wien.ticketwidget.data.OfficialTransitApp
import at.wien.ticketwidget.data.TicketPass
import at.wien.ticketwidget.data.TicketRepository
import at.wien.ticketwidget.data.TicketType
import at.wien.ticketwidget.data.ValidityStatus
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

class TicketPassAndBarcodeTest {

    @Test
    fun `json roundtrip preserves all Wiener Linien, KlimaTicket, and deepLink fields`() {
        val pass = TicketPass(
            id = "klimaticket_oe",
            type = TicketType.KLIMATICKET_OE,
            title = "KlimaTicket Ö Classic",
            subtitle = "Österreichweit · Alle Öffis",
            holderName = "Anna Beispiel",
            birthDate = "03.09.1992",
            cardNumber = "KT-AT-771234",
            validFromIso = "2026-01-01",
            validUntilIso = "2026-12-31",
            barcodeKind = BarcodeKind.AZTEC,
            barcodePayload = "KLIMATICKET-OE|KT-AT-771234",
            barcodeImagePath = null,
            holderPhotoPath = "/tmp/photo.png",
            officialApp = OfficialTransitApp.OEBB,
            deepLinkUri = "oebb://tickets",
            enabledInWidget = true,
        )

        val restored = TicketPass.fromJson(pass.toJson())
        assertEquals(pass, restored)
    }

    @Test
    fun `flexible date parsing handles German dd_MM_yyyy and ISO formats seamlessly`() {
        assertEquals(LocalDate.of(1995, 5, 14), TicketPass.parseFlexibleDate("14.05.1995"))
        assertEquals(LocalDate.of(2026, 12, 31), TicketPass.parseFlexibleDate("2026-12-31"))
        assertEquals("2026-01-01", TicketPass.normalizeToIso("01.01.2026"))
        assertEquals("14.05.1995", TicketPass.normalizeToGerman("1995-05-14"))

        val roundtrip = TicketPass.fromEpochMillisUtc(
            TicketPass.toEpochMillisUtc(LocalDate.of(2026, 12, 17))
        )
        assertEquals(LocalDate.of(2026, 12, 17), roundtrip)
    }

    @Test
    fun `validityInfo computes active, expiring soon, expired, and future states accurately`() {
        val pass = TicketPass(
            id = "wl_jahreskarte",
            type = TicketType.WIENER_LINIEN_JAHRESKARTE,
            title = "Jahreskarte WIEN",
            subtitle = "Kernzone 100 · Wien",
            holderName = "Max Mustermann",
            birthDate = "14.05.1995",
            cardNumber = "WL-2026-849201",
            validFromIso = "01.01.2026",
            validUntilIso = "31.12.2026",
            barcodeKind = BarcodeKind.QR_CODE,
            barcodePayload = "WL-TEST",
        )

        val midYear = pass.validityInfo(LocalDate.of(2026, 6, 15))
        assertEquals(ValidityStatus.ACTIVE, midYear.status)
        assertEquals("01.01.2026", midYear.formattedFrom)
        assertEquals("31.12.2026", midYear.formattedUntil)
        assertTrue(midYear.daysRemaining > 180)
        assertTrue(midYear.progressFraction in 0.4f..0.5f)

        val expiringSoon = pass.validityInfo(LocalDate.of(2026, 12, 17))
        assertEquals(ValidityStatus.EXPIRING_SOON, expiringSoon.status)
        assertEquals(14L, expiringSoon.daysRemaining)

        val expired = pass.validityInfo(LocalDate.of(2027, 1, 5))
        assertEquals(ValidityStatus.EXPIRED, expired.status)
        assertEquals(-5L, expired.daysRemaining)

        val future = pass.validityInfo(LocalDate.of(2025, 12, 20))
        assertEquals(ValidityStatus.NOT_YET_VALID, future.status)
    }

    @Test
    fun `barcode engine encodes both QR and Aztec codes`() {
        val qrMatrix = BarcodeEngine.encodeMatrix(
            payload = "WL-JK-WIEN|WL-2026-849201",
            kind = BarcodeKind.QR_CODE,
            sizePx = 256,
        )
        assertNotNull(qrMatrix)
        assertEquals(256, qrMatrix!!.width)

        val aztecMatrix = BarcodeEngine.encodeMatrix(
            payload = "KLIMATICKET-OE|KT-AT-9048123",
            kind = BarcodeKind.AZTEC,
            sizePx = 256,
        )
        assertNotNull(aztecMatrix)
        assertEquals(256, aztecMatrix!!.width)

        val imageOnly = BarcodeEngine.encodeMatrix(
            payload = "ignored",
            kind = BarcodeKind.IMAGE_ONLY,
            sizePx = 256,
        )
        assertNull(imageOnly)
    }

    @Test
    fun `default tickets enable both Wiener Linien Jahreskarte and KlimaTicket Oe in widget`() {
        val defaults = TicketRepository.defaultTickets(LocalDate.of(2026, 12, 17))
        assertEquals(3, defaults.size)
        val enabledTypes = defaults.filter { it.enabledInWidget }.map { it.type }
        assertEquals(
            listOf(TicketType.WIENER_LINIEN_JAHRESKARTE, TicketType.KLIMATICKET_OE),
            enabledTypes,
        )
    }
}
