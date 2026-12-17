package at.wien.ticketwidget.data

import android.content.Context
import android.graphics.Bitmap
import org.json.JSONArray
import java.io.File
import java.io.FileOutputStream
import java.time.LocalDate

class TicketRepository(private val context: Context) {

    private val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    fun getAllTickets(): List<TicketPass> {
        val raw = prefs.getString(KEY_TICKETS_JSON, null)
        if (raw.isNullOrBlank()) {
            val defaults = defaultTickets()
            saveAllTickets(defaults)
            return defaults
        }
        return runCatching {
            val arr = JSONArray(raw)
            (0 until arr.length()).map { TicketPass.fromJson(arr.getJSONObject(it)) }
        }.getOrElse {
            val defaults = defaultTickets()
            saveAllTickets(defaults)
            defaults
        }
    }

    fun getWidgetTickets(): List<TicketPass> {
        val all = getAllTickets()
        val enabled = all.filter { it.enabledInWidget }
        return enabled.ifEmpty { all }
    }

    fun getTicketById(id: String?): TicketPass? {
        if (id.isNullOrBlank()) return null
        return getAllTickets().firstOrNull { it.id == id }
    }

    fun saveTicket(updated: TicketPass): List<TicketPass> {
        val current = getAllTickets().toMutableList()
        val index = current.indexOfFirst { it.id == updated.id }
        if (index >= 0) {
            current[index] = updated
        } else {
            current.add(updated)
        }
        saveAllTickets(current)
        return current
    }

    fun saveAllTickets(tickets: List<TicketPass>) {
        val array = JSONArray()
        tickets.forEach { array.put(it.toJson()) }
        prefs.edit().putString(KEY_TICKETS_JSON, array.toString()).apply()
    }

    fun getActiveTicketForWidget(appWidgetId: Int): TicketPass {
        val widgetTickets = getWidgetTickets()
        val savedId = prefs.getString(widgetKey(appWidgetId), null)
            ?: prefs.getString(KEY_DEFAULT_ACTIVE_ID, null)
        return widgetTickets.firstOrNull { it.id == savedId }
            ?: widgetTickets.firstOrNull()
            ?: defaultTickets().first()
    }

    fun setActiveTicketForWidget(appWidgetId: Int, ticketId: String) {
        prefs.edit()
            .putString(widgetKey(appWidgetId), ticketId)
            .putString(KEY_DEFAULT_ACTIVE_ID, ticketId)
            .apply()
    }

    fun cycleNextTicketForWidget(appWidgetId: Int): TicketPass {
        val tickets = getWidgetTickets()
        if (tickets.isEmpty()) return defaultTickets().first()
        val current = getActiveTicketForWidget(appWidgetId)
        val currentIndex = tickets.indexOfFirst { it.id == current.id }
        val next = tickets[(currentIndex + 1).mod(tickets.size)]
        setActiveTicketForWidget(appWidgetId, next.id)
        return next
    }

    fun getNextSwitchTicket(currentTicketId: String): TicketPass? {
        val tickets = getWidgetTickets()
        if (tickets.size <= 1) return null
        val currentIndex = tickets.indexOfFirst { it.id == currentTicketId }
        return tickets[(currentIndex + 1).mod(tickets.size)]
    }

    fun clearWidgetPreference(appWidgetId: Int) {
        prefs.edit().remove(widgetKey(appWidgetId)).apply()
    }

    fun saveBitmapAsset(fileName: String, bitmap: Bitmap): String {
        val dir = File(context.filesDir, "pass_assets").apply { mkdirs() }
        val file = File(dir, fileName)
        FileOutputStream(file).use { out ->
            bitmap.compress(Bitmap.CompressFormat.PNG, 100, out)
        }
        return file.absolutePath
    }

    fun deleteAsset(path: String?) {
        if (path.isNullOrBlank()) return
        runCatching { File(path).delete() }
    }

    companion object {
        private const val PREFS_NAME = "wien_ticket_widget_prefs"
        private const val KEY_TICKETS_JSON = "tickets_json_v1"
        private const val KEY_DEFAULT_ACTIVE_ID = "default_active_ticket_id"

        private fun widgetKey(appWidgetId: Int) = "widget_${appWidgetId}_ticket_id"

        fun defaultTickets(today: LocalDate = LocalDate.now()): List<TicketPass> {
            val start = today.withDayOfMonth(1)
            val end = start.plusYears(1).minusDays(1)
            return listOf(
                TicketPass(
                    id = "wl_jahreskarte",
                    type = TicketType.WIENER_LINIEN_JAHRESKARTE,
                    title = "Jahreskarte WIEN",
                    subtitle = "Kernzone 100 · Wien",
                    holderName = "Max Mustermann",
                    birthDate = "14.05.1995",
                    cardNumber = "WL-2026-849201",
                    validFromIso = start.toString(),
                    validUntilIso = end.toString(),
                    barcodeKind = BarcodeKind.QR_CODE,
                    barcodePayload = "WL-JK-WIEN|WL-2026-849201|Max Mustermann|$start|$end",
                    officialApp = OfficialTransitApp.WIEN_MOBIL,
                    enabledInWidget = true,
                ),
                TicketPass(
                    id = "klimaticket_oe",
                    type = TicketType.KLIMATICKET_OE,
                    title = "KlimaTicket Ö Classic",
                    subtitle = "Österreichweit · Alle Öffis",
                    holderName = "Max Mustermann",
                    birthDate = "14.05.1995",
                    cardNumber = "KT-AT-9048123",
                    validFromIso = start.toString(),
                    validUntilIso = end.toString(),
                    barcodeKind = BarcodeKind.AZTEC,
                    barcodePayload = "KLIMATICKET-OE|KT-AT-9048123|Max Mustermann|$start|$end",
                    officialApp = OfficialTransitApp.OEBB,
                    enabledInWidget = true,
                ),
                TicketPass(
                    id = "vor_metropol",
                    type = TicketType.KLIMATICKET_METROPOL,
                    title = "KlimaTicket MetropolRegion",
                    subtitle = "Wien · NÖ · Burgenland",
                    holderName = "Max Mustermann",
                    birthDate = "14.05.1995",
                    cardNumber = "VOR-MR-551290",
                    validFromIso = start.toString(),
                    validUntilIso = end.toString(),
                    barcodeKind = BarcodeKind.QR_CODE,
                    barcodePayload = "VOR-METROPOL|VOR-MR-551290|Max Mustermann|$start|$end",
                    officialApp = OfficialTransitApp.WIEN_MOBIL,
                    enabledInWidget = false,
                ),
            )
        }
    }
}
