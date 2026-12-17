package at.wien.ticketwidget.data

import org.json.JSONObject
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import java.time.temporal.ChronoUnit

enum class TicketType(
    val brandLabel: String,
    val shortSwitchLabel: String,
    val defaultTitle: String,
    val defaultSubtitle: String,
    val defaultOfficialApp: OfficialTransitApp,
    val defaultBarcodeKind: BarcodeKind,
    val defaultDeepLinkUri: String,
) {
    WIENER_LINIEN_JAHRESKARTE(
        brandLabel = "WIENER LINIEN",
        shortSwitchLabel = "Jahreskarte",
        defaultTitle = "Jahreskarte WIEN",
        defaultSubtitle = "Kernzone 100 · Wien",
        defaultOfficialApp = OfficialTransitApp.WIEN_MOBIL,
        defaultBarcodeKind = BarcodeKind.QR_CODE,
        defaultDeepLinkUri = "wienmobil://tickets",
    ),
    KLIMATICKET_OE(
        brandLabel = "KlimaTicket Ö",
        shortSwitchLabel = "KlimaTicket Ö",
        defaultTitle = "KlimaTicket Ö Classic",
        defaultSubtitle = "Österreichweit · Alle Öffis",
        defaultOfficialApp = OfficialTransitApp.OEBB,
        defaultBarcodeKind = BarcodeKind.AZTEC,
        defaultDeepLinkUri = "oebb://tickets",
    ),
    KLIMATICKET_METROPOL(
        brandLabel = "VOR KlimaTicket",
        shortSwitchLabel = "MetropolRegion",
        defaultTitle = "KlimaTicket MetropolRegion",
        defaultSubtitle = "Wien · NÖ · Burgenland",
        defaultOfficialApp = OfficialTransitApp.WIEN_MOBIL,
        defaultBarcodeKind = BarcodeKind.QR_CODE,
        defaultDeepLinkUri = "wienmobil://tickets",
    );

    companion object {
        fun fromName(name: String?): TicketType =
            entries.firstOrNull { it.name == name } ?: WIENER_LINIEN_JAHRESKARTE
    }
}

enum class BarcodeKind(val displayName: String) {
    AZTEC("Aztec-Code (ÖBB / KlimaTicket)"),
    QR_CODE("QR-Code (Wiener Linien)"),
    IMAGE_ONLY("Importiertes Bild / Screenshot");

    companion object {
        fun fromName(name: String?): BarcodeKind =
            entries.firstOrNull { it.name == name } ?: QR_CODE
    }
}

enum class OfficialTransitApp(
    val packageName: String,
    val displayName: String,
    val candidateDeepLinks: List<String>,
    val webTicketsUrl: String,
) {
    WIEN_MOBIL(
        packageName = "at.wienerlinien.wienmobillab",
        displayName = "WienMobil",
        candidateDeepLinks = listOf(
            "wienmobil://tickets",
            "wienmobil://my-tickets",
            "wienmobil://home",
        ),
        webTicketsUrl = "https://shop.wienmobil.at/",
    ),
    OEBB(
        packageName = "at.oebb.ts",
        displayName = "ÖBB",
        candidateDeepLinks = listOf(
            "oebb://tickets",
            "oebb://cards",
        ),
        webTicketsUrl = "https://tickets.oebb.at/",
    ),
    WESTBAHN(
        packageName = "at.westbahn.app",
        displayName = "WESTbahn",
        candidateDeepLinks = listOf(
            "westbahn://tickets",
        ),
        webTicketsUrl = "https://westbahn.at/",
    );

    companion object {
        fun fromName(name: String?): OfficialTransitApp =
            entries.firstOrNull { it.name == name } ?: WIEN_MOBIL
    }
}

enum class ValidityStatus(val badgeText: String) {
    ACTIVE("AKTIV"),
    EXPIRING_SOON("LÄUFT BALD AB"),
    EXPIRED("ABGELAUFEN"),
    NOT_YET_VALID("AB STARTDATUM"),
}

data class ValidityInfo(
    val status: ValidityStatus,
    val daysRemaining: Long,
    val progressFraction: Float,
    val formattedFrom: String,
    val formattedUntil: String,
)

data class TicketPass(
    val id: String,
    val type: TicketType,
    val title: String,
    val subtitle: String,
    val holderName: String,
    val birthDate: String,
    val cardNumber: String,
    val validFromIso: String,
    val validUntilIso: String,
    val barcodeKind: BarcodeKind,
    val barcodePayload: String,
    val barcodeImagePath: String? = null,
    val holderPhotoPath: String? = null,
    val officialApp: OfficialTransitApp = type.defaultOfficialApp,
    val deepLinkUri: String = type.defaultDeepLinkUri,
    val enabledInWidget: Boolean = true,
) {
    fun validityInfo(today: LocalDate = LocalDate.now()): ValidityInfo {
        val from = parseFlexibleDate(validFromIso) ?: today.minusMonths(2)
        val until = parseFlexibleDate(validUntilIso) ?: today.plusMonths(10)
        val totalDays = ChronoUnit.DAYS.between(from, until).coerceAtLeast(1L)
        val elapsedDays = ChronoUnit.DAYS.between(from, today)
        val remainingDays = ChronoUnit.DAYS.between(today, until)

        val status = when {
            today.isBefore(from) -> ValidityStatus.NOT_YET_VALID
            remainingDays < 0 -> ValidityStatus.EXPIRED
            remainingDays <= 30 -> ValidityStatus.EXPIRING_SOON
            else -> ValidityStatus.ACTIVE
        }

        val progress = (elapsedDays.toFloat() / totalDays.toFloat()).coerceIn(0f, 1f)

        return ValidityInfo(
            status = status,
            daysRemaining = remainingDays,
            progressFraction = progress,
            formattedFrom = from.format(DISPLAY_DATE_FMT),
            formattedUntil = until.format(DISPLAY_DATE_FMT),
        )
    }

    fun toJson(): JSONObject = JSONObject().apply {
        put("id", id)
        put("type", type.name)
        put("title", title)
        put("subtitle", subtitle)
        put("holderName", holderName)
        put("birthDate", birthDate)
        put("cardNumber", cardNumber)
        put("validFromIso", validFromIso)
        put("validUntilIso", validUntilIso)
        put("barcodeKind", barcodeKind.name)
        put("barcodePayload", barcodePayload)
        put("barcodeImagePath", barcodeImagePath ?: JSONObject.NULL)
        put("holderPhotoPath", holderPhotoPath ?: JSONObject.NULL)
        put("officialApp", officialApp.name)
        put("deepLinkUri", deepLinkUri)
        put("enabledInWidget", enabledInWidget)
    }

    companion object {
        val DISPLAY_DATE_FMT: DateTimeFormatter = DateTimeFormatter.ofPattern("dd.MM.yyyy")

        /**
         * Parses both German display dates (dd.MM.yyyy) and ISO-8601 dates (yyyy-MM-dd).
         */
        fun parseFlexibleDate(raw: String?): LocalDate? {
            if (raw.isNullOrBlank()) return null
            val trimmed = raw.trim()
            return runCatching { LocalDate.parse(trimmed) }.getOrNull()
                ?: runCatching { LocalDate.parse(trimmed, DISPLAY_DATE_FMT) }.getOrNull()
        }

        fun formatGermanDate(date: LocalDate): String = date.format(DISPLAY_DATE_FMT)

        fun toEpochMillisUtc(date: LocalDate): Long =
            date.atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli()

        fun fromEpochMillisUtc(millis: Long): LocalDate =
            Instant.ofEpochMilli(millis).atZone(ZoneOffset.UTC).toLocalDate()

        fun normalizeToIso(raw: String?, fallback: LocalDate = LocalDate.now()): String =
            (parseFlexibleDate(raw) ?: fallback).toString()

        fun normalizeToGerman(raw: String?): String {
            val parsed = parseFlexibleDate(raw) ?: return raw?.trim().orEmpty()
            return parsed.format(DISPLAY_DATE_FMT)
        }

        fun fromJson(obj: JSONObject): TicketPass {
            val type = TicketType.fromName(obj.optString("type"))
            return TicketPass(
                id = obj.optString("id", type.name.lowercase()),
                type = type,
                title = obj.optString("title", type.defaultTitle),
                subtitle = obj.optString("subtitle", type.defaultSubtitle),
                holderName = obj.optString("holderName", ""),
                birthDate = obj.optString("birthDate", ""),
                cardNumber = obj.optString("cardNumber", ""),
                validFromIso = obj.optString("validFromIso", ""),
                validUntilIso = obj.optString("validUntilIso", ""),
                barcodeKind = BarcodeKind.fromName(obj.optString("barcodeKind", type.defaultBarcodeKind.name)),
                barcodePayload = obj.optString("barcodePayload", ""),
                barcodeImagePath = obj.optString("barcodeImagePath").takeIf { it.isNotBlank() && it != "null" },
                holderPhotoPath = obj.optString("holderPhotoPath").takeIf { it.isNotBlank() && it != "null" },
                officialApp = OfficialTransitApp.fromName(obj.optString("officialApp", type.defaultOfficialApp.name)),
                deepLinkUri = obj.optString("deepLinkUri", type.defaultDeepLinkUri),
                enabledInWidget = obj.optBoolean("enabledInWidget", true),
            )
        }
    }
}
