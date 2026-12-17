package at.wien.ticketwidget.ui

import android.appwidget.AppWidgetManager
import android.content.Intent
import android.os.Bundle
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.rounded.BrightnessHigh
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Verified
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import at.wien.ticketwidget.MainActivity
import at.wien.ticketwidget.data.BarcodeEngine
import at.wien.ticketwidget.data.OfficialAppLauncher
import at.wien.ticketwidget.data.TicketPass
import at.wien.ticketwidget.data.TicketRepository
import at.wien.ticketwidget.data.ValidityStatus
import at.wien.ticketwidget.ui.theme.WienTicketTheme
import at.wien.ticketwidget.ui.theme.cardGradientColors
import at.wien.ticketwidget.widget.TicketWidgetProvider
import kotlinx.coroutines.delay
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter

class TicketInspectionActivity : ComponentActivity() {

    private var previousBrightness: Float = WindowManager.LayoutParams.BRIGHTNESS_OVERRIDE_NONE

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        // Boost screen brightness to maximum for fast conductor barcode scanning
        previousBrightness = window.attributes.screenBrightness
        setScreenBrightness(1.0f)

        val repo = TicketRepository(this)
        val tickets = repo.getAllTickets()
        val requestedId = intent.getStringExtra(TicketWidgetProvider.EXTRA_TICKET_ID)
        val appWidgetId = intent.getIntExtra(
            AppWidgetManager.EXTRA_APPWIDGET_ID,
            AppWidgetManager.INVALID_APPWIDGET_ID,
        )
        val initialPass = repo.getTicketById(requestedId)
            ?: if (appWidgetId != AppWidgetManager.INVALID_APPWIDGET_ID) {
                repo.getActiveTicketForWidget(appWidgetId)
            } else {
                tickets.first()
            }

        setContent {
            WienTicketTheme(darkTheme = true) {
                TicketInspectionScreen(
                    tickets = tickets,
                    initialTicketId = initialPass.id,
                    onSelectTicket = { chosen ->
                        if (appWidgetId != AppWidgetManager.INVALID_APPWIDGET_ID) {
                            repo.setActiveTicketForWidget(appWidgetId, chosen.id)
                            TicketWidgetProvider.updateAllWidgets(this)
                        }
                    },
                    onEditTicket = { pass ->
                        startActivity(
                            Intent(this, MainActivity::class.java).apply {
                                putExtra(TicketWidgetProvider.EXTRA_EDIT_TICKET_ID, pass.id)
                                addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP)
                            }
                        )
                        finish()
                    },
                    onOpenOfficialApp = { pass ->
                        OfficialAppLauncher.launch(this, pass.officialApp, pass.deepLinkUri)
                    },
                    onClose = { finish() },
                )
            }
        }
    }

    override fun onDestroy() {
        setScreenBrightness(previousBrightness)
        super.onDestroy()
    }

    private fun setScreenBrightness(value: Float) {
        val params = window.attributes
        params.screenBrightness = value
        window.attributes = params
    }
}

@Composable
private fun TicketInspectionScreen(
    tickets: List<TicketPass>,
    initialTicketId: String,
    onSelectTicket: (TicketPass) -> Unit,
    onEditTicket: (TicketPass) -> Unit,
    onOpenOfficialApp: (TicketPass) -> Unit,
    onClose: () -> Unit,
) {
    var activeId by remember { mutableStateOf(initialTicketId) }
    val pass = tickets.firstOrNull { it.id == activeId } ?: tickets.first()
    val validity = remember(pass) { pass.validityInfo() }
    val gradient = remember(pass.type) { cardGradientColors(pass.type) }

    val barcodeBitmap = remember(pass.id, pass.barcodeKind, pass.barcodePayload, pass.barcodeImagePath) {
        BarcodeEngine.generateBarcodeBitmap(pass, 720)
    }
    val holderPhoto = remember(pass.holderPhotoPath) {
        pass.holderPhotoPath?.let { BarcodeEngine.loadBitmapFromPath(it, 240) }
    }

    var liveClock by remember { mutableStateOf(currentClockString()) }
    LaunchedEffect(Unit) {
        while (true) {
            liveClock = currentClockString()
            delay(1000L)
        }
    }

    Scaffold(
        containerColor = Color(0xFF0C0F14),
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 18.dp, vertical = 12.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            // Top controls + edit + close
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.BrightnessHigh,
                        contentDescription = null,
                        tint = Color(0xFFFDE047),
                        modifier = Modifier.size(18.dp),
                    )
                    Text(
                        text = "Vorzeige-Modus · 100 %",
                        color = Color.White.copy(alpha = 0.85f),
                        style = MaterialTheme.typography.labelMedium,
                    )
                }

                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onClick = { onEditTicket(pass) }) {
                        Icon(
                            imageVector = Icons.Rounded.Edit,
                            contentDescription = "Daten bearbeiten",
                            tint = Color.White,
                        )
                    }
                    IconButton(onClick = onClose) {
                        Icon(
                            imageVector = Icons.Rounded.Close,
                            contentDescription = "Schließen",
                            tint = Color.White,
                        )
                    }
                }
            }

            // Ticket switcher strip (Jahreskarte <-> KlimaTicket Ö <-> VOR)
            if (tickets.size > 1) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState())
                        .padding(vertical = 8.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    tickets.forEach { item ->
                        val selected = item.id == pass.id
                        val pillColors = cardGradientColors(item.type)
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(999.dp))
                                .background(
                                    if (selected) Brush.horizontalGradient(pillColors)
                                    else Brush.horizontalGradient(listOf(Color(0xFF1F242D), Color(0xFF1F242D)))
                                )
                                .border(
                                    width = 1.dp,
                                    color = if (selected) Color.White.copy(alpha = 0.65f) else Color.White.copy(alpha = 0.14f),
                                    shape = RoundedCornerShape(999.dp),
                                )
                                .clickable {
                                    activeId = item.id
                                    onSelectTicket(item)
                                }
                                .padding(horizontal = 14.dp, vertical = 8.dp),
                        ) {
                            Text(
                                text = item.type.shortSwitchLabel,
                                color = Color.White,
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                            )
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(6.dp))

            // Main high-contrast digital pass card
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(28.dp))
                    .background(Brush.linearGradient(gradient))
                    .border(
                        width = 1.dp,
                        color = Color.White.copy(alpha = 0.25f),
                        shape = RoundedCornerShape(28.dp),
                    )
                    .padding(20.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                // Header: Brand + Live Time Stamp
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Surface(
                        color = Color.White.copy(alpha = 0.18f),
                        shape = RoundedCornerShape(999.dp),
                    ) {
                        Text(
                            text = pass.type.brandLabel,
                            color = Color.White,
                            fontWeight = FontWeight.Bold,
                            letterSpacing = 0.8.sp,
                            style = MaterialTheme.typography.labelMedium,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 5.dp),
                        )
                    }

                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp),
                        modifier = Modifier
                            .clip(RoundedCornerShape(999.dp))
                            .background(
                                when (validity.status) {
                                    ValidityStatus.ACTIVE -> Color(0xCC065F46)
                                    ValidityStatus.EXPIRING_SOON, ValidityStatus.NOT_YET_VALID -> Color(0xCC92400E)
                                    ValidityStatus.EXPIRED -> Color(0xCC7F1D1D)
                                }
                            )
                            .padding(horizontal = 10.dp, vertical = 4.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Verified,
                            contentDescription = null,
                            tint = Color.White,
                            modifier = Modifier.size(14.dp),
                        )
                        Text(
                            text = validity.status.badgeText,
                            color = Color.White,
                            fontWeight = FontWeight.Bold,
                            style = MaterialTheme.typography.labelSmall,
                        )
                    }
                }

                Spacer(modifier = Modifier.height(14.dp))

                Text(
                    text = pass.title,
                    color = Color.White,
                    style = MaterialTheme.typography.headlineSmall,
                    fontWeight = FontWeight.Bold,
                )
                Text(
                    text = pass.subtitle,
                    color = Color.White.copy(alpha = 0.86f),
                    style = MaterialTheme.typography.bodyMedium,
                )

                Spacer(modifier = Modifier.height(18.dp))

                // Pure white scannable QR / Aztec container
                Surface(
                    color = Color.White,
                    shape = RoundedCornerShape(22.dp),
                    shadowElevation = 6.dp,
                    modifier = Modifier
                        .fillMaxWidth(0.86f)
                        .aspectRatio(1f),
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(16.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        if (barcodeBitmap != null) {
                            Image(
                                bitmap = barcodeBitmap.asImageBitmap(),
                                contentDescription = "Ticket Barcode",
                                contentScale = ContentScale.Fit,
                                modifier = Modifier.fillMaxSize(),
                            )
                        } else {
                            Text(
                                text = "Kein Code hinterlegt.\nIn der App Screenshot importieren.",
                                color = Color(0xFF1F2937),
                                style = MaterialTheme.typography.bodyMedium,
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.height(10.dp))

                // Live Clock Stamp (confirms active screen, not a frozen image)
                Text(
                    text = liveClock,
                    color = Color.White.copy(alpha = 0.92f),
                    fontFamily = FontFamily.Monospace,
                    fontWeight = FontWeight.SemiBold,
                    style = MaterialTheme.typography.labelLarge,
                )

                Spacer(modifier = Modifier.height(16.dp))

                // Holder info card
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(18.dp))
                        .background(Color.Black.copy(alpha = 0.24f))
                        .padding(14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    if (holderPhoto != null) {
                        Image(
                            bitmap = holderPhoto.asImageBitmap(),
                            contentDescription = "Inhaberfoto",
                            contentScale = ContentScale.Crop,
                            modifier = Modifier
                                .size(54.dp)
                                .clip(CircleShape)
                                .border(2.dp, Color.White.copy(alpha = 0.7f), CircleShape),
                        )
                        Spacer(modifier = Modifier.width(12.dp))
                    }

                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = pass.holderName.ifBlank { "Ticket-Inhaber:in" },
                            color = Color.White,
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                        )
                        val secondLine = buildList {
                            if (pass.birthDate.isNotBlank()) add("Geb. ${pass.birthDate}")
                            if (pass.cardNumber.isNotBlank()) add("Nr. ${pass.cardNumber}")
                        }.joinToString(" · ")
                        if (secondLine.isNotBlank()) {
                            Text(
                                text = secondLine,
                                color = Color.White.copy(alpha = 0.82f),
                                style = MaterialTheme.typography.bodySmall,
                            )
                        }
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            text = "Gültig: ${validity.formattedFrom} – ${validity.formattedUntil}",
                            color = Color.White,
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.SemiBold,
                        )
                    }
                }

                Spacer(modifier = Modifier.height(12.dp))

                LinearProgressIndicator(
                    progress = { validity.progressFraction.coerceIn(0.02f, 1f) },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(6.dp)
                        .clip(RoundedCornerShape(4.dp)),
                    color = Color.White,
                    trackColor = Color.White.copy(alpha = 0.25f),
                )
            }

            Spacer(modifier = Modifier.height(16.dp))

            // 1-Tap Official App Button (WienMobil / ÖBB / WESTbahn)
            Button(
                onClick = { onOpenOfficialApp(pass) },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(52.dp),
                shape = RoundedCornerShape(16.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = Color.White,
                    contentColor = Color(0xFF111827),
                ),
            ) {
                Text(
                    text = "In ${pass.officialApp.displayName} App öffnen",
                    fontWeight = FontWeight.Bold,
                    style = MaterialTheme.typography.labelLarge,
                )
                Spacer(modifier = Modifier.width(8.dp))
                Icon(
                    imageVector = Icons.AutoMirrored.Rounded.OpenInNew,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp),
                )
            }

            Spacer(modifier = Modifier.height(8.dp))

            Text(
                text = "Hinweis: Bei offiziellen Kontrollen mit dynamischem Sicherheitstoken öffnet der Button direkt die offizielle ${pass.officialApp.displayName} App.",
                color = Color.White.copy(alpha = 0.58f),
                style = MaterialTheme.typography.bodySmall,
                modifier = Modifier.padding(horizontal = 6.dp),
            )
        }
    }
}

private fun currentClockString(): String =
    LocalDateTime.now().format(DateTimeFormatter.ofPattern("dd.MM.yyyy · HH:mm:ss"))
