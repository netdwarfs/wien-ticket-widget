package at.wien.ticketwidget.data

import android.content.Context
import android.content.Intent
import android.net.Uri

enum class LaunchOutcome(val userMessage: String) {
    DEEP_LINK_IN_APP("Deep-Link direkt in der App geöffnet"),
    WEB_URL("Im Browser / Ticketshop geöffnet"),
    APP_MAIN_LAUNCHED("Offizielle App direkt gestartet (kein Deep-Link-Filter registriert)"),
    PLAY_STORE_FALLBACK("App nicht installiert – Google Play Store geöffnet"),
}

object OfficialAppLauncher {

    fun isInstalled(context: Context, app: OfficialTransitApp): Boolean {
        return context.packageManager.getLaunchIntentForPackage(app.packageName) != null
    }

    /**
     * Checks whether the target official app declares an intent-filter matching [uriString].
     */
    fun canHandleDeepLink(context: Context, app: OfficialTransitApp, uriString: String): Boolean {
        if (uriString.isBlank()) return false
        val uri = runCatching { Uri.parse(uriString.trim()) }.getOrNull() ?: return false
        val intent = Intent(Intent.ACTION_VIEW, uri).apply {
            setPackage(app.packageName)
        }
        return intent.resolveActivity(context.packageManager) != null
    }

    /**
     * Launches the configured deep link into WienMobil / ÖBB / WESTbahn when supported by the
     * installed app, opens an https:// ticketshop URL directly if configured, or seamlessly falls
     * back to launching the official app (and finally Google Play if not installed).
     */
    fun launch(
        context: Context,
        app: OfficialTransitApp,
        deepLinkUri: String? = null,
    ): LaunchOutcome {
        val pm = context.packageManager
        val customUri = deepLinkUri?.trim().orEmpty()

        // 1. If the user configured an explicit https:// web link (e.g. WienMobil Web-Ticketshop)
        if (customUri.startsWith("https://", ignoreCase = true) ||
            customUri.startsWith("http://", ignoreCase = true)
        ) {
            // Try inside target app first if it claims the domain via App Links
            val appWebIntent = Intent(Intent.ACTION_VIEW, Uri.parse(customUri)).apply {
                setPackage(app.packageName)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            if (appWebIntent.resolveActivity(pm) != null) {
                context.startActivity(appWebIntent)
                return LaunchOutcome.DEEP_LINK_IN_APP
            }
            val browserIntent = Intent(Intent.ACTION_VIEW, Uri.parse(customUri)).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(browserIntent)
            return LaunchOutcome.WEB_URL
        }

        // 2. Try user-specified custom URI scheme directly against the official app package
        if (customUri.isNotBlank() && canHandleDeepLink(context, app, customUri)) {
            val deepIntent = Intent(Intent.ACTION_VIEW, Uri.parse(customUri)).apply {
                setPackage(app.packageName)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(deepIntent)
            return LaunchOutcome.DEEP_LINK_IN_APP
        }

        // 3. Probe known candidate deep links for this official app package
        for (candidate in app.candidateDeepLinks) {
            if (canHandleDeepLink(context, app, candidate)) {
                val deepIntent = Intent(Intent.ACTION_VIEW, Uri.parse(candidate)).apply {
                    setPackage(app.packageName)
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
                context.startActivity(deepIntent)
                return LaunchOutcome.DEEP_LINK_IN_APP
            }
        }

        // 4. Seamless fallback: launch the official app main activity directly
        val launchIntent = pm.getLaunchIntentForPackage(app.packageName)
        if (launchIntent != null) {
            launchIntent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            context.startActivity(launchIntent)
            return LaunchOutcome.APP_MAIN_LAUNCHED
        }

        // 5. Final fallback: open Play Store listing for the official app
        val marketIntent = Intent(
            Intent.ACTION_VIEW,
            Uri.parse("market://details?id=${app.packageName}")
        ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)

        runCatching {
            context.startActivity(marketIntent)
        }.onFailure {
            val webIntent = Intent(
                Intent.ACTION_VIEW,
                Uri.parse("https://play.google.com/store/apps/details?id=${app.packageName}")
            ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            context.startActivity(webIntent)
        }
        return LaunchOutcome.PLAY_STORE_FALLBACK
    }
}
