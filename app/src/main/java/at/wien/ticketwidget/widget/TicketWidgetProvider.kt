package at.wien.ticketwidget.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.util.SizeF
import android.view.View
import android.widget.RemoteViews
import at.wien.ticketwidget.R
import at.wien.ticketwidget.data.BarcodeEngine
import at.wien.ticketwidget.data.OfficialAppLauncher
import at.wien.ticketwidget.data.OfficialTransitApp
import at.wien.ticketwidget.data.TicketPass
import at.wien.ticketwidget.data.TicketRepository
import at.wien.ticketwidget.data.TicketType
import at.wien.ticketwidget.data.ValidityStatus
import at.wien.ticketwidget.ui.TicketInspectionActivity

class TicketWidgetProvider : AppWidgetProvider() {

    override fun onUpdate(
        context: Context,
        appWidgetManager: AppWidgetManager,
        appWidgetIds: IntArray,
    ) {
        val repo = TicketRepository(context)
        appWidgetIds.forEach { appWidgetId ->
            updateWidget(context, appWidgetManager, appWidgetId, repo)
        }
    }

    override fun onAppWidgetOptionsChanged(
        context: Context,
        appWidgetManager: AppWidgetManager,
        appWidgetId: Int,
        newOptions: Bundle,
    ) {
        updateWidget(context, appWidgetManager, appWidgetId, TicketRepository(context))
    }

    override fun onDeleted(context: Context, appWidgetIds: IntArray) {
        val repo = TicketRepository(context)
        appWidgetIds.forEach { repo.clearWidgetPreference(it) }
    }

    override fun onReceive(context: Context, intent: Intent) {
        super.onReceive(context, intent)
        when (intent.action) {
            ACTION_SWITCH_TICKET -> {
                val appWidgetId = intent.getIntExtra(
                    AppWidgetManager.EXTRA_APPWIDGET_ID,
                    AppWidgetManager.INVALID_APPWIDGET_ID,
                )
                if (appWidgetId != AppWidgetManager.INVALID_APPWIDGET_ID) {
                    val repo = TicketRepository(context)
                    repo.cycleNextTicketForWidget(appWidgetId)
                    updateWidget(context, AppWidgetManager.getInstance(context), appWidgetId, repo)
                }
            }

            ACTION_LAUNCH_OFFICIAL_APP -> {
                val appName = intent.getStringExtra(EXTRA_OFFICIAL_APP)
                val deepLink = intent.getStringExtra(EXTRA_DEEP_LINK_URI)
                val app = OfficialTransitApp.fromName(appName)
                OfficialAppLauncher.launch(context, app, deepLink)
            }
        }
    }

    companion object {
        const val ACTION_SWITCH_TICKET = "at.wien.ticketwidget.ACTION_SWITCH_TICKET"
        const val ACTION_LAUNCH_OFFICIAL_APP = "at.wien.ticketwidget.ACTION_LAUNCH_OFFICIAL_APP"
        const val EXTRA_OFFICIAL_APP = "extra_official_app"
        const val EXTRA_DEEP_LINK_URI = "extra_deep_link_uri"
        const val EXTRA_TICKET_ID = "extra_ticket_id"
        const val EXTRA_EDIT_TICKET_ID = "extra_edit_ticket_id"

        fun updateAllWidgets(context: Context) {
            val manager = AppWidgetManager.getInstance(context)
            val component = ComponentName(context, TicketWidgetProvider::class.java)
            val ids = manager.getAppWidgetIds(component)
            val repo = TicketRepository(context)
            ids.forEach { id -> updateWidget(context, manager, id, repo) }
        }

        fun updateWidget(
            context: Context,
            appWidgetManager: AppWidgetManager,
            appWidgetId: Int,
            repo: TicketRepository = TicketRepository(context),
        ) {
            val pass = repo.getActiveTicketForWidget(appWidgetId)
            val nextPass = repo.getNextSwitchTicket(pass.id)

            // Responsive Pixel 10 layouts for Android 12+ (API 31+)
            val compactViews = buildRemoteViews(
                context = context,
                layoutRes = R.layout.widget_ticket_compact,
                appWidgetId = appWidgetId,
                pass = pass,
                nextPass = nextPass,
                mode = WidgetLayoutMode.COMPACT,
            )
            val barViews = buildRemoteViews(
                context = context,
                layoutRes = R.layout.widget_ticket_bar,
                appWidgetId = appWidgetId,
                pass = pass,
                nextPass = nextPass,
                mode = WidgetLayoutMode.BAR,
            )
            val mediumViews = buildRemoteViews(
                context = context,
                layoutRes = R.layout.widget_ticket_medium,
                appWidgetId = appWidgetId,
                pass = pass,
                nextPass = nextPass,
                mode = WidgetLayoutMode.MEDIUM,
            )
            val largeViews = buildRemoteViews(
                context = context,
                layoutRes = R.layout.widget_ticket_large,
                appWidgetId = appWidgetId,
                pass = pass,
                nextPass = nextPass,
                mode = WidgetLayoutMode.LARGE,
            )

            val viewMapping = mapOf(
                SizeF(110f, 56f) to compactViews,
                SizeF(240f, 56f) to barViews,
                SizeF(240f, 120f) to mediumViews,
                SizeF(240f, 195f) to largeViews,
            )

            appWidgetManager.updateAppWidget(appWidgetId, RemoteViews(viewMapping))
        }

        private enum class WidgetLayoutMode { COMPACT, BAR, MEDIUM, LARGE }

        private fun buildRemoteViews(
            context: Context,
            layoutRes: Int,
            appWidgetId: Int,
            pass: TicketPass,
            nextPass: TicketPass?,
            mode: WidgetLayoutMode,
        ): RemoteViews {
            val views = RemoteViews(context.packageName, layoutRes)
            val validity = pass.validityInfo()

            // Dynamic card theme matching Wiener Linien Red / KlimaTicket Ö Green / VOR Teal
            val bgRes = when (pass.type) {
                TicketType.WIENER_LINIEN_JAHRESKARTE -> R.drawable.bg_widget_wiener_linien
                TicketType.KLIMATICKET_OE -> R.drawable.bg_widget_klimaticket
                TicketType.KLIMATICKET_METROPOL -> R.drawable.bg_widget_metropol
            }
            views.setInt(R.id.widget_root, "setBackgroundResource", bgRes)

            // Common header labels
            views.setTextViewText(R.id.tv_brand, pass.type.brandLabel)
            views.setTextViewText(R.id.tv_title, pass.title)

            // PendingIntents
            val inspectIntent = buildInspectPendingIntent(context, appWidgetId, pass.id)
            views.setOnClickPendingIntent(R.id.widget_inspect_area, inspectIntent)

            if (nextPass != null) {
                val switchIntent = buildSwitchPendingIntent(context, appWidgetId)
                views.setViewVisibility(R.id.btn_switch, View.VISIBLE)
                views.setOnClickPendingIntent(R.id.btn_switch, switchIntent)
            } else {
                views.setViewVisibility(R.id.btn_switch, View.GONE)
            }

            if (mode == WidgetLayoutMode.COMPACT) {
                views.setTextViewText(R.id.tv_valid_until, "bis ${validity.formattedUntil}")
                return views
            }

            // Status pill for BAR, MEDIUM, LARGE
            val statusBg = when (validity.status) {
                ValidityStatus.ACTIVE -> R.drawable.bg_status_active
                ValidityStatus.EXPIRING_SOON, ValidityStatus.NOT_YET_VALID -> R.drawable.bg_status_warning
                ValidityStatus.EXPIRED -> R.drawable.bg_status_expired
            }
            views.setTextViewText(R.id.tv_status, validity.status.badgeText)
            views.setInt(R.id.tv_status, "setBackgroundResource", statusBg)

            // Switch button text
            if (nextPass != null) {
                val switchText = if (mode == WidgetLayoutMode.BAR) {
                    if (nextPass.type == TicketType.KLIMATICKET_OE) "Klima" else "Wien"
                } else {
                    nextPass.type.shortSwitchLabel
                }
                views.setTextViewText(R.id.tv_switch_label, switchText)
            }

            // Barcode rendering
            val barcodePx = when (mode) {
                WidgetLayoutMode.BAR -> 180
                WidgetLayoutMode.MEDIUM -> 280
                WidgetLayoutMode.LARGE -> 420
                WidgetLayoutMode.COMPACT -> 160
            }
            val barcodeBitmap = BarcodeEngine.generateBarcodeBitmap(pass, barcodePx)
            if (barcodeBitmap != null) {
                views.setImageViewBitmap(R.id.iv_barcode, barcodeBitmap)
            } else {
                views.setImageViewResource(R.id.iv_barcode, R.drawable.ic_qr_preview)
            }
            views.setOnClickPendingIntent(R.id.btn_qr_quick, inspectIntent)

            if (mode == WidgetLayoutMode.BAR) {
                views.setTextViewText(
                    R.id.tv_meta_line,
                    "${pass.holderName.ifBlank { pass.subtitle }} · bis ${validity.formattedUntil}",
                )
                return views
            }

            // MEDIUM & LARGE details
            views.setTextViewText(R.id.tv_subtitle, pass.subtitle)
            views.setTextViewText(R.id.tv_holder, pass.holderName.ifBlank { "Ticket-Inhaber:in" })

            views.setOnClickPendingIntent(R.id.btn_show_fullscreen, inspectIntent)

            val officialIntent = buildOfficialAppPendingIntent(
                context = context,
                appWidgetId = appWidgetId,
                officialApp = pass.officialApp,
                deepLinkUri = pass.deepLinkUri,
            )
            views.setOnClickPendingIntent(R.id.btn_official_app, officialIntent)

            if (mode == WidgetLayoutMode.MEDIUM) {
                val cardSuffix = if (pass.cardNumber.isNotBlank()) " · ${pass.cardNumber}" else ""
                views.setTextViewText(
                    R.id.tv_validity_line,
                    "Gültig bis ${validity.formattedUntil}$cardSuffix",
                )
                views.setTextViewText(R.id.tv_official_app, pass.officialApp.displayName)
            } else {
                // LARGE layout: include birthDate and cardNumber so edited fields show right on Pixel homescreen
                val identityMeta = buildList {
                    if (pass.birthDate.isNotBlank()) add("Geb. ${pass.birthDate}")
                    if (pass.cardNumber.isNotBlank()) add("Nr. ${pass.cardNumber}")
                }.joinToString(" · ").ifBlank { "Digitales Ticket" }
                views.setTextViewText(R.id.tv_card_number, identityMeta)
                views.setTextViewText(
                    R.id.tv_validity_line,
                    "Gültig: ${validity.formattedFrom} – ${validity.formattedUntil}",
                )
                val daysText = when {
                    validity.daysRemaining < 0 -> "Abgelaufen seit ${-validity.daysRemaining} Tagen"
                    validity.daysRemaining == 0L -> "Heute letzter Gültigkeitstag"
                    validity.daysRemaining == 1L -> "Noch 1 Tag gültig"
                    else -> "Noch ${validity.daysRemaining} Tage gültig"
                }
                views.setTextViewText(R.id.tv_days_remaining, daysText)
                views.setProgressBar(
                    R.id.progress_validity,
                    100,
                    (validity.progressFraction * 100).toInt().coerceIn(2, 100),
                    false,
                )
                views.setTextViewText(
                    R.id.tv_official_app,
                    "${pass.officialApp.displayName} öffnen",
                )
            }

            return views
        }

        private fun buildInspectPendingIntent(
            context: Context,
            appWidgetId: Int,
            ticketId: String,
        ): PendingIntent {
            val intent = Intent(context, TicketInspectionActivity::class.java).apply {
                putExtra(EXTRA_TICKET_ID, ticketId)
                putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, appWidgetId)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
            }
            return PendingIntent.getActivity(
                context,
                appWidgetId * 10 + 1,
                intent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
            )
        }

        private fun buildSwitchPendingIntent(
            context: Context,
            appWidgetId: Int,
        ): PendingIntent {
            val intent = Intent(context, TicketWidgetProvider::class.java).apply {
                action = ACTION_SWITCH_TICKET
                putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, appWidgetId)
            }
            return PendingIntent.getBroadcast(
                context,
                appWidgetId * 10 + 2,
                intent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
            )
        }

        private fun buildOfficialAppPendingIntent(
            context: Context,
            appWidgetId: Int,
            officialApp: OfficialTransitApp,
            deepLinkUri: String,
        ): PendingIntent {
            val intent = Intent(context, TicketWidgetProvider::class.java).apply {
                action = ACTION_LAUNCH_OFFICIAL_APP
                putExtra(EXTRA_OFFICIAL_APP, officialApp.name)
                putExtra(EXTRA_DEEP_LINK_URI, deepLinkUri)
            }
            return PendingIntent.getBroadcast(
                context,
                appWidgetId * 10 + 3,
                intent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
            )
        }
    }
}
