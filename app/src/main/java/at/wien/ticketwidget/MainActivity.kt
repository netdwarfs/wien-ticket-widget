package at.wien.ticketwidget

import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.content.Intent
import android.graphics.ImageDecoder
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.rounded.CalendarMonth
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.ImageSearch
import androidx.compose.material.icons.rounded.Link
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.QrCode2
import androidx.compose.material.icons.rounded.SwapHoriz
import androidx.compose.material.icons.rounded.Widgets
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.material3.rememberModalBottomSheetState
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import at.wien.ticketwidget.data.BarcodeEngine
import at.wien.ticketwidget.data.BarcodeKind
import at.wien.ticketwidget.data.OfficialAppLauncher
import at.wien.ticketwidget.data.OfficialTransitApp
import at.wien.ticketwidget.data.TicketPass
import at.wien.ticketwidget.data.TicketRepository
import at.wien.ticketwidget.ui.TicketInspectionActivity
import at.wien.ticketwidget.ui.theme.WienTicketTheme
import at.wien.ticketwidget.ui.theme.cardGradientColors
import at.wien.ticketwidget.widget.TicketWidgetProvider
import java.time.LocalDate

class MainActivity : ComponentActivity() {

    private val pendingEditTicketId = mutableStateOf<String?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        pendingEditTicketId.value = intent?.getStringExtra(TicketWidgetProvider.EXTRA_EDIT_TICKET_ID)
        val repo = TicketRepository(this)

        setContent {
            WienTicketTheme {
                MainDashboardScreen(
                    repo = repo,
                    requestedEditId = pendingEditTicketId.value,
                    onConsumeRequestedEdit = { pendingEditTicketId.value = null },
                    onPinWidget = { pinWidgetToPixelHomescreen() },
                    onInspectTicket = { ticketId ->
                        startActivity(
                            Intent(this, TicketInspectionActivity::class.java).apply {
                                putExtra(TicketWidgetProvider.EXTRA_TICKET_ID, ticketId)
                            }
                        )
                    },
                )
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        pendingEditTicketId.value = intent.getStringExtra(TicketWidgetProvider.EXTRA_EDIT_TICKET_ID)
    }

    private fun pinWidgetToPixelHomescreen() {
        val manager = AppWidgetManager.getInstance(this)
        val provider = ComponentName(this, TicketWidgetProvider::class.java)
        if (manager.isRequestPinAppWidgetSupported) {
            manager.requestPinAppWidget(provider, null, null)
        } else {
            Toast.makeText(
                this,
                "Homescreen gedrückt halten → Widgets → „Wiener Linien & KlimaTicket“",
                Toast.LENGTH_LONG,
            ).show()
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun MainDashboardScreen(
    repo: TicketRepository,
    requestedEditId: String?,
    onConsumeRequestedEdit: () -> Unit,
    onPinWidget: () -> Unit,
    onInspectTicket: (String) -> Unit,
) {
    val context = LocalContext.current
    var tickets by remember { mutableStateOf(repo.getAllTickets()) }
    var previewIndex by remember { mutableStateOf(0) }
    var editingTicket by remember { mutableStateOf<TicketPass?>(null) }

    // Open editor immediately if launched via the Edit button in TicketInspectionActivity
    LaunchedEffect(requestedEditId) {
        if (!requestedEditId.isNullOrBlank()) {
            tickets.firstOrNull { it.id == requestedEditId }?.let {
                editingTicket = it
            }
            onConsumeRequestedEdit()
        }
    }

    val enabledTickets = remember(tickets) {
        tickets.filter { it.enabledInWidget }.ifEmpty { tickets }
    }
    val previewPass = enabledTickets[previewIndex.mod(enabledTickets.size)]
    val nextPreviewPass = if (enabledTickets.size > 1) {
        enabledTickets[(previewIndex + 1).mod(enabledTickets.size)]
    } else null

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text(
                            text = "Wien & KlimaTicket",
                            fontWeight = FontWeight.Bold,
                        )
                        Text(
                            text = "Pixel 10 Homescreen Widget",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                },
            )
        },
    ) { innerPadding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            // Live interactive Pixel 10 Widget Preview
            item {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Text(
                            text = "Live-Vorschau (Pixel 10 · 4×2 Widget)",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        TextButton(onClick = { editingTicket = previewPass }) {
                            Icon(Icons.Rounded.Edit, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("Bearbeiten")
                        }
                    }

                    PixelWidgetLivePreviewCard(
                        pass = previewPass,
                        nextPass = nextPreviewPass,
                        onSwitch = { previewIndex += 1 },
                        onInspect = { onInspectTicket(previewPass.id) },
                        onOpenOfficial = {
                            val outcome = OfficialAppLauncher.launch(
                                context,
                                previewPass.officialApp,
                                previewPass.deepLinkUri,
                            )
                            Toast.makeText(context, outcome.userMessage, Toast.LENGTH_SHORT).show()
                        },
                    )

                    Button(
                        onClick = onPinWidget,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(52.dp),
                        shape = RoundedCornerShape(16.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Widgets,
                            contentDescription = null,
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = "Widget zum Pixel Homescreen hinzufügen",
                            fontWeight = FontWeight.SemiBold,
                        )
                    }
                }
            }

            item {
                HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp))
                Text(
                    text = "Deine Karten verwalten",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                )
                Text(
                    text = "Name, Geburtsdatum, Gültigkeit, Ticket-Screenshot und WienMobil-/ÖBB-Deep-Link pro Karte anpassen.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = 2.dp),
                )
            }

            items(tickets, key = { it.id }) { pass ->
                TicketManageRow(
                    pass = pass,
                    onToggleInWidget = { enabled ->
                        val updated = pass.copy(enabledInWidget = enabled)
                        tickets = repo.saveTicket(updated)
                        TicketWidgetProvider.updateAllWidgets(context)
                    },
                    onInspect = { onInspectTicket(pass.id) },
                    onEdit = { editingTicket = pass },
                )
            }

            item {
                Spacer(modifier = Modifier.height(20.dp))
            }
        }
    }

    // Bottom sheet for editing Name, Geburtsdatum, Gültigkeit, Barcode & Deep-Links
    editingTicket?.let { passToEdit ->
        TicketEditorBottomSheet(
            initialPass = passToEdit,
            repo = repo,
            onDismiss = { editingTicket = null },
            onSave = { updated ->
                tickets = repo.saveTicket(updated)
                TicketWidgetProvider.updateAllWidgets(context)
                editingTicket = null
                Toast.makeText(context, "${updated.title} gespeichert", Toast.LENGTH_SHORT).show()
            },
        )
    }
}

@Composable
private fun PixelWidgetLivePreviewCard(
    pass: TicketPass,
    nextPass: TicketPass?,
    onSwitch: () -> Unit,
    onInspect: () -> Unit,
    onOpenOfficial: () -> Unit,
) {
    val gradient = remember(pass.type) { cardGradientColors(pass.type) }
    val validity = remember(pass) { pass.validityInfo() }
    val barcode = remember(pass.id, pass.barcodeKind, pass.barcodePayload, pass.barcodeImagePath) {
        BarcodeEngine.generateBarcodeBitmap(pass, 280)
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(28.dp))
            .background(Brush.linearGradient(gradient))
            .border(1.dp, Color.White.copy(alpha = 0.25f), RoundedCornerShape(28.dp))
            .padding(16.dp),
    ) {
        // Header Row
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Surface(
                color = Color.White.copy(alpha = 0.20f),
                shape = RoundedCornerShape(999.dp),
            ) {
                Text(
                    text = pass.type.brandLabel,
                    color = Color.White,
                    fontSize = 10.sp,
                    letterSpacing = 0.6.sp,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.padding(horizontal = 9.dp, vertical = 3.dp),
                )
            }
            Spacer(modifier = Modifier.width(6.dp))
            Surface(
                color = Color(0xCC065F46),
                shape = RoundedCornerShape(999.dp),
            ) {
                Text(
                    text = validity.status.badgeText,
                    color = Color.White,
                    fontSize = 9.sp,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp),
                )
            }
            Spacer(modifier = Modifier.weight(1f))
            if (nextPass != null) {
                Row(
                    modifier = Modifier
                        .clip(RoundedCornerShape(999.dp))
                        .background(Color.White.copy(alpha = 0.20f))
                        .clickable { onSwitch() }
                        .padding(horizontal = 9.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(
                        imageVector = Icons.Rounded.SwapHoriz,
                        contentDescription = "Wechseln",
                        tint = Color.White,
                        modifier = Modifier.size(14.dp),
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(
                        text = nextPass.type.shortSwitchLabel,
                        color = Color.White,
                        fontSize = 10.5.sp,
                        fontWeight = FontWeight.Bold,
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(10.dp))

        // Middle content + QR thumbnail
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clickable { onInspect() },
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(
                modifier = Modifier
                    .weight(1f)
                    .padding(end = 12.dp),
            ) {
                Text(
                    text = pass.title,
                    color = Color.White,
                    fontSize = 19.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = pass.subtitle,
                    color = Color.White.copy(alpha = 0.88f),
                    fontSize = 12.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = pass.holderName.ifBlank { "Ticket-Inhaber:in" },
                    color = Color.White,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                )
                val metaText = buildList {
                    if (pass.birthDate.isNotBlank()) add("Geb. ${pass.birthDate}")
                    add("bis ${validity.formattedUntil}")
                }.joinToString(" · ")
                Text(
                    text = metaText,
                    color = Color.White.copy(alpha = 0.85f),
                    fontSize = 10.5.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }

            Box(
                modifier = Modifier
                    .size(78.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .background(Color.White)
                    .padding(6.dp),
                contentAlignment = Alignment.Center,
            ) {
                if (barcode != null) {
                    Image(
                        bitmap = barcode.asImageBitmap(),
                        contentDescription = "Barcode Vorschau",
                        modifier = Modifier.fillMaxSize(),
                    )
                } else {
                    Icon(
                        imageVector = Icons.Rounded.QrCode2,
                        contentDescription = null,
                        tint = Color(0xFF111827),
                        modifier = Modifier.size(44.dp),
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(10.dp))

        // Bottom actions
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Box(
                modifier = Modifier
                    .weight(1f)
                    .height(30.dp)
                    .clip(RoundedCornerShape(999.dp))
                    .background(Color.Black.copy(alpha = 0.25f))
                    .clickable { onInspect() },
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = "Ticket vorzeigen",
                    color = Color.White,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold,
                )
            }

            Row(
                modifier = Modifier
                    .height(30.dp)
                    .clip(RoundedCornerShape(999.dp))
                    .background(Color.Black.copy(alpha = 0.25f))
                    .clickable { onOpenOfficial() }
                    .padding(horizontal = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = pass.officialApp.displayName,
                    color = Color.White,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold,
                )
                Spacer(modifier = Modifier.width(4.dp))
                Icon(
                    imageVector = Icons.AutoMirrored.Rounded.OpenInNew,
                    contentDescription = null,
                    tint = Color.White,
                    modifier = Modifier.size(12.dp),
                )
            }
        }
    }
}

@Composable
private fun TicketManageRow(
    pass: TicketPass,
    onToggleInWidget: (Boolean) -> Unit,
    onInspect: () -> Unit,
    onEdit: () -> Unit,
) {
    val accent = cardGradientColors(pass.type).first()
    val validity = remember(pass) { pass.validityInfo() }

    Card(
        shape = RoundedCornerShape(22.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(
                    modifier = Modifier
                        .size(width = 6.dp, height = 46.dp)
                        .clip(RoundedCornerShape(99.dp))
                        .background(accent),
                )
                Spacer(modifier = Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = pass.title,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                    )
                    Text(
                        text = buildList {
                            add(pass.holderName.ifBlank { "Name eintragen" })
                            if (pass.birthDate.isNotBlank()) add("Geb. ${pass.birthDate}")
                        }.joinToString(" · "),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Text(
                        text = "Gültig: ${validity.formattedFrom} – ${validity.formattedUntil}",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Switch(
                    checked = pass.enabledInWidget,
                    onCheckedChange = onToggleInWidget,
                )
            }

            Spacer(modifier = Modifier.height(10.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                FilledTonalButton(
                    onClick = onEdit,
                    modifier = Modifier.weight(1f),
                    shape = RoundedCornerShape(14.dp),
                ) {
                    Icon(Icons.Rounded.Edit, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Daten & Deep-Link")
                }

                OutlinedButton(
                    onClick = onInspect,
                    shape = RoundedCornerShape(14.dp),
                ) {
                    Icon(Icons.Rounded.QrCode2, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Vorzeigen")
                }
            }
        }
    }
}

private enum class ActiveDateField { BIRTH_DATE, VALID_FROM, VALID_UNTIL }

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun TicketEditorBottomSheet(
    initialPass: TicketPass,
    repo: TicketRepository,
    onDismiss: () -> Unit,
    onSave: (TicketPass) -> Unit,
) {
    val context = LocalContext.current
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    var title by remember { mutableStateOf(initialPass.title) }
    var subtitle by remember { mutableStateOf(initialPass.subtitle) }
    var holderName by remember { mutableStateOf(initialPass.holderName) }
    var birthDateDisplay by remember {
        mutableStateOf(TicketPass.normalizeToGerman(initialPass.birthDate))
    }
    var cardNumber by remember { mutableStateOf(initialPass.cardNumber) }
    var validFromDisplay by remember {
        mutableStateOf(
            TicketPass.parseFlexibleDate(initialPass.validFromIso)
                ?.let { TicketPass.formatGermanDate(it) }
                ?: TicketPass.formatGermanDate(LocalDate.now().withDayOfMonth(1))
        )
    }
    var validUntilDisplay by remember {
        mutableStateOf(
            TicketPass.parseFlexibleDate(initialPass.validUntilIso)
                ?.let { TicketPass.formatGermanDate(it) }
                ?: TicketPass.formatGermanDate(LocalDate.now().withDayOfMonth(1).plusYears(1).minusDays(1))
        )
    }
    var barcodeKind by remember { mutableStateOf(initialPass.barcodeKind) }
    var barcodePayload by remember { mutableStateOf(initialPass.barcodePayload) }
    var barcodeImagePath by remember { mutableStateOf(initialPass.barcodeImagePath) }
    var holderPhotoPath by remember { mutableStateOf(initialPass.holderPhotoPath) }
    var officialApp by remember { mutableStateOf(initialPass.officialApp) }
    var deepLinkUri by remember { mutableStateOf(initialPass.deepLinkUri) }
    var importFeedback by remember { mutableStateOf<String?>(null) }
    var activeDatePicker by remember { mutableStateOf<ActiveDateField?>(null) }

    val ticketScreenshotPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        runCatching {
            val source = ImageDecoder.createSource(context.contentResolver, uri)
            val bitmap = ImageDecoder.decodeBitmap(source) { decoder, _, _ ->
                decoder.isMutableRequired = true
                decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
            }
            val decoded = BarcodeEngine.decodeBarcodeFromBitmap(bitmap)
            if (decoded != null) {
                barcodePayload = decoded.content
                barcodeKind = decoded.kind
                importFeedback = "${decoded.kind.displayName} erfolgreich aus Screenshot erkannt!"
            } else {
                val savedPath = repo.saveBitmapAsset("${initialPass.id}_barcode.png", bitmap)
                barcodeImagePath = savedPath
                barcodeKind = BarcodeKind.IMAGE_ONLY
                importFeedback = "Kein Standard-Code erkannt – Bild wird direkt als Ticket-Code gespeichert."
            }
        }.onFailure {
            importFeedback = "Bild konnte nicht geladen werden."
        }
    }

    val portraitPhotoPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        runCatching {
            val source = ImageDecoder.createSource(context.contentResolver, uri)
            val bitmap = ImageDecoder.decodeBitmap(source)
            holderPhotoPath = repo.saveBitmapAsset("${initialPass.id}_photo.png", bitmap)
            importFeedback = "Inhaberfoto gespeichert."
        }
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(
                text = "${initialPass.type.brandLabel} bearbeiten",
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold,
            )

            // Screenshot import & portrait buttons
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                FilledTonalButton(
                    onClick = {
                        ticketScreenshotPicker.launch(
                            PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                        )
                    },
                    modifier = Modifier.weight(1f),
                    shape = RoundedCornerShape(14.dp),
                ) {
                    Icon(Icons.Rounded.ImageSearch, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Screenshot scannen")
                }

                OutlinedButton(
                    onClick = {
                        portraitPhotoPicker.launch(
                            PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                        )
                    },
                    shape = RoundedCornerShape(14.dp),
                ) {
                    Icon(Icons.Rounded.Person, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Foto")
                }
            }

            importFeedback?.let { feedback ->
                Surface(
                    color = MaterialTheme.colorScheme.secondaryContainer,
                    shape = RoundedCornerShape(12.dp),
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.CheckCircle,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSecondaryContainer,
                            modifier = Modifier.size(18.dp),
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = feedback,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSecondaryContainer,
                        )
                    }
                }
            }

            // Personal details: Name & Geburtsdatum (with calendar picker!)
            Text(
                text = "Inhaber & Gültigkeit",
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.SemiBold,
            )
            OutlinedTextField(
                value = holderName,
                onValueChange = { holderName = it },
                label = { Text("Vor- und Nachname") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = birthDateDisplay,
                    onValueChange = { birthDateDisplay = it },
                    label = { Text("Geburtsdatum") },
                    placeholder = { Text("TT.MM.JJJJ") },
                    singleLine = true,
                    trailingIcon = {
                        IconButton(onClick = { activeDatePicker = ActiveDateField.BIRTH_DATE }) {
                            Icon(Icons.Rounded.CalendarMonth, contentDescription = "Geburtsdatum wählen")
                        }
                    },
                    modifier = Modifier.weight(1f),
                )
                OutlinedTextField(
                    value = cardNumber,
                    onValueChange = { cardNumber = it },
                    label = { Text("Kartennummer") },
                    singleLine = true,
                    modifier = Modifier.weight(1f),
                )
            }

            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = validFromDisplay,
                    onValueChange = { validFromDisplay = it },
                    label = { Text("Gültig von") },
                    placeholder = { Text("TT.MM.JJJJ") },
                    singleLine = true,
                    trailingIcon = {
                        IconButton(onClick = { activeDatePicker = ActiveDateField.VALID_FROM }) {
                            Icon(Icons.Rounded.CalendarMonth, contentDescription = "Startdatum wählen")
                        }
                    },
                    modifier = Modifier.weight(1f),
                )
                OutlinedTextField(
                    value = validUntilDisplay,
                    onValueChange = { validUntilDisplay = it },
                    label = { Text("Gültig bis") },
                    placeholder = { Text("TT.MM.JJJJ") },
                    singleLine = true,
                    trailingIcon = {
                        IconButton(onClick = { activeDatePicker = ActiveDateField.VALID_UNTIL }) {
                            Icon(Icons.Rounded.CalendarMonth, contentDescription = "Enddatum wählen")
                        }
                    },
                    modifier = Modifier.weight(1f),
                )
            }

            // Quick 1-year helper matching Wiener Linien Jahreskarte / KlimaTicket Ö duration
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                FilterChip(
                    selected = false,
                    onClick = {
                        val start = TicketPass.parseFlexibleDate(validFromDisplay)
                            ?: LocalDate.now().withDayOfMonth(1)
                        validFromDisplay = TicketPass.formatGermanDate(start)
                        validUntilDisplay = TicketPass.formatGermanDate(start.plusYears(1).minusDays(1))
                    },
                    label = { Text("+ 1 Jahr (365 Tage) ab Start") },
                )
            }

            HorizontalDivider()

            // Card labels
            OutlinedTextField(
                value = title,
                onValueChange = { title = it },
                label = { Text("Kartentitel") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )
            OutlinedTextField(
                value = subtitle,
                onValueChange = { subtitle = it },
                label = { Text("Gültigkeitsbereich") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )

            // Barcode format selector
            Text(
                text = "Code-Typ",
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.SemiBold,
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf(BarcodeKind.QR_CODE, BarcodeKind.AZTEC, BarcodeKind.IMAGE_ONLY).forEach { kind ->
                    FilterChip(
                        selected = barcodeKind == kind,
                        onClick = { barcodeKind = kind },
                        label = {
                            Text(
                                when (kind) {
                                    BarcodeKind.QR_CODE -> "QR-Code"
                                    BarcodeKind.AZTEC -> "Aztec"
                                    BarcodeKind.IMAGE_ONLY -> "Bild"
                                }
                            )
                        },
                    )
                }
            }

            if (barcodeKind != BarcodeKind.IMAGE_ONLY) {
                OutlinedTextField(
                    value = barcodePayload,
                    onValueChange = { barcodePayload = it },
                    label = { Text("QR- / Aztec-Inhalt (automatisch bei Screenshot-Scan)") },
                    maxLines = 3,
                    modifier = Modifier.fillMaxWidth(),
                )
            }

            HorizontalDivider()

            // Official app & Deep-Link configuration
            Text(
                text = "Deep-Link & Offizielle App im Widget",
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.SemiBold,
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OfficialTransitApp.entries.forEach { app ->
                    FilterChip(
                        selected = officialApp == app,
                        onClick = {
                            officialApp = app
                            deepLinkUri = app.candidateDeepLinks.firstOrNull().orEmpty()
                        },
                        label = { Text(app.displayName) },
                    )
                }
            }

            // Deep-link preset chips
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                val appSchemeDefault = officialApp.candidateDeepLinks.firstOrNull().orEmpty()
                FilterChip(
                    selected = deepLinkUri == appSchemeDefault && appSchemeDefault.isNotBlank(),
                    onClick = { deepLinkUri = appSchemeDefault },
                    label = { Text("App-Deep-Link") },
                )
                FilterChip(
                    selected = deepLinkUri == officialApp.webTicketsUrl,
                    onClick = { deepLinkUri = officialApp.webTicketsUrl },
                    label = { Text("Web-Ticketshop") },
                )
                FilterChip(
                    selected = deepLinkUri.isBlank(),
                    onClick = { deepLinkUri = "" },
                    label = { Text("Nur App starten") },
                )
            }

            OutlinedTextField(
                value = deepLinkUri,
                onValueChange = { deepLinkUri = it },
                label = { Text("Deep-Link URI (optional, mit automatischem App-Fallback)") },
                placeholder = { Text("z. B. wienmobil://tickets oder https://shop.wienmobil.at/") },
                singleLine = true,
                leadingIcon = { Icon(Icons.Rounded.Link, contentDescription = null) },
                modifier = Modifier.fillMaxWidth(),
            )

            OutlinedButton(
                onClick = {
                    val outcome = OfficialAppLauncher.launch(context, officialApp, deepLinkUri)
                    Toast.makeText(context, outcome.userMessage, Toast.LENGTH_LONG).show()
                },
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(14.dp),
            ) {
                Icon(Icons.AutoMirrored.Rounded.OpenInNew, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(modifier = Modifier.width(6.dp))
                Text("${officialApp.displayName} Deep-Link jetzt testen")
            }

            Text(
                text = "Falls WienMobil oder ÖBB eine benutzerdefinierte URI nicht registriert hat, startet das Widget automatisch direkt die installierte App ohne Fehlermeldung.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )

            Spacer(modifier = Modifier.height(6.dp))

            Button(
                onClick = {
                    val normalizedFrom = TicketPass.normalizeToIso(
                        validFromDisplay,
                        fallback = LocalDate.now().withDayOfMonth(1),
                    )
                    val normalizedUntil = TicketPass.normalizeToIso(
                        validUntilDisplay,
                        fallback = LocalDate.now().withDayOfMonth(1).plusYears(1).minusDays(1),
                    )
                    onSave(
                        initialPass.copy(
                            title = title.trim().ifBlank { initialPass.type.defaultTitle },
                            subtitle = subtitle.trim().ifBlank { initialPass.type.defaultSubtitle },
                            holderName = holderName.trim(),
                            birthDate = TicketPass.normalizeToGerman(birthDateDisplay),
                            cardNumber = cardNumber.trim(),
                            validFromIso = normalizedFrom,
                            validUntilIso = normalizedUntil,
                            barcodeKind = barcodeKind,
                            barcodePayload = barcodePayload.trim(),
                            barcodeImagePath = barcodeImagePath,
                            holderPhotoPath = holderPhotoPath,
                            officialApp = officialApp,
                            deepLinkUri = deepLinkUri.trim(),
                        )
                    )
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(52.dp),
                shape = RoundedCornerShape(16.dp),
            ) {
                Text("Speichern & Widget aktualisieren", fontWeight = FontWeight.Bold)
            }
        }
    }

    // Native Material 3 DatePickerDialog for Geburtsdatum, Gültig von, and Gültig bis
    activeDatePicker?.let { field ->
        val currentRaw = when (field) {
            ActiveDateField.BIRTH_DATE -> birthDateDisplay
            ActiveDateField.VALID_FROM -> validFromDisplay
            ActiveDateField.VALID_UNTIL -> validUntilDisplay
        }
        val initialDate = TicketPass.parseFlexibleDate(currentRaw) ?: when (field) {
            ActiveDateField.BIRTH_DATE -> LocalDate.of(1995, 5, 14)
            ActiveDateField.VALID_FROM -> LocalDate.now().withDayOfMonth(1)
            ActiveDateField.VALID_UNTIL -> LocalDate.now().withDayOfMonth(1).plusYears(1).minusDays(1)
        }
        val pickerState = rememberDatePickerState(
            initialSelectedDateMillis = TicketPass.toEpochMillisUtc(initialDate),
        )
        DatePickerDialog(
            onDismissRequest = { activeDatePicker = null },
            confirmButton = {
                TextButton(
                    onClick = {
                        pickerState.selectedDateMillis?.let { millis ->
                            val picked = TicketPass.fromEpochMillisUtc(millis)
                            val formatted = TicketPass.formatGermanDate(picked)
                            when (field) {
                                ActiveDateField.BIRTH_DATE -> birthDateDisplay = formatted
                                ActiveDateField.VALID_FROM -> validFromDisplay = formatted
                                ActiveDateField.VALID_UNTIL -> validUntilDisplay = formatted
                            }
                        }
                        activeDatePicker = null
                    }
                ) {
                    Text("Übernehmen")
                }
            },
            dismissButton = {
                TextButton(onClick = { activeDatePicker = null }) {
                    Text("Abbrechen")
                }
            },
        ) {
            DatePicker(state = pickerState)
        }
    }
}
