package com.monolabs.speedlimiter

import android.net.VpnService
import android.os.Bundle
import android.Manifest
import android.content.Intent
import android.content.Context
import android.content.pm.PackageManager
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.net.Uri
import android.net.wifi.WifiManager
import android.os.Build
import android.telephony.TelephonyManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import com.alphynia.pakomo.R
import com.alphynia.pakomo.core.model.BlackoutMode
import com.alphynia.pakomo.core.model.EngineStage
import com.alphynia.pakomo.core.model.InstalledApp
import com.alphynia.pakomo.core.model.NetworkRule
import com.alphynia.pakomo.core.model.SpecialFault
import com.alphynia.pakomo.core.model.SpecialFaultConfig
import com.alphynia.pakomo.core.model.SpecialFaultType
import com.alphynia.pakomo.core.model.TargetScope
import com.alphynia.pakomo.data.InstalledAppCatalog
import com.alphynia.pakomo.data.PakomoPreferences
import com.alphynia.pakomo.forwarding.FlowLog
import com.alphynia.pakomo.vpn.MonolabsDnsServers
import com.alphynia.pakomo.vpn.VpnServiceController
import java.io.File
import java.io.IOException
import java.net.HttpURLConnection
import java.net.InetSocketAddress
import java.net.Socket
import java.net.URL
import java.util.Locale
import kotlin.coroutines.resume
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import org.json.JSONArray

private object MonoLabsUi {
    var darkMode by mutableStateOf(true)
}

private const val LATEST_APK_URL =
    "https://raw.githubusercontent.com/philippineshome23-collab/SPEED-LIMITER-PRO/main/downloads/monolabs-debug.apk"

private suspend fun downloadAndInstallLatestApk(
    context: Context,
    onProgress: suspend (Int) -> Unit,
): Result<Unit> = withContext(Dispatchers.IO) {
    runCatching {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O &&
            !context.packageManager.canRequestPackageInstalls()
        ) {
            withContext(Dispatchers.Main) {
                context.startActivity(
                    Intent(
                        android.provider.Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                        Uri.parse("package:${context.packageName}"),
                    ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
                )
            }
            error("Allow MONOLABS to install unknown apps in Settings, then tap UPDATE APP again.")
        }
        val updatesDir = File(context.cacheDir, "updates").apply { mkdirs() }
        val apkFile = File(updatesDir, "monolabs-latest.apk")
        val cacheBustedUrl = "$LATEST_APK_URL?download=${System.currentTimeMillis()}"
        val connection = (URL(cacheBustedUrl).openConnection() as HttpURLConnection).apply {
            connectTimeout = 15_000
            readTimeout = 60_000
            instanceFollowRedirects = true
            requestMethod = "GET"
        }
        try {
            check(connection.responseCode in 200..299) { "APK download failed (${connection.responseCode})" }
            val totalBytes = connection.contentLengthLong
            var downloadedBytes = 0L
            var lastProgress = 0
            onProgress(1)
            connection.inputStream.use { input ->
                apkFile.outputStream().use { output ->
                    val buffer = ByteArray(DEFAULT_BUFFER_SIZE)
                    while (true) {
                        val count = input.read(buffer)
                        if (count < 0) break
                        output.write(buffer, 0, count)
                        downloadedBytes += count
                        if (totalBytes > 0L) {
                            val progress = ((downloadedBytes * 100L) / totalBytes).toInt().coerceIn(1, 99)
                            if (progress > lastProgress) {
                                lastProgress = progress
                                onProgress(progress)
                            }
                        }
                    }
                }
            }
            check(downloadedBytes > 0L && (totalBytes <= 0L || downloadedBytes == totalBytes)) {
                "APK download was incomplete. Check your connection and try again."
            }
        } finally {
            connection.disconnect()
        }
        val packageManager = context.packageManager
        val archivedPackage = packageManager.getPackageArchiveInfo(
            apkFile.absolutePath,
            PackageManager.GET_SIGNING_CERTIFICATES,
        ) ?: error("Downloaded update is not a valid APK package. Please try again later.")
        check(archivedPackage.packageName == context.packageName) {
            "Downloaded APK is for a different app package. Please try again later."
        }
        val installedPackage = packageManager.getPackageInfo(
            context.packageName,
            PackageManager.GET_SIGNING_CERTIFICATES,
        )
        check(archivedPackage.longVersionCode > installedPackage.longVersionCode) {
            "No newer app build is available yet. Try updating again later."
        }
        val installedSigners = installedPackage.signingInfo?.apkContentsSigners
            ?.map { it.toCharsString() }
            ?.toSet()
            .orEmpty()
        val archivedSigners = archivedPackage.signingInfo?.apkContentsSigners
            ?.map { it.toCharsString() }
            ?.toSet()
            .orEmpty()
        check(installedSigners.isNotEmpty() && installedSigners == archivedSigners) {
            "Update signing key does not match this installation. Install the update from the same source as your current app."
        }
        onProgress(100)
        val apkUri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", apkFile)
        context.startActivity(
            Intent(Intent.ACTION_VIEW).apply {
                setDataAndType(apkUri, "application/vnd.android.package-archive")
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_GRANT_READ_URI_PERMISSION)
            },
        )
    }
}

private val Screen: Color
    get() = if (MonoLabsUi.darkMode) Color(0xFF101010) else Color(0xFFF3F6F7)
private val Card: Color
    get() = if (MonoLabsUi.darkMode) Color(0xFF252525) else Color.White
private val Field: Color
    get() = if (MonoLabsUi.darkMode) Color(0xFF303030) else Color(0xFFE4EAEC)
private val Cyan = Color(0xFF00C4D8)
private val SecondaryText: Color
    get() = if (MonoLabsUi.darkMode) Color(0xFFAAAAAA) else Color(0xFF5F6B70)
private val PrimaryText: Color
    get() = if (MonoLabsUi.darkMode) Color.White else Color(0xFF172126)

private enum class MonoLabsPage {
    HOME,
    APP_USAGE,
    SPEED_TEST,
    CELLULAR_STATUS,
    REGIONAL_LATENCY_DASHBOARD,
    SERVER_UPDATE,
    WHATS_NEW,
    LOGS,
    SETTINGS,
}

class MainActivity : ComponentActivity() {
    companion object {
        const val EXTRA_OPEN_SERVER_UPDATE = "open_server_update"
        const val EXTRA_OPEN_WHATS_NEW = "open_whats_new"
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        UpdateReminderReceiver.schedule(this)
        window.statusBarColor = android.graphics.Color.rgb(16, 16, 16)
        window.navigationBarColor = android.graphics.Color.BLACK
        setContent {
            MaterialTheme(
                colorScheme = darkColorScheme(
                    primary = Cyan,
                    onPrimary = Color.Black,
                    background = Screen,
                    surface = Card,
                    onSurface = Color.White,
                )
            ) {
                Surface(color = Screen) {
                    var splashVisible by remember { mutableStateOf(true) }
                    if (splashVisible) {
                        MonoLabsIntroScreen(onContinue = { splashVisible = false })
                    } else {
                        MonoLabsScreen(this)
                    }
                }
            }
        }
    }
}

@Composable
private fun MonoLabsIntroScreen(onContinue: () -> Unit) {
    val density = LocalDensity.current
    var contentVisible by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) {
        delay(1_300)
        contentVisible = true
    }
    val transition = rememberInfiniteTransition(label = "intro-loading-dots")
    val dotPulse by transition.animateFloat(
        initialValue = 0.35f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(700), RepeatMode.Reverse),
        label = "intro-dot-pulse",
    )
    val contentAlpha by animateFloatAsState(if (contentVisible) 1f else 0f, tween(650), label = "intro-content-alpha")
    val contentOffset by animateDpAsState(if (contentVisible) 0.dp else 34.dp, tween(700), label = "intro-content-slide")
    Box(
        modifier = Modifier.fillMaxSize().background(Color(0xFF0B1115)),
        contentAlignment = Alignment.Center,
    ) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 22.dp, vertical = 28.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Image(
                painter = painterResource(R.drawable.monolabs_intro_duo),
                contentDescription = "MONOLABS anime mascots",
                modifier = Modifier.size(width = 210.dp, height = 285.dp),
                contentScale = ContentScale.Fit,
            )
            Text(
                "MONOLABS",
                color = Cyan,
                fontSize = 30.sp,
                fontWeight = FontWeight.Black,
                letterSpacing = 4.sp,
            )
            Text(
                "SPEED LIMITER PRO",
                color = Color.White.copy(alpha = 0.68f),
                fontSize = 10.sp,
                fontWeight = FontWeight.Bold,
                letterSpacing = 2.4.sp,
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                repeat(3) { index ->
                    val alpha = (dotPulse - index * 0.18f).coerceIn(0.25f, 1f)
                    Box(Modifier.size(10.dp).clip(CircleShape).background(Cyan.copy(alpha = alpha)))
                }
            }
            Column(
                modifier = Modifier.graphicsLayer {
                    alpha = contentAlpha
                    translationY = with(density) { contentOffset.toPx() }
                },
                verticalArrangement = Arrangement.spacedBy(12.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Box(
                    modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(Cyan).clickable(enabled = contentVisible, onClick = onContinue).padding(vertical = 15.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text("CONTINUE", color = Color.Black, fontSize = 13.sp, fontWeight = FontWeight.Black, letterSpacing = 1.4.sp)
                }
            }
        }
    }
}

@Composable
private fun MonoLabsScreen(activity: ComponentActivity) {
    val context = LocalContext.current
    val openServerUpdate = activity.intent?.getBooleanExtra(MainActivity.EXTRA_OPEN_SERVER_UPDATE, false) == true
    val openWhatsNew = activity.intent?.getBooleanExtra(MainActivity.EXTRA_OPEN_WHATS_NEW, false) == true
    val preferences = remember { PakomoPreferences(context) }
    val catalog = remember { InstalledAppCatalog(context) }
    val uiPreferences = remember {
        context.getSharedPreferences("monolabs_ui", Context.MODE_PRIVATE)
    }
    val runtime by VpnServiceController.runtime.collectAsState()
    val usageTotals by FlowLog.usage.collectAsState()
    val appliedConfigId by VpnServiceController.appliedConfigId.collectAsState()
    val failedConfigId by VpnServiceController.failedConfigId.collectAsState()
    val scope = rememberCoroutineScope()

    var apps by remember { mutableStateOf(emptyList<InstalledApp>()) }
    var appCatalogLoaded by remember { mutableStateOf(false) }
    var selectedPackages by remember {
        mutableStateOf(preferences.readSelectedPackages().toSet())
    }
    val limitPreferences = remember {
        context.getSharedPreferences("monolabs_limits", android.content.Context.MODE_PRIVATE)
    }
    var download by remember { mutableStateOf(limitPreferences.getString("download", "5") ?: "5") }
    var upload by remember { mutableStateOf(limitPreferences.getString("upload", "5") ?: "5") }
    var downloadUnit by remember {
        mutableStateOf(limitPreferences.getString("download_unit", "Mb/s") ?: "Mb/s")
    }
    var uploadUnit by remember {
        mutableStateOf(limitPreferences.getString("upload_unit", "Mb/s") ?: "Mb/s")
    }
    var error by remember { mutableStateOf<String?>(null) }
    var page by remember {
        mutableStateOf(
            when {
                openWhatsNew -> MonoLabsPage.WHATS_NEW
                openServerUpdate -> MonoLabsPage.SERVER_UPDATE
                else -> MonoLabsPage.HOME
            },
        )
    }
    var darkMode by remember { mutableStateOf(uiPreferences.getBoolean("dark_mode", true)) }
    var backgroundTheme by remember { mutableStateOf(uiPreferences.getString("background_theme", "default") ?: "default") }
    var limitsDirty by remember { mutableStateOf(false) }
    var pendingConfigId by remember { mutableStateOf<Long?>(null) }
    var exportMessage by remember { mutableStateOf<String?>(null) }
    var appUpdateStatus by remember { mutableStateOf<String?>(null) }
    var appUpdateProgress by remember { mutableStateOf<Int?>(null) }
    val connectionLogs = remember { mutableStateListOf<String>() }
    var networkStatus by remember { mutableStateOf(readNetworkStatus(context)) }
    var speedTestRunning by remember { mutableStateOf(false) }
    var speedTestPhase by remember { mutableStateOf("READY") }
    var speedTestResult by remember { mutableStateOf<String?>(null) }
    var speedTestPingMs by remember { mutableStateOf<Long?>(null) }
    var speedTestDownload by remember { mutableStateOf<String?>(null) }
    var speedTestUpload by remember { mutableStateOf<String?>(null) }
    var speedTestLiveMbps by remember { mutableStateOf<Double?>(null) }
    var speedTestJitterMs by remember { mutableStateOf<Long?>(null) }
    var speedTestServerLabel by remember { mutableStateOf<String?>(null) }
    var selectedSpeedTestProvider by remember {
        mutableStateOf(
            SpeedTestProvider.entries.firstOrNull {
                it.name == uiPreferences.getString("speed_test_provider", "CLOUDFLARE")
            } ?: SpeedTestProvider.CLOUDFLARE,
        )
    }
    var showMlabDataConsent by remember { mutableStateOf(false) }
    var mlabDataPolicyAccepted by remember {
        mutableStateOf(uiPreferences.getBoolean("mlab_data_policy_accepted", false))
    }
    var regionalLatencyResults by remember { mutableStateOf(emptyMap<String, RegionalLatencyResult>()) }
    var regionalLatencyRefreshing by remember { mutableStateOf(false) }
    var regionalLatencyLastUpdatedMs by remember { mutableStateOf<Long?>(null) }
    var regionalLatencyRefreshToken by remember { mutableStateOf(0) }
    var googlePingMessage by remember { mutableStateOf<String?>(null) }
    var selectedLatencyTargetId by remember {
        mutableStateOf(uiPreferences.getString("selected_latency_target_id", "sg") ?: "sg")
    }
    var publicServerDialogVisible by remember { mutableStateOf(false) }
    var publicServerId by remember { mutableStateOf(uiPreferences.getString("public_server_id", null)) }
    var publicServerExpiryMs by remember { mutableStateOf(uiPreferences.getLong("public_server_expiry_ms", 0L)) }
    var publicServerRotation by remember { mutableStateOf(uiPreferences.getInt("public_server_rotation", 0)) }
    var publicAccessClockMs by remember { mutableStateOf(System.currentTimeMillis()) }
    var selectedDnsProfile by remember {
        // AdGuard is the safe default so a fresh install filters known ad/banner domains
        // across the global VPN capture. Users can still choose another resolver in Settings.
        mutableStateOf(uiPreferences.getString("dns_profile", "adguard") ?: "adguard")
    }
    var guardianWebsites by remember { mutableStateOf(readStringList(uiPreferences, "guardian_websites")) }
    var guardianBlockedPackages by remember { mutableStateOf(readStringSet(uiPreferences, "guardian_blocked_packages")) }
    var guardianBlockTheme by remember { mutableStateOf(uiPreferences.getString("guardian_block_theme", "white") ?: "white") }
    var guardianBlockMessage by remember { mutableStateOf(uiPreferences.getString("guardian_block_message", "404 NOT FOUND") ?: "404 NOT FOUND") }
    var cellularStatus by remember { mutableStateOf(readCellularStatus(context)) }
    var cellularError by remember { mutableStateOf<String?>(null) }
    SideEffect { MonoLabsUi.darkMode = darkMode }
    val hasCellularPermissions =
        ContextCompat.checkSelfPermission(context, Manifest.permission.READ_PHONE_STATE) ==
            PackageManager.PERMISSION_GRANTED &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION) ==
            PackageManager.PERMISSION_GRANTED
    val hasSignalAccess = hasCellularPermissions || networkStatus.contains("Wi-Fi")
    val cellularPermissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions(),
    ) { results ->
        if (results.values.all { it }) {
            cellularError = null
            cellularStatus = readCellularStatus(context)
        } else {
            cellularError = "Permission denied."
        }
    }

    val running = runtime.stage == EngineStage.FORWARDING ||
        runtime.stage == EngineStage.STARTING
    val verifiedRegionalTargets = REGIONAL_LATENCY_TARGETS.filter { it.hostname != null }
    val publicServerTargets = remember(verifiedRegionalTargets) {
        listOf("us", "ph-manila3", "hk", "id", "au", "jp", "de", "uk", "ca", "br")
            .mapNotNull { id -> verifiedRegionalTargets.firstOrNull { it.id == id } }
    }
    val publicAccessValid = publicServerId != null && publicServerExpiryMs > publicAccessClockMs
    LaunchedEffect(publicServerExpiryMs) {
        if (publicServerExpiryMs > 0L) {
            val remainingMs = publicServerExpiryMs - System.currentTimeMillis()
            if (remainingMs > 0L) delay(remainingMs)
            publicAccessClockMs = System.currentTimeMillis()
        }
    }
    // IP Locations uses the complete verified catalog; DNS profiles belong only in Settings.
    val availableRegionalTargets = verifiedRegionalTargets
    val appLabels = remember(apps) { apps.associate { it.packageName to it.label } }
    val usageRows = remember(usageTotals, appLabels) { summarizeAppTraffic(usageTotals, appLabels) }
    val usageTotalBytes = usageRows.sumOf(AppTrafficUsage::totalBytes)
    val maxAppUsage = usageRows.maxOfOrNull(AppTrafficUsage::totalBytes) ?: 0L

    fun addLog(message: String) {
        val timestamp = java.text.SimpleDateFormat("HH:mm:ss", Locale.getDefault())
            .format(java.util.Date())
        connectionLogs.add(0, "$timestamp  $message")
        while (connectionLogs.size > 200) connectionLogs.removeAt(connectionLogs.lastIndex)
    }

    fun startSpeedTestNow() {
        speedTestPhase = "STARTING"
        speedTestResult = null
        speedTestPingMs = null
        speedTestJitterMs = null
        speedTestDownload = null
        speedTestUpload = null
        speedTestServerLabel = null
        speedTestLiveMbps = null
        speedTestRunning = true
    }

    fun requestSpeedTestStart() {
        if (selectedSpeedTestProvider == SpeedTestProvider.MLAB && !mlabDataPolicyAccepted) {
            showMlabDataConsent = true
        } else {
            startSpeedTestNow()
        }
    }

    val csvExporter = androidx.activity.compose.rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("text/csv"),
    ) { uri ->
        if (uri != null) {
            val csv = usageCsv(usageRows)
            scope.launch {
                try {
                    withContext(Dispatchers.IO) {
                        val output = context.contentResolver.openOutputStream(uri)
                            ?: throw IOException("Could not open the selected file.")
                        output.bufferedWriter().use { it.write(csv) }
                    }
                    exportMessage = "CSV saved."
                } catch (failure: IOException) {
                    exportMessage = "CSV export failed: ${failure.localizedMessage ?: "file unavailable"}"
                } catch (failure: SecurityException) {
                    exportMessage = "CSV export failed: permission to write the selected file was denied."
                }
            }
        }
    }

    fun saveLimit(key: String, value: String) {
        limitPreferences.edit().putString(key, value).apply()
        limitsDirty = true
        error = null
    }

    LaunchedEffect(Unit) {
        try {
            val result = withContext(Dispatchers.IO) {
                catalog.load(emptySet(), emptyMap())
            }
            apps = result.apps.map { it.copy(isSelected = true) }
            selectedPackages = result.apps.mapTo(linkedSetOf(), InstalledApp::packageName)
            preferences.writeSelectedPackages(selectedPackages)
            if (result.apps.isEmpty()) {
                error = "No apps were found. Check app access in Android Settings and try again."
            }
        } catch (failure: Exception) {
            error = "Couldn't load installed apps: ${failure.localizedMessage ?: "Please try again."}"
            apps = emptyList()
            selectedPackages = emptySet()
        } finally {
            appCatalogLoaded = true
        }
    }

    LaunchedEffect(page, networkStatus) {
        while (page == MonoLabsPage.LOGS || page == MonoLabsPage.CELLULAR_STATUS) {
            val current = readNetworkStatus(context)
            if (current != networkStatus) {
                networkStatus = current
                if (page == MonoLabsPage.LOGS) addLog("Network changed: $current")
            }
            if (page == MonoLabsPage.CELLULAR_STATUS && hasSignalAccess) {
                cellularStatus = readCellularStatus(context)
            }
            delay(3_000)
        }
    }

    LaunchedEffect(runtime.stage, runtime.message) {
        when (runtime.stage) {
            EngineStage.STARTING -> addLog("Connecting · $networkStatus")
            EngineStage.FORWARDING -> addLog("Connected · $networkStatus")
            EngineStage.ERROR -> addLog(
                "Connection error: ${runtime.message ?: "Try again later. Refresh and retry."}",
            )
            EngineStage.STOPPED -> addLog("Disconnected")
        }
    }

    LaunchedEffect(speedTestRunning, selectedSpeedTestProvider) {
        if (!speedTestRunning) return@LaunchedEffect
        try {
            when (selectedSpeedTestProvider) {
                SpeedTestProvider.CLOUDFLARE -> {
                    speedTestPhase = "PING"
                    speedTestLiveMbps = null
                    speedTestPingMs = withContext(Dispatchers.IO) { measurePingMs() }
                    speedTestPhase = "DOWNLOAD"
                    val downloadMbps = measureDownloadMbps { currentMbps ->
                        withContext(Dispatchers.Main.immediate) { speedTestLiveMbps = currentMbps }
                    }
                    speedTestDownload = downloadMbps?.let(::formatMegabitsPerSecond)
                    speedTestPhase = "UPLOAD"
                    speedTestLiveMbps = null
                    val uploadMbps = measureUploadMbps { currentMbps ->
                        withContext(Dispatchers.Main.immediate) { speedTestLiveMbps = currentMbps }
                    }
                    speedTestUpload = uploadMbps?.let(::formatMegabitsPerSecond)
                    speedTestLiveMbps = uploadMbps ?: downloadMbps
                }
                SpeedTestProvider.MLAB -> {
                    val result = runMlabNdt7Test(
                        onPhase = { phase ->
                            scope.launch(Dispatchers.Main.immediate) {
                                speedTestPhase = phase
                                if (phase == "UPLOAD" || phase == "DOWNLOAD") speedTestLiveMbps = null
                            }
                        },
                        onProgress = { currentMbps ->
                            scope.launch(Dispatchers.Main.immediate) { speedTestLiveMbps = currentMbps }
                        },
                    )
                    speedTestPingMs = result.pingMs
                    speedTestDownload = result.downloadMbps?.let(::formatMegabitsPerSecond)
                    speedTestUpload = result.uploadMbps?.let(::formatMegabitsPerSecond)
                    speedTestServerLabel = result.serverLabel
                    speedTestLiveMbps = result.uploadMbps ?: result.downloadMbps
                }
                SpeedTestProvider.LIBRESPEED -> {
                    val result = runLibreSpeedTest(
                        onPhase = { phase ->
                            scope.launch(Dispatchers.Main.immediate) {
                                speedTestPhase = phase
                                if (phase == "UPLOAD" || phase == "DOWNLOAD") speedTestLiveMbps = null
                            }
                        },
                        onProgress = { currentMbps ->
                            scope.launch(Dispatchers.Main.immediate) { speedTestLiveMbps = currentMbps }
                        },
                    )
                    speedTestPingMs = result.pingMs
                    speedTestJitterMs = result.jitterMs
                    speedTestDownload = result.downloadMbps?.let(::formatMegabitsPerSecond)
                    speedTestUpload = result.uploadMbps?.let(::formatMegabitsPerSecond)
                    speedTestServerLabel = result.serverLabel
                    speedTestLiveMbps = result.uploadMbps ?: result.downloadMbps
                }
            }
            speedTestResult = if (speedTestDownload == null && speedTestUpload == null) {
                "No speed result was returned. Check the connection and try another test provider."
            } else {
                null
            }
            speedTestPhase = if (speedTestResult == null) "DONE" else "FAILED"
        } catch (cancelled: kotlinx.coroutines.CancellationException) {
            throw cancelled
        } catch (failure: Exception) {
            speedTestResult = failure.localizedMessage ?: "Network test failed. Check the connection and try again."
            speedTestPhase = "FAILED"
        } finally {
            speedTestRunning = false
        }
    }

    fun activatePublicServer() {
        if (publicServerTargets.isEmpty()) return
        val nextIndex = (publicServerRotation % publicServerTargets.size).also {
            publicServerRotation = (it + 1) % publicServerTargets.size
        }
        val target = publicServerTargets[nextIndex]
        val expiry = System.currentTimeMillis() + 30L * 24L * 60L * 60L * 1_000L
        publicAccessClockMs = System.currentTimeMillis()
        publicServerId = target.id
        publicServerExpiryMs = expiry
        selectedLatencyTargetId = target.id
        uiPreferences.edit()
            .putString("public_server_id", target.id)
            .putLong("public_server_expiry_ms", expiry)
            .putInt("public_server_rotation", publicServerRotation)
            .putString("selected_latency_target_id", target.id)
            .putString("notification_location_label", "${target.flag} ${target.city}, ${target.country}")
            .apply()
        publicServerDialogVisible = false
        page = MonoLabsPage.REGIONAL_LATENCY_DASHBOARD
        regionalLatencyResults = emptyMap()
        regionalLatencyRefreshToken += 1
        addLog("Free public server activated: ${target.city}, ${target.country}")
    }

    fun startVpn() {
        val downloadKbps = speedLimitKbps(download, downloadUnit)
        val uploadKbps = speedLimitKbps(upload, uploadUnit)
        if (downloadKbps == null || uploadKbps == null) {
            error = "Enter download and upload limits greater than zero."
            addLog(error.orEmpty())
            return
        }

        error = null
        limitsDirty = false
        networkStatus = readNetworkStatus(context)
        val guardianApps = guardianBlockedPackages.toList()
        val guardianSites = guardianWebsites
        val guardianAppMode = guardianApps.isNotEmpty()
        val vpnScope = if (guardianAppMode) TargetScope.APPLICATIONS else TargetScope.GLOBAL
        val deadServer = guardianAppMode
        val dnsProfile = selectedDnsProfile.ifBlank { "adguard" }
        addLog("Connecting. $networkStatus")
        addLog(
            if (dnsProfile == "adguard" || dnsProfile == "adguard-family") {
                "All-app ad/banner filtering enabled via ${MonolabsDnsServers.profile(dnsProfile).label}."
            } else {
                "DNS filtering profile: ${MonolabsDnsServers.profile(dnsProfile).label}."
            },
        )
        val guardianFaults = if (guardianSites.isEmpty()) {
            SpecialFaultConfig()
        } else {
            SpecialFaultConfig(
                networkBlackout = SpecialFault(
                    type = SpecialFaultType.NETWORK_BLACKOUT,
                    enabled = true,
                    blackoutMode = BlackoutMode.IMMEDIATE,
                    addressTargets = guardianSites,
                ),
            )
        }
        val rule = NetworkRule(
            id = "monolabs-user-limit",
            name = "MONOLABS",
            latencyMs = 0,
            jitterMs = 0,
            packetLossPercent = 0,
            downloadKbps = downloadKbps,
            uploadKbps = uploadKbps,
            isSystem = false,
            specialFaults = guardianFaults,
        )
        val selectedTarget = availableRegionalTargets.firstOrNull { it.id == selectedLatencyTargetId }
        if (selectedTarget != null) {
            val city = if (selectedTarget.city.equals(selectedTarget.country, ignoreCase = true)) {
                selectedTarget.country
            } else {
                "${selectedTarget.city}, ${selectedTarget.country}"
            }
            uiPreferences.edit()
                .putString("selected_latency_target_id", selectedTarget.id)
                .putString(
                    "notification_location_label",
                    "${selectedTarget.flag} $city",
                )
                .apply()
        }
        VpnServiceController.start(
            context = context,
            scope = vpnScope,
            selectedPackages = guardianApps,
            targetDomains = guardianSites,
            domainsByPackage = emptyMap(),
            rule = rule,
            deadServer = deadServer,
            dnsProfile = dnsProfile,
        )
    }

    LaunchedEffect(runtime.stage, download, upload, downloadUnit, uploadUnit, limitsDirty) {
        if (runtime.stage != EngineStage.FORWARDING || !limitsDirty) return@LaunchedEffect
        delay(300)
        val downloadKbps = speedLimitKbps(download, downloadUnit)
        val uploadKbps = speedLimitKbps(upload, uploadUnit)
        if (downloadKbps == null || uploadKbps == null) {
            error = "Enter positive download and upload limits. The last valid limits remain active."
            limitsDirty = false
            return@LaunchedEffect
        }
        val rule = NetworkRule(
            id = "monolabs-user-limit",
            name = "MONOLABS",
            latencyMs = 0,
            jitterMs = 0,
            packetLossPercent = 0,
            downloadKbps = downloadKbps,
            uploadKbps = uploadKbps,
            isSystem = false,
        )
        val guardianApps = guardianBlockedPackages.toList()
        val guardianSites = guardianWebsites
        val guardianAppMode = guardianApps.isNotEmpty()
        val guardianFaults = if (guardianSites.isEmpty()) SpecialFaultConfig() else SpecialFaultConfig(
            networkBlackout = SpecialFault(
                type = SpecialFaultType.NETWORK_BLACKOUT,
                enabled = true,
                blackoutMode = BlackoutMode.IMMEDIATE,
                addressTargets = guardianSites,
            ),
        )
        val deadServer = guardianAppMode
        val dnsProfile = selectedDnsProfile.ifBlank { "adguard" }
        pendingConfigId = VpnServiceController.update(
            context = context,
            scope = if (guardianAppMode) TargetScope.APPLICATIONS else TargetScope.GLOBAL,
            selectedPackages = guardianApps,
            targetDomains = guardianSites,
            domainsByPackage = emptyMap(),
            rule = rule.copy(specialFaults = guardianFaults),
            deadServer = deadServer,
            dnsProfile = dnsProfile,
        )
        limitsDirty = false
    }

    LaunchedEffect(appliedConfigId, failedConfigId, pendingConfigId) {
        val pending = pendingConfigId ?: return@LaunchedEffect
        when {
            failedConfigId >= pending -> {
                error = "Couldn't apply the updated limits. The previous limits are still active."
                addLog("Refresh failed. Try again later.")
                pendingConfigId = null
            }
            appliedConfigId >= pending -> {
                error = null
                addLog("Refresh successful. MONOLABS limits are active.")
                pendingConfigId = null
            }
        }
    }

    val vpnConsent = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult(),
    ) { result ->
        if (result.resultCode == android.app.Activity.RESULT_OK) {
            startVpn()
        } else {
            error = "VPN permission is required to limit traffic."
            addLog("VPN permission was not granted.")
        }
    }

    val notificationPermission = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission(),
    ) { granted ->
        if (granted) {
            val permissionIntent = VpnService.prepare(context)
            if (permissionIntent == null) startVpn() else vpnConsent.launch(permissionIntent)
        } else {
            error = "Allow MONOLABS notifications in Android Settings to see VPN status and live traffic rates."
        }
    }

    fun refreshConnection() {
        networkStatus = readNetworkStatus(context)
        when (runtime.stage) {
            EngineStage.STARTING -> addLog("Already reconnecting. $networkStatus")
            EngineStage.FORWARDING -> {
                addLog("Refreshing connection. $networkStatus")
                limitsDirty = true
            }
            EngineStage.ERROR, EngineStage.STOPPED -> {
                addLog("Refreshing connection. $networkStatus")
                val permissionIntent = VpnService.prepare(context)
                if (permissionIntent == null) startVpn() else vpnConsent.launch(permissionIntent)
            }
        }
    }

    LaunchedEffect(page, regionalLatencyRefreshToken, availableRegionalTargets) {
        if (page != MonoLabsPage.REGIONAL_LATENCY_DASHBOARD) return@LaunchedEffect
        while (true) {
            regionalLatencyRefreshing = true
            try {
                val refreshed = measureRegionalLatencies(context, availableRegionalTargets)
                regionalLatencyResults = retainSuccessfulLatencyResults(
                    targets = availableRegionalTargets,
                    previous = regionalLatencyResults,
                    refreshed = refreshed,
                )
                regionalLatencyLastUpdatedMs = System.currentTimeMillis()
            } finally {
                regionalLatencyRefreshing = false
            }
            delay(REGIONAL_LATENCY_AUTO_REFRESH_MS)
        }
    }

    val speedEditingEnabled = runtime.stage != EngineStage.STARTING

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(
                backgroundBrush(backgroundTheme)
            ),
    ) {
        LazyColumn(
            modifier = Modifier.weight(1f).fillMaxWidth(),
            contentPadding = androidx.compose.foundation.layout.PaddingValues(
                horizontal = 20.dp,
                vertical = 16.dp,
            ),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
        item {
            Header(
                uploadRate = runtime.stats.uploadBytesPerSecond,
                downloadRate = runtime.stats.downloadBytesPerSecond,
                onPageChange = { page = it },
                onPublicServer = { publicServerDialogVisible = true },
                showPublicServer = page == MonoLabsPage.HOME && !publicAccessValid,
                onClearLogs = { connectionLogs.clear() },
                onUpdateApp = {
                    appUpdateProgress = 1
                    appUpdateStatus = "Downloading latest app update... 1%"
                    scope.launch {
                        val result = downloadAndInstallLatestApk(context) { progress ->
                            withContext(kotlinx.coroutines.Dispatchers.Main.immediate) {
                                appUpdateProgress = progress
                                appUpdateStatus = "Downloading latest app update... $progress%"
                            }
                        }
                        appUpdateStatus = result.fold(
                            onSuccess = { "Download complete at 100%. Confirm the Android installer." },
                            onFailure = {
                                appUpdateProgress = null
                                "Update failed: ${it.message ?: "download unavailable"}"
                            },
                        )
                    }
                },
            )
        }
        item {
            appUpdateStatus?.let { status ->
                Text(status, color = SecondaryText, fontSize = 11.sp)
            }
            appUpdateProgress?.let { progress ->
                LinearProgressIndicator(
                    progress = progress / 100f,
                    modifier = Modifier.fillMaxWidth(),
                    color = Cyan,
                    trackColor = Field,
                )
            }
        }
        when (page) {
            MonoLabsPage.HOME -> {
            item {
                SpeedLimits(
                    download = download,
                    upload = upload,
                    downloadUnit = downloadUnit,
                    uploadUnit = uploadUnit,
                    enabled = speedEditingEnabled,
                    onDownloadChange = {
                        download = it
                        saveLimit("download", it)
                    },
                    onUploadChange = {
                        upload = it
                        saveLimit("upload", it)
                    },
                    onDownloadUnitChange = {
                        downloadUnit = it
                        saveLimit("download_unit", it)
                    },
                    onUploadUnitChange = {
                        uploadUnit = it
                        saveLimit("upload_unit", it)
                    },
                )
            }
            item {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (error != null || runtime.stage == EngineStage.ERROR) {
                        Text(
                            error ?: runtime.message.orEmpty(),
                            color = Color(0xFFFF7777),
                            fontSize = 13.sp,
                        )
                    }
                    Box(
                        modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        val connected = runtime.stage == EngineStage.FORWARDING
                        val connecting = runtime.stage == EngineStage.STARTING
                        val outerColors = when {
                            connected -> listOf(Color(0xFF75FFB0), Color(0xFF00A85A))
                            connecting -> listOf(Color(0xFFFFE082), Color(0xFFB8860B))
                            else -> listOf(Color(0xFF62F2FF), Color(0xFF008A9A))
                        }
                        val centerColors = when {
                            connected -> listOf(Color(0xFF28E979), Color(0xFF008844))
                            connecting -> listOf(Color(0xFF3F3A20), Color(0xFF202017))
                            else -> listOf(Color(0xFF174047), Color(0xFF11191C))
                        }
                        Box(
                            modifier = Modifier
                                .size(196.dp)
                                .shadow(if (connected) 20.dp else 14.dp, CircleShape)
                                .clip(CircleShape)
                                .background(Brush.verticalGradient(outerColors))
                                .border(2.dp, Color.White.copy(alpha = 0.38f), CircleShape)
                                .padding(12.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            Box(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .clip(CircleShape)
                                    .background(Brush.verticalGradient(centerColors))
                                    .border(1.dp, Color.White.copy(alpha = 0.26f), CircleShape)
                                    .clickable(enabled = !connecting) {
                                        if (connected) {
                                            VpnServiceController.stop(context)
                                        } else if (
                                            Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                                            ContextCompat.checkSelfPermission(
                                                context,
                                                Manifest.permission.POST_NOTIFICATIONS,
                                            ) != PackageManager.PERMISSION_GRANTED
                                        ) {
                                            notificationPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
                                        } else {
                                            val permissionIntent = VpnService.prepare(context)
                                            if (permissionIntent == null) startVpn() else vpnConsent.launch(permissionIntent)
                                        }
                                    },
                                contentAlignment = Alignment.Center,
                            ) {
                                Text(
                                    when {
                                        connected -> "CONNECTED"
                                        connecting -> "CONNECTING"
                                        !appCatalogLoaded -> "LOADING APPS"
                                        else -> "START"
                                    },
                                    color = if (connecting) Color(0xFFFFE082) else Color.White,
                                    fontSize = if (connected) 18.sp else 21.sp,
                                    fontWeight = FontWeight.Black,
                                    letterSpacing = 1.2.sp,
                                )
                            }
                        }
                    }
                }
            }
            }
            MonoLabsPage.APP_USAGE -> item {
                UsagePage(
                    usageRows = usageRows,
                    totalBytes = usageTotalBytes,
                    maxAppBytes = maxAppUsage,
                    exportMessage = exportMessage,
                    appsByPackage = apps.associateBy(InstalledApp::packageName),
                    networkStatus = networkStatus,
                )
            }
            MonoLabsPage.SPEED_TEST -> item {
                SpeedTestPage(
                    provider = selectedSpeedTestProvider,
                    onProviderChange = { provider ->
                        if (!speedTestRunning) {
                            selectedSpeedTestProvider = provider
                            uiPreferences.edit().putString("speed_test_provider", provider.name).apply()
                            speedTestResult = null
                            speedTestPingMs = null
                            speedTestJitterMs = null
                            speedTestDownload = null
                            speedTestUpload = null
                            speedTestServerLabel = null
                            speedTestLiveMbps = null
                            speedTestPhase = "READY"
                        }
                    },
                    measuring = speedTestRunning,
                    phase = speedTestPhase,
                    result = speedTestResult,
                    pingMs = speedTestPingMs,
                    jitterMs = speedTestJitterMs,
                    download = speedTestDownload,
                    upload = speedTestUpload,
                    serverLabel = speedTestServerLabel,
                    liveSpeedMbps = speedTestLiveMbps,
                    onStart = ::requestSpeedTestStart,
                )
            }
            MonoLabsPage.CELLULAR_STATUS -> item {
                CellularStatusPage(
                    status = cellularStatus,
                    error = cellularError,
                    permissionGranted = hasSignalAccess,
                    onRequestPermission = {
                        cellularPermissionLauncher.launch(
                            arrayOf(
                                Manifest.permission.READ_PHONE_STATE,
                                Manifest.permission.ACCESS_FINE_LOCATION,
                            ),
                        )
                    },
                )
            }
            MonoLabsPage.REGIONAL_LATENCY_DASHBOARD -> item {
                SlowConnectionPreset(onApply = {
                    download = "128"
                    upload = "128"
                    downloadUnit = "Kb/s"
                    uploadUnit = "Kb/s"
                    saveLimit("download", download)
                    saveLimit("upload", upload)
                    saveLimit("download_unit", downloadUnit)
                    saveLimit("upload_unit", uploadUnit)
                    if (running) limitsDirty = true
                })
                if (publicAccessValid) {
                    Spacer(Modifier.height(2.dp))
                    PublicAccessCard(
                        target = publicServerTargets.firstOrNull { it.id == publicServerId },
                        expiryMs = publicServerExpiryMs,
                    )
                }
                Spacer(Modifier.height(2.dp))
                RegionalLatencyDashboardPage(
                    results = regionalLatencyResults,
                    targets = availableRegionalTargets,
                    newTargetIds = NEW_LATENCY_TARGET_IDS,
                    isRefreshing = regionalLatencyRefreshing,
                    lastUpdatedAtMs = regionalLatencyLastUpdatedMs,
                    googlePingMessage = googlePingMessage,
                    selectedTargetId = selectedLatencyTargetId,
                    freeVipTargetId = publicServerId.takeIf { publicAccessValid },
                    darkMode = darkMode,
                    onRefresh = {
                        addLog("Manual server scan started")
                        regionalLatencyRefreshToken += 1
                        scope.launch {
                            googlePingMessage = withContext(Dispatchers.IO) { measureGooglePingBytes() }
                        }
                    },
                    onSelectTarget = {
                        selectedLatencyTargetId = it
                        val target = availableRegionalTargets.firstOrNull { item -> item.id == it }
                        if (target != null) {
                            val city = if (target.city.equals(target.country, ignoreCase = true)) {
                                target.country
                            } else {
                                "${target.city}, ${target.country}"
                            }
                            val label = "${target.flag} $city"
                            uiPreferences.edit()
                                .putString("selected_latency_target_id", it)
                                .putString("notification_location_label", label)
                                .apply()
                            if (running) VpnServiceController.refreshNotificationLocation(context)
                            addLog("Location selected: $city")
                        }
                    },
                )
            }
            MonoLabsPage.SERVER_UPDATE -> item {
                ServerUpdatePage(
                    darkMode = darkMode,
                    onApply = {
                        selectedLatencyTargetId = "ph-manila3"
                        uiPreferences.edit()
                            .putString("selected_latency_target_id", "ph-manila3")
                            .putString("notification_location_label", "🇵🇭 Philippines Manila 3")
                            .apply()
                    },
                    onClose = { page = MonoLabsPage.REGIONAL_LATENCY_DASHBOARD },
                )
            }
            MonoLabsPage.WHATS_NEW -> item {
                WhatsNewPage(
                    darkMode = darkMode,
                    onExit = { page = MonoLabsPage.HOME },
                    onContinue = { page = MonoLabsPage.REGIONAL_LATENCY_DASHBOARD },
                    onFollowFacebook = {
                        context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("https://www.facebook.com/profile.php?id=61594131315720")))
                    },
                )
            }
            MonoLabsPage.SETTINGS -> item {
                SettingsPage(
                    backgroundTheme = backgroundTheme,
                    selectedDnsProfile = selectedDnsProfile,
                    guardianWebsites = guardianWebsites,
                    guardianBlockedPackages = guardianBlockedPackages,
                    guardianBlockTheme = guardianBlockTheme,
                    guardianBlockMessage = guardianBlockMessage,
                    installedApps = apps,
                    updateStatus = appUpdateStatus,
                    updateProgress = appUpdateProgress,
                    onThemeSelected = { theme ->
                        backgroundTheme = theme
                        val isDark = theme != "basic"
                        darkMode = isDark
                        uiPreferences.edit()
                            .putString("background_theme", theme)
                            .putBoolean("dark_mode", isDark)
                            .apply()
                    },
                    onDnsSelected = { profileId ->
                        selectedDnsProfile = profileId
                        uiPreferences.edit().putString("dns_profile", profileId).apply()
                        if (running) limitsDirty = true
                        addLog("DNS profile changed: ${MonolabsDnsServers.profile(profileId).label}")
                    },
                    onGuardianChanged = { websites, packages, theme, message ->
                        guardianWebsites = websites
                        guardianBlockedPackages = packages
                        guardianBlockTheme = theme
                        guardianBlockMessage = message
                        uiPreferences.edit()
                            .putString("guardian_websites", encodeStringList(websites))
                            .putStringSet("guardian_blocked_packages", packages)
                            .putString("guardian_block_theme", theme)
                            .putString("guardian_block_message", message)
                            .apply()
                        addLog("Parental Guardian updated · ${websites.size} websites · ${packages.size} apps")
                        if (running) startVpn()
                    },
                    onClearAppData = {
                        uiPreferences.edit().clear().apply()
                        publicServerId = null
                        publicServerExpiryMs = 0L
                        selectedDnsProfile = "adguard"
                        guardianWebsites = emptyList()
                        guardianBlockedPackages = emptySet()
                        guardianBlockTheme = "white"
                        guardianBlockMessage = "404 NOT FOUND"
                        backgroundTheme = "default"
                        darkMode = true
                        addLog("App settings cleared")
                    },
                    onUpdateApp = {
                        appUpdateProgress = 1
                        appUpdateStatus = "Downloading latest app update... 1%"
                        scope.launch {
                            val result = downloadAndInstallLatestApk(context) { progress ->
                                withContext(kotlinx.coroutines.Dispatchers.Main.immediate) {
                                    appUpdateProgress = progress
                                    appUpdateStatus = "Downloading latest app update... $progress%"
                                }
                            }
                            appUpdateStatus = result.fold(
                                onSuccess = { "Download complete at 100%. Confirm the Android installer." },
                                onFailure = {
                                    appUpdateProgress = null
                                    "Update failed: ${it.message ?: "download unavailable"}"
                                },
                            )
                        }
                    },
                    onBack = { page = MonoLabsPage.HOME },
                )
            }
            MonoLabsPage.LOGS -> item {
                ConnectionLogsPage(
                    entries = connectionLogs,
                    networkStatus = networkStatus,
                    stage = runtime.stage,
                    onRefresh = ::refreshConnection,
                    onClear = {
                        connectionLogs.clear()
                    },
                    onExit = { page = MonoLabsPage.HOME },
                )
            }
        }
            item { Spacer(Modifier.height(8.dp)) }
        }
        MainBottomNavigationBar(
            currentPage = page,
            onNavigate = { page = it },
        )
    }
    if (publicServerDialogVisible) {
        PublicServerDialog(
            targets = publicServerTargets,
            onDismiss = { publicServerDialogVisible = false },
            onGetFree = ::activatePublicServer,
        )
    }
    if (showMlabDataConsent) {
        AlertDialog(
            onDismissRequest = { showMlabDataConsent = false },
            title = { Text("M-LAB TEST DATA") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        "M-Lab may collect your public IP address, test time, connection measurements, and app metadata. Its test data is published for research and retained indefinitely. Continue only if you agree.",
                        color = SecondaryText,
                        fontSize = 12.sp,
                    )
                    TextButton(
                        onClick = {
                            context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(MLAB_DATA_POLICY_URL)))
                        },
                    ) {
                        Text("READ M-LAB PRIVACY POLICY")
                    }
                }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        mlabDataPolicyAccepted = true
                        uiPreferences.edit().putBoolean("mlab_data_policy_accepted", true).apply()
                        showMlabDataConsent = false
                        startSpeedTestNow()
                    },
                ) {
                    Text("AGREE & START")
                }
            },
            dismissButton = {
                TextButton(onClick = { showMlabDataConsent = false }) { Text("NOT NOW") }
            },
        )
    }
}

@Composable
private fun MainBottomNavigationBar(
    currentPage: MonoLabsPage,
    onNavigate: (MonoLabsPage) -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 14.dp, vertical = 8.dp)
            .shadow(12.dp, RoundedCornerShape(20.dp))
            .clip(RoundedCornerShape(20.dp))
            .background(Color(0xFF182226))
            .border(1.dp, Color(0xFF34464B), RoundedCornerShape(20.dp))
            .padding(5.dp),
        horizontalArrangement = Arrangement.spacedBy(5.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        BottomNavigationItem(
            modifier = Modifier.weight(1f),
            icon = "⌂",
            label = "HOME",
            selected = currentPage == MonoLabsPage.HOME,
            onClick = { onNavigate(MonoLabsPage.HOME) },
        )
        BottomNavigationItem(
            modifier = Modifier.weight(1f),
            icon = "◎",
            label = "IP LOCATIONS",
            selected = currentPage == MonoLabsPage.REGIONAL_LATENCY_DASHBOARD,
            onClick = { onNavigate(MonoLabsPage.REGIONAL_LATENCY_DASHBOARD) },
        )
        BottomNavigationItem(
            modifier = Modifier.weight(1f),
            icon = "⚙",
            label = "SETTINGS",
            selected = currentPage == MonoLabsPage.SETTINGS,
            onClick = { onNavigate(MonoLabsPage.SETTINGS) },
        )
    }
}

@Composable
private fun BottomNavigationItem(
    modifier: Modifier,
    icon: String,
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
) {
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(15.dp))
            .background(if (selected) Color(0xFF12353B) else Color.Transparent)
            .clickable(onClick = onClick)
            .padding(vertical = 7.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(1.dp),
    ) {
        Text(icon, color = if (selected) Cyan else SecondaryText, fontSize = 19.sp, lineHeight = 20.sp)
        Text(
            label,
            color = if (selected) Cyan else SecondaryText,
            fontSize = 9.sp,
            fontWeight = FontWeight.Bold,
            letterSpacing = 0.4.sp,
        )
    }
}



private fun normalizeGuardianWebsite(value: String): String? = runCatching {
    val raw = value.trim().lowercase().removePrefix("https://").removePrefix("http://").substringBefore('/').substringBefore('?').trimEnd('.')
    raw.takeIf { it.contains('.') && !it.contains(' ') && it.length <= 253 }
}.getOrNull()

private fun readStringList(preferences: android.content.SharedPreferences, key: String): List<String> = runCatching {
    val array = JSONArray(preferences.getString(key, "[]") ?: "[]")
    List(array.length()) { array.getString(it) }
}.getOrDefault(emptyList())

private fun encodeStringList(values: List<String>): String = JSONArray(values).toString()

private fun readStringSet(preferences: android.content.SharedPreferences, key: String): Set<String> =
    preferences.getStringSet(key, emptySet()).orEmpty()

private fun backgroundBrush(theme: String): Brush = when (theme) {
    "basic" -> Brush.verticalGradient(listOf(Color(0xFFEAF5F7), Color(0xFFF7FAFB), Color(0xFFDDECEF)))
    "classic" -> Brush.verticalGradient(listOf(Color(0xFF071E26), Color(0xFF102F38), Color(0xFF071217)))
    else -> Brush.verticalGradient(listOf(if (MonoLabsUi.darkMode) Color(0xFF15191C) else Color(0xFFE9EFF1), Screen, Screen))
}

@Composable
private fun SettingsPage(
    backgroundTheme: String,
    selectedDnsProfile: String,
    guardianWebsites: List<String>,
    guardianBlockedPackages: Set<String>,
    guardianBlockTheme: String,
    guardianBlockMessage: String,
    installedApps: List<InstalledApp>,
    updateStatus: String?,
    updateProgress: Int?,
    onThemeSelected: (String) -> Unit,
    onDnsSelected: (String) -> Unit,
    onGuardianChanged: (List<String>, Set<String>, String, String) -> Unit,
    onClearAppData: () -> Unit,
    onUpdateApp: () -> Unit,
    onBack: () -> Unit,
) {
    var section by remember { mutableStateOf<String?>(null) }
    var pendingTheme by remember(backgroundTheme) { mutableStateOf(backgroundTheme) }
    var pendingDns by remember(selectedDnsProfile) { mutableStateOf(selectedDnsProfile) }
    var confirmClear by remember { mutableStateOf(false) }
    val profileOptions = MonolabsDnsServers.profiles

    Column(modifier = Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(13.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            TextButton(onClick = { if (section == null) onBack() else section = null }) {
                Text("‹ BACK", color = Cyan, fontWeight = FontWeight.Bold)
            }
            Text(
                when (section) {
                    "theme" -> "BACKGROUND THEME"
                    "dns" -> "DNS PROVIDER"
                    "guardian" -> "PARENTAL GUARDIAN"
                    else -> "SETTINGS"
                },
                color = Cyan,
                fontSize = 20.sp,
                fontWeight = FontWeight.Black,
            )
        }
        if (section == null) {
            Text("Customize MONOLABS appearance and network preferences.", color = SecondaryText, fontSize = 11.sp)
            SettingsActionCard("BACKGROUND THEME", "Choose Default, Basic, or Classic 3D", "▣") { section = "theme" }
            SettingsActionCard(
                "DNS PROVIDER",
                profileOptions.firstOrNull { it.id == selectedDnsProfile }?.label ?: "Public DNS",
                "◉",
            ) { section = "dns" }
            SettingsActionCard(
                "PARENTAL GUARDIAN",
                "${guardianWebsites.size} websites · ${guardianBlockedPackages.size} blocked apps",
                "⌁",
            ) { section = "guardian" }
            SettingsActionCard("CLEAR APP DATA", "Clear MONOLABS preferences and public access state", "⌫") { confirmClear = true }
            SettingsActionCard("UPDATE APP", "Download and install the newest signed APK", "↻") { onUpdateApp() }
            updateStatus?.let { Text(it, color = if (it.startsWith("Update failed")) Color(0xFFFF7777) else SecondaryText, fontSize = 11.sp) }
            updateProgress?.let {
                LinearProgressIndicator(progress = it / 100f, modifier = Modifier.fillMaxWidth(), color = Cyan, trackColor = Field)
            }
        } else if (section == "theme") {
            Text("Select one background style, then press SAVE.", color = SecondaryText, fontSize = 11.sp)
            listOf("default" to "Default", "basic" to "Basic", "classic" to "Classic 3D").forEach { (id, label) ->
                SettingsChoiceRow(label, "${label} background theme", pendingTheme == id) { pendingTheme = id }
            }
            SettingsSaveButton {
                onThemeSelected(pendingTheme)
                section = null
            }
        } else if (section == "dns") {
            Text("Select one resolver profile, then press CONFIRM.", color = SecondaryText, fontSize = 11.sp)
            profileOptions.forEach { profile ->
                SettingsChoiceRow(profile.label, profile.description, pendingDns == profile.id) { pendingDns = profile.id }
            }
            SettingsSaveButton(label = "CONFIRM") {
                onDnsSelected(pendingDns)
                section = null
            }
        } else {
            ParentalGuardianPage(
                websites = guardianWebsites,
                blockedPackages = guardianBlockedPackages,
                blockTheme = guardianBlockTheme,
                blockMessage = guardianBlockMessage,
                installedApps = installedApps,
                onSave = onGuardianChanged,
            )
        }
    }
    if (confirmClear) {
        AlertDialog(
            onDismissRequest = { confirmClear = false },
            title = { Text("CLEAR APP DATA") },
            text = { Text("This clears MONOLABS preferences, selected DNS, theme, and public-server access. The installed app and VPN package remain intact.") },
            confirmButton = {
                TextButton(onClick = { confirmClear = false; onClearAppData() }) { Text("CLEAR") }
            },
            dismissButton = { TextButton(onClick = { confirmClear = false }) { Text("CANCEL") } },
        )
    }
}

@Composable
private fun ParentalGuardianPage(
    websites: List<String>,
    blockedPackages: Set<String>,
    blockTheme: String,
    blockMessage: String,
    installedApps: List<InstalledApp>,
    onSave: (List<String>, Set<String>, String, String) -> Unit,
) {
    var websiteInput by remember { mutableStateOf("") }
    var appSearch by remember { mutableStateOf("") }
    var pendingWebsites by remember(websites) { mutableStateOf(websites) }
    var pendingPackages by remember(blockedPackages) { mutableStateOf(blockedPackages) }
    var pendingTheme by remember(blockTheme) { mutableStateOf(blockTheme) }
    var pendingMessage by remember(blockMessage) { mutableStateOf(blockMessage) }
    val visibleApps = installedApps
        .filter { appSearch.isBlank() || it.label.contains(appSearch, true) || it.packageName.contains(appSearch, true) }
        .take(30)

    Column(verticalArrangement = Arrangement.spacedBy(9.dp)) {
        Text("Block websites and apps on this device. Changes are saved automatically when you press SAVE.", color = SecondaryText, fontSize = 11.sp)
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(7.dp)) {
            OutlinedTextField(
                value = websiteInput,
                onValueChange = { websiteInput = it },
                modifier = Modifier.weight(1f),
                label = { Text("ENTER WEBSITE LINK") },
                singleLine = true,
            )
            Box(
                modifier = Modifier.clip(RoundedCornerShape(12.dp)).background(Cyan).clickable {
                    val host = normalizeGuardianWebsite(websiteInput)
                    if (host != null && host !in pendingWebsites) pendingWebsites = pendingWebsites + host
                    websiteInput = ""
                }.padding(horizontal = 11.dp, vertical = 14.dp),
                contentAlignment = Alignment.Center,
            ) { Text("CONFIRM", color = Color.Black, fontSize = 10.sp, fontWeight = FontWeight.Black) }
        }
        if (pendingWebsites.isNotEmpty()) {
            Text("BLOCKED WEBSITES", color = Cyan, fontSize = 11.sp, fontWeight = FontWeight.Black)
            pendingWebsites.forEach { site ->
                Row(
                    modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(11.dp)).background(Card).padding(10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(site, color = PrimaryText, fontSize = 12.sp, modifier = Modifier.weight(1f))
                    TextButton(onClick = { pendingWebsites = pendingWebsites - site }) { Text("DELETE", color = Color(0xFFFF7777), fontSize = 10.sp) }
                }
            }
        }
        Text("APP BLOCKER", color = Cyan, fontSize = 11.sp, fontWeight = FontWeight.Black)
        OutlinedTextField(
            value = appSearch,
            onValueChange = { appSearch = it },
            modifier = Modifier.fillMaxWidth(),
            label = { Text("SEARCH INSTALLED APPS") },
            singleLine = true,
        )
        visibleApps.forEach { app ->
            val blocked = app.packageName in pendingPackages
            Row(
                modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(11.dp)).background(if (blocked) Color(0xFF3B2025) else Card).padding(horizontal = 11.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(app.label, color = PrimaryText, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                    Text(app.packageName, color = SecondaryText, fontSize = 9.sp)
                }
                TextButton(onClick = {
                    pendingPackages = if (blocked) pendingPackages - app.packageName else pendingPackages + app.packageName
                }) { Text(if (blocked) "UNBLOCK" else "BLOCK", color = if (blocked) Color(0xFFFF9A9A) else Cyan, fontSize = 10.sp, fontWeight = FontWeight.Bold) }
            }
        }
        Text("BLOCKED PAGE CUSTOMIZE", color = Cyan, fontSize = 11.sp, fontWeight = FontWeight.Black)
        Text("404-style preview for blocked websites and apps. HTTPS pages cannot be replaced inside another app without unsafe certificate interception.", color = SecondaryText, fontSize = 10.sp)
        OutlinedTextField(value = pendingMessage, onValueChange = { pendingMessage = it }, modifier = Modifier.fillMaxWidth(), label = { Text("404 MESSAGE") }, singleLine = true)
        listOf("white" to "White background / black text", "black" to "Black background / white text", "blue" to "Blue background / white text").forEach { (id, label) ->
            SettingsChoiceRow(label, "Blocked page theme", pendingTheme == id) { pendingTheme = id }
        }
        val previewBackground = when (pendingTheme) {
            "black" -> Color(0xFF080B0D)
            "blue" -> Color(0xFF0D2D55)
            else -> Color.White
        }
        val previewText = if (pendingTheme == "white") Color(0xFF182126) else Color.White
        Column(
            modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(previewBackground)
                .border(1.dp, Cyan.copy(alpha = 0.7f), RoundedCornerShape(18.dp)).padding(22.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(7.dp),
        ) {
            Text("404", color = Cyan, fontSize = 38.sp, fontWeight = FontWeight.Black)
            Text(pendingMessage.ifBlank { "404 NOT FOUND" }.uppercase(), color = previewText, fontSize = 15.sp, fontWeight = FontWeight.Black, textAlign = TextAlign.Center)
            Text("MONOLABS · PARENTAL GUARDIAN", color = previewText.copy(alpha = 0.62f), fontSize = 8.sp, letterSpacing = 1.sp)
        }
        SettingsSaveButton(label = "SAVE") {
            onSave(pendingWebsites, pendingPackages, pendingTheme, pendingMessage.ifBlank { "404 NOT FOUND" })
        }
    }
}

@Composable
private fun SettingsActionCard(title: String, subtitle: String, icon: String, onClick: () -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth().shadow(7.dp, RoundedCornerShape(17.dp)).clip(RoundedCornerShape(17.dp))
            .background(Brush.horizontalGradient(listOf(Color(0xFF173B44), Color(0xFF20282B))))
            .border(1.dp, Color(0xFF3F8992), RoundedCornerShape(17.dp)).clickable(onClick = onClick).padding(15.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(modifier = Modifier.size(38.dp).clip(CircleShape).background(Color(0xFF0E6975)).border(1.dp, Cyan, CircleShape), contentAlignment = Alignment.Center) {
            Text(icon, color = Color.White, fontSize = 18.sp, fontWeight = FontWeight.Bold)
        }
        Spacer(Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(title, color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Black, letterSpacing = .7.sp)
            Text(subtitle, color = Color(0xFFB8CED1), fontSize = 10.sp)
        }
        Text("›", color = Cyan, fontSize = 25.sp)
    }
}

@Composable
private fun SettingsChoiceRow(label: String, subtitle: String, selected: Boolean, onClick: () -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(15.dp)).background(if (selected) Color(0xFF153D43) else Card)
            .border(1.dp, if (selected) Cyan else Color(0xFF3A4649), RoundedCornerShape(15.dp)).clickable(onClick = onClick).padding(13.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(modifier = Modifier.size(22.dp).clip(CircleShape).border(2.dp, if (selected) Color(0xFF59D6AA) else SecondaryText, CircleShape).padding(4.dp)) {
            if (selected) Box(modifier = Modifier.fillMaxSize().clip(CircleShape).background(Color(0xFF59D6AA)))
        }
        Spacer(Modifier.width(12.dp))
        Column {
            Text(label, color = if (selected) Cyan else PrimaryText, fontSize = 13.sp, fontWeight = FontWeight.Bold)
            Text(subtitle, color = SecondaryText, fontSize = 10.sp)
        }
    }
}

@Composable
private fun SettingsSaveButton(label: String = "SAVE", onClick: () -> Unit) {
    Box(
        modifier = Modifier.fillMaxWidth().shadow(8.dp, RoundedCornerShape(13.dp)).clip(RoundedCornerShape(13.dp))
            .background(Brush.verticalGradient(listOf(Color(0xFF5BEAF6), Color(0xFF087985))))
            .clickable(onClick = onClick).padding(vertical = 13.dp),
        contentAlignment = Alignment.Center,
    ) { Text(label, color = Color.White, fontWeight = FontWeight.Black, letterSpacing = 1.sp) }
}

@Composable
private fun PublicAccessCard(
    target: RegionalLatencyTarget?,
    expiryMs: Long,
) {
    val expiryText = java.text.SimpleDateFormat("MMM d, yyyy · h:mm a", Locale.US).format(java.util.Date(expiryMs))
    Row(
        modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(15.dp))
            .background(Brush.horizontalGradient(listOf(Color(0xFF123F46), Color(0xFF1D252A))))
            .border(1.dp, Color(0xFF3BD8E5), RoundedCornerShape(15.dp)).padding(12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text("PUBLIC ACCESS ACTIVE", color = Color(0xFF73F2FF), fontSize = 10.sp, fontWeight = FontWeight.Black, letterSpacing = 1.sp)
            Text(target?.let { "${it.flag} ${it.city}, ${it.country}" } ?: "Public location", color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.Bold)
            Text("Expires $expiryText", color = Color(0xFFB7C6C9), fontSize = 10.sp)
        }
        Text("30 DAYS", color = Color(0xFFFFE082), fontSize = 10.sp, fontWeight = FontWeight.Black)
    }
}

@Composable
private fun PublicServerDialog(
    targets: List<RegionalLatencyTarget>,
    onDismiss: () -> Unit,
    onGetFree: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = Color.Transparent,
        title = null,
        text = {
            Column(
                modifier = Modifier.fillMaxWidth().shadow(18.dp, RoundedCornerShape(24.dp))
                    .clip(RoundedCornerShape(24.dp))
                    .background(Brush.verticalGradient(listOf(Color(0xFF174D58), Color(0xFF0D2027))))
                    .border(2.dp, Color(0xFF63EAF6), RoundedCornerShape(24.dp)).padding(18.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Text("VIP ACCESS", color = Color(0xFFFFE082), fontSize = 22.sp, fontWeight = FontWeight.Black, letterSpacing = 1.3.sp)
                Text("30 DAYS", color = Color(0xFF73F2FF), fontSize = 12.sp, fontWeight = FontWeight.Black, letterSpacing = 1.1.sp)
                Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
                    targets.forEach { target ->
                        Row(
                            modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp))
                                .background(Color.White.copy(alpha = 0.08f)).padding(horizontal = 10.dp, vertical = 7.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(target.flag, fontSize = 18.sp)
                            Spacer(Modifier.width(8.dp))
                            Text("${target.city}, ${target.country}", color = Color.White, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                        }
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                    TextButton(onClick = onDismiss, modifier = Modifier.weight(1f)) { Text("CLOSE", color = Color.White) }
                    Box(
                        modifier = Modifier.weight(1f).shadow(8.dp, RoundedCornerShape(12.dp))
                            .clip(RoundedCornerShape(12.dp)).background(Brush.verticalGradient(listOf(Color(0xFF58F1FF), Color(0xFF087985))))
                            .clickable(onClick = onGetFree).padding(vertical = 11.dp),
                        contentAlignment = Alignment.Center,
                    ) { Text("GET ACCESS", color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Black, letterSpacing = .8.sp) }
                }
            }
        },
        confirmButton = {},
    )
}

@Composable
private fun Header(
    uploadRate: Long,
    downloadRate: Long,
    onPageChange: (MonoLabsPage) -> Unit,
    onPublicServer: () -> Unit,
    showPublicServer: Boolean,
    onClearLogs: () -> Unit,
    onUpdateApp: () -> Unit,
) {
    var menuExpanded by remember { mutableStateOf(false) }
    Row(verticalAlignment = Alignment.CenterVertically) {
        Image(
            painter = painterResource(R.drawable.monolabs_intro_character),
            contentDescription = "Anime mascot pointing to MONOLABS",
            modifier = Modifier.size(width = 64.dp, height = 64.dp),
            contentScale = ContentScale.Fit,
        )
        Spacer(Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text("MONOLABS", color = Cyan, fontSize = 23.sp, fontWeight = FontWeight.Bold)
            Text("SPEED LIMITER PRO", color = SecondaryText, fontSize = 10.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.1.sp)
        }
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
            if (showPublicServer) Box(
                modifier = Modifier
                    .size(45.dp)
                    .shadow(9.dp, CircleShape)
                    .clip(CircleShape)
                    .background(Brush.verticalGradient(listOf(Color(0xFFFFE99C), Color(0xFFD69C29), Color(0xFF80500B))))
                    .border(1.5.dp, Color(0xFFFFF2C0), CircleShape)
                    .clickable(onClick = onPublicServer),
                contentAlignment = Alignment.Center,
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
                    Text("♛", color = Color(0xFF342100), fontSize = 14.sp, lineHeight = 13.sp, fontWeight = FontWeight.Black)
                    Text("VIP", color = Color(0xFF342100), fontSize = 10.sp, lineHeight = 11.sp, fontWeight = FontWeight.Black, letterSpacing = 0.6.sp)
                }
            }
            Box {
                Row(
                    modifier = Modifier
                        .clip(RoundedCornerShape(15.dp))
                        .background(if (menuExpanded) Color(0xFF17363C) else Card)
                        .border(1.dp, if (menuExpanded) Cyan else Color(0xFF414141), RoundedCornerShape(15.dp))
                        .clickable { menuExpanded = true }
                        .padding(horizontal = 11.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text("MENU", color = if (menuExpanded) Cyan else PrimaryText, fontSize = 10.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.1.sp)
                    Spacer(Modifier.width(5.dp))
                    Text("⋮", color = Cyan, fontSize = 23.sp, fontWeight = FontWeight.Bold, lineHeight = 18.sp)
                }
                DropdownMenu(expanded = menuExpanded, onDismissRequest = { menuExpanded = false }) {
                    DropdownMenuItem(text = { Text("MONOLABS Home") }, onClick = { onPageChange(MonoLabsPage.HOME); menuExpanded = false })
                    DropdownMenuItem(text = { Text("App Data Usage") }, onClick = { onPageChange(MonoLabsPage.APP_USAGE); menuExpanded = false })
                    DropdownMenuItem(text = { Text("Speed Test") }, onClick = { onPageChange(MonoLabsPage.SPEED_TEST); menuExpanded = false })
                    DropdownMenuItem(text = { Text("Connection Logs") }, onClick = { onPageChange(MonoLabsPage.LOGS); menuExpanded = false })
                    DropdownMenuItem(text = { Text("Clear Logs") }, onClick = { onClearLogs(); menuExpanded = false })
                    DropdownMenuItem(text = { Text("Update App") }, onClick = { onUpdateApp(); menuExpanded = false })
                }
            }
        }
    }
    Spacer(Modifier.height(14.dp))
    Row(
        modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(Card)
            .border(1.dp, Color(0xFF3A3A3A), RoundedCornerShape(18.dp)).padding(horizontal = 16.dp, vertical = 13.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        CurrentRate("DOWNLOAD", downloadRate, Cyan)
        CurrentRate("UPLOAD", uploadRate, Color(0xFF59D6AA))
    }
}

@Composable
private fun SpeedTestPage(
    provider: SpeedTestProvider,
    onProviderChange: (SpeedTestProvider) -> Unit,
    measuring: Boolean,
    phase: String,
    result: String?,
    pingMs: Long?,
    jitterMs: Long?,
    download: String?,
    upload: String?,
    serverLabel: String?,
    liveSpeedMbps: Double?,
    onStart: () -> Unit,
) {
    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Text("NETWORK SPEED", color = Cyan, fontSize = 19.sp, fontWeight = FontWeight.Bold)
        Row(horizontalArrangement = Arrangement.spacedBy(7.dp)) {
            SpeedTestProvider.entries.forEach { option ->
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(14.dp))
                        .background(if (provider == option) Color(0xFF16353B) else Card)
                        .border(1.dp, if (provider == option) Cyan else Color(0xFF3A3A3A), RoundedCornerShape(14.dp))
                        .clickable(enabled = !measuring) { onProviderChange(option) }
                        .padding(horizontal = 7.dp, vertical = 11.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(3.dp),
                ) {
                    Text(option.label, color = if (provider == option) Cyan else PrimaryText, fontSize = 10.sp, fontWeight = FontWeight.Bold, maxLines = 1)
                    Text(if (provider == option) "SELECTED" else "CHOOSE", color = SecondaryText, fontSize = 8.sp, letterSpacing = 0.7.sp)
                }
            }
        }
        Text(provider.description, color = SecondaryText, fontSize = 11.sp)

        if (provider == SpeedTestProvider.CLOUDFLARE) {
            val (liveValue, liveUnit) = liveSpeedMbps?.let(::formatLiveSpeedReadout) ?: ("—" to "Mbps")
            val targetProgress = when {
                measuring && phase == "PING" -> 0.18f
                measuring && phase == "DOWNLOAD" -> 0.52f
                measuring && phase == "UPLOAD" -> 0.82f
                phase == "DONE" -> 1f
                else -> 0.06f
            }
            val animatedProgress by animateFloatAsState(
                targetValue = targetProgress,
                animationSpec = tween(durationMillis = 650),
                label = "speed-ring-progress",
            )
            val rotationTransition = rememberInfiniteTransition(label = "speed-ring-rotation")
            val highlightRotation by rotationTransition.animateFloat(
                initialValue = 0f,
                targetValue = 360f,
                animationSpec = infiniteRepeatable(animation = tween(durationMillis = 1150)),
                label = "speed-ring-highlight",
            )
            Box(
                modifier = Modifier.fillMaxWidth().height(242.dp),
                contentAlignment = Alignment.Center,
            ) {
                Canvas(modifier = Modifier.size(220.dp).padding(8.dp)) {
                    val ring = Stroke(width = 24f, cap = StrokeCap.Round)
                    drawArc(Field, -90f, 360f, false, style = ring)
                    drawArc(if (measuring) Cyan else Color(0xFF39D98A), -90f, 360f * animatedProgress, false, style = ring)
                    if (measuring) {
                        drawArc(Color.White.copy(alpha = 0.9f), highlightRotation - 90f, 34f, false, style = Stroke(width = 7f, cap = StrokeCap.Round))
                    }
                }
                Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
                    Text(liveValue, color = PrimaryText, fontSize = 43.sp, fontWeight = FontWeight.Black, maxLines = 1)
                    Text(liveUnit, color = Cyan, fontSize = 15.sp, fontWeight = FontWeight.Bold)
                    Spacer(Modifier.height(4.dp))
                    Text(if (measuring) phase else if (phase == "DONE") "COMPLETE" else phase, color = SecondaryText, fontSize = 9.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.sp)
                }
            }
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                SpeedResultCard("PING", pingMs?.let { "$it ms" } ?: "—", Cyan, Modifier.weight(1f))
                SpeedResultCard("DOWNLOAD", download ?: "—", Color(0xFF59D6AA), Modifier.weight(1f))
                SpeedResultCard("UPLOAD", upload ?: "—", Color(0xFFF2C811), Modifier.weight(1f))
            }
        } else {
            val liveReadout = liveSpeedMbps?.let(::formatMegabitsPerSecond) ?: "—"
            val progress = when {
                measuring && phase.contains("DISCOVER") -> 0.12f
                measuring && phase.contains("FINDING") -> 0.12f
                measuring && phase.contains("PING") -> 0.25f
                measuring && phase == "DOWNLOAD" -> 0.55f
                measuring && phase == "UPLOAD" -> 0.82f
                phase == "DONE" -> 1f
                else -> 0f
            }
            Column(
                modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(Card)
                    .border(1.dp, Color(0xFF3A3A3A), RoundedCornerShape(20.dp)).padding(17.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Text(if (provider == SpeedTestProvider.MLAB) "M-LAB NDT7 MEASUREMENT" else "LIBRESPEED MEASUREMENT", color = Cyan, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                Text(if (measuring) phase else if (phase == "DONE") "TEST COMPLETE" else phase, color = SecondaryText, fontSize = 10.sp, fontWeight = FontWeight.Bold, letterSpacing = 0.9.sp)
                LinearProgressIndicator(progress = progress, modifier = Modifier.fillMaxWidth(), color = Cyan, trackColor = Field)
                Text("LIVE THROUGHPUT  ·  $liveReadout", color = PrimaryText, fontSize = 18.sp, fontWeight = FontWeight.Black)
                if (!serverLabel.isNullOrBlank()) Text("Test server: $serverLabel", color = SecondaryText, fontSize = 11.sp)
                if (provider == SpeedTestProvider.MLAB) {
                    Text("NDT7 download and upload run as separate secure WebSocket tests.", color = SecondaryText, fontSize = 10.sp)
                }
            }
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                SpeedResultCard("PING", pingMs?.let { "$it ms" } ?: "—", Cyan, Modifier.weight(1f))
                SpeedResultCard("JITTER", jitterMs?.let { "$it ms" } ?: "—", Color(0xFF80B8FF), Modifier.weight(1f))
            }
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                SpeedResultCard("DOWNLOAD", download ?: "—", Color(0xFF59D6AA), Modifier.weight(1f))
                SpeedResultCard("UPLOAD", upload ?: "—", Color(0xFFF2C811), Modifier.weight(1f))
            }
        }
        if (result != null) {
            Text(result, color = Color(0xFFFF7777), fontSize = 12.sp)
        }
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(18.dp))
                .background(if (!measuring) Cyan else Field)
                .clickable(enabled = !measuring, onClick = onStart)
                .padding(16.dp),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                if (measuring) "MEASURING SPEED" else "START TEST",
                color = if (!measuring) Color.Black else SecondaryText,
                fontWeight = FontWeight.Bold,
            )
        }
    }
}

@Composable
private fun SpeedResultCard(
    label: String,
    value: String,
    color: Color,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(16.dp))
            .background(Card)
            .padding(horizontal = 14.dp, vertical = 13.dp),
    ) {
        Text(label, color = SecondaryText, fontSize = 9.sp, letterSpacing = 1.1.sp)
        Spacer(Modifier.height(5.dp))
        Text(value, color = color, fontSize = 16.sp, fontWeight = FontWeight.Bold)
    }
}

@Composable
private fun CellularStatusPage(
    status: CellularStatus,
    error: String?,
    permissionGranted: Boolean,
    onRequestPermission: () -> Unit,
) {
    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Text("CELLULAR STATUS", color = Cyan, fontSize = 19.sp, fontWeight = FontWeight.Bold)
        Text("REAL-TIME RADIO AND NETWORK TELEMETRY", color = SecondaryText, fontSize = 9.sp, letterSpacing = 0.9.sp)
        if (!permissionGranted) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(20.dp))
                    .background(Cyan)
                    .clickable(onClick = onRequestPermission)
                    .padding(16.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text("ALLOW SIGNAL ACCESS", color = Color.Black, fontWeight = FontWeight.Bold)
            }
        } else {
            StatusLine("SIM / carrier", status.carrier)
            StatusLine("Network", status.networkType)
            StatusLine("Signal", status.signalDbm?.let { "$it dBm" } ?: "Unavailable")
            StatusLine("Signal quality", status.signalDbm?.let { dbm ->
                when {
                    dbm >= -85 -> "Excellent"
                    dbm >= -100 -> "Good"
                    dbm >= -115 -> "Weak"
                    else -> "Very weak"
                }
            } ?: "Unavailable")
            StatusLine("Connection", status.connection)
            if (error != null) Text(error, color = Color(0xFFFF7777))
        }
    }
}

@Composable
private fun ConnectionLogsPage(
    entries: List<String>,
    networkStatus: String,
    stage: EngineStage,
    onRefresh: () -> Unit,
    onClear: () -> Unit,
    onExit: () -> Unit,
) {
    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
            ) {
            Column {
                Text("CONNECTION LOGS", color = Cyan, fontSize = 19.sp, fontWeight = FontWeight.Bold)
                Text("LIVE EVENT STREAM · ANTI-SPAM", color = SecondaryText, fontSize = 9.sp, letterSpacing = 0.8.sp)
            }
            Box(
                modifier = Modifier
                    .clip(CircleShape)
                    .background(logStatusColor(stage).copy(alpha = 0.16f))
                    .padding(horizontal = 10.dp, vertical = 6.dp),
            ) {
                Text(logStatusLabel(stage), color = logStatusColor(stage), fontSize = 10.sp, fontWeight = FontWeight.Bold, letterSpacing = 0.8.sp)
            }
        }
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(20.dp))
                .background(Card)
                .border(1.dp, logStatusColor(stage).copy(alpha = 0.45f), RoundedCornerShape(20.dp))
                .padding(16.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                modifier = Modifier
                    .size(13.dp)
                    .clip(CircleShape)
                    .background(logStatusColor(stage)),
            )
            Spacer(Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Text(
                    when (stage) {
                        EngineStage.STARTING -> "VPN connecting"
                        EngineStage.FORWARDING -> "VPN connected"
                        EngineStage.ERROR -> "Connection needs attention"
                        EngineStage.STOPPED -> "VPN disconnected"
                    },
                    color = PrimaryText,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.SemiBold,
                )
                Text(networkStatus, color = SecondaryText, fontSize = 12.sp)
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            LogActionButton("REFRESH", onRefresh, Modifier.weight(1f), Cyan)
            LogActionButton("CLEAR", onClear, Modifier.weight(1f), Color(0xFFF2C811))
            LogActionButton("EXIT", onExit, Modifier.weight(1f), Color(0xFFFF7777))
        }
        if (entries.isEmpty()) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(18.dp))
                    .background(Card)
                    .padding(vertical = 24.dp, horizontal = 16.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Text("✓", color = Color(0xFF59D6AA), fontSize = 27.sp, fontWeight = FontWeight.Bold)
                Text("No connection events yet", color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
            }
        } else {
            entries.forEach { entry ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(15.dp))
                        .background(Card)
                        .padding(horizontal = 13.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.Top,
                ) {
                    Box(
                        modifier = Modifier
                            .padding(top = 4.dp)
                            .size(7.dp)
                            .clip(CircleShape)
                            .background(Cyan),
                    )
                    Spacer(Modifier.width(10.dp))
                    Text(entry, color = Color.White, fontSize = 12.sp, lineHeight = 17.sp)
                }
            }
        }
    }
}

@Composable
private fun LogActionButton(
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    accent: Color = Cyan,
) {
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(14.dp))
            .background(accent.copy(alpha = 0.13f))
            .border(1.dp, accent.copy(alpha = 0.55f), RoundedCornerShape(14.dp))
            .clickable(onClick = onClick)
            .padding(vertical = 12.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(label, color = accent, fontSize = 11.sp, fontWeight = FontWeight.Bold, letterSpacing = 0.5.sp)
    }
}

private fun logStatusLabel(stage: EngineStage): String = when (stage) {
    EngineStage.STARTING -> "STARTING"
    EngineStage.FORWARDING -> "CONNECTED"
    EngineStage.ERROR -> "ERROR"
    EngineStage.STOPPED -> "OFFLINE"
}

private fun logStatusColor(stage: EngineStage): Color = when (stage) {
    EngineStage.STARTING -> Color(0xFFF2C811)
    EngineStage.FORWARDING -> Color(0xFF59D6AA)
    EngineStage.ERROR -> Color(0xFFFF7777)
    EngineStage.STOPPED -> SecondaryText
}

@Composable
private fun StatusLine(label: String, value: String) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(Card)
            .padding(14.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Text(label, color = SecondaryText)
        Text(value, color = Color.White, fontWeight = FontWeight.SemiBold)
    }
}

@Composable
private fun UsagePage(
        usageRows: List<AppTrafficUsage>,
        totalBytes: Long,
        maxAppBytes: Long,
    exportMessage: String?,
    appsByPackage: Map<String, InstalledApp>,
    networkStatus: String,
) {
        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Text(
                "APP DATA USAGE",
                color = Cyan,
                fontSize = 19.sp,
                fontWeight = FontWeight.Bold,
            )
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(18.dp))
                    .background(Card)
                    .padding(16.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Column {
                    Text("RECORDED SESSION", color = SecondaryText, fontSize = 10.sp, letterSpacing = 1.sp)
                    Text(formatBytes(totalBytes), color = PrimaryText, fontSize = 22.sp, fontWeight = FontWeight.Bold)
                }
                Column(horizontalAlignment = Alignment.End) {
                    Text("APPS", color = SecondaryText, fontSize = 10.sp, letterSpacing = 1.sp)
                    Text("${usageRows.size}", color = PrimaryText, fontSize = 22.sp, fontWeight = FontWeight.Bold)
                }
            }
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(14.dp))
                    .background(Field)
                    .padding(horizontal = 14.dp, vertical = 10.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text("ACTIVE CONNECTION", color = SecondaryText, fontSize = 10.sp, letterSpacing = 1.sp)
                Text(networkStatus, color = Cyan, fontSize = 12.sp, fontWeight = FontWeight.Bold)
            }
            if (usageRows.isEmpty()) {
                Text(
                    "NO DATA",
                    color = SecondaryText,
                    modifier = Modifier.padding(vertical = 18.dp),
                )
            } else {
                usageRows.forEachIndexed { index, usage ->
                    UsageAppRow(
                        usage = usage,
                        app = appsByPackage[usage.packageName],
                        maxAppBytes = maxAppBytes,
                        chartMode = false,
                        color = usagePalette[index % usagePalette.size],
                    )
                }
            }
            if (exportMessage != null) {
                Text(exportMessage, color = SecondaryText, fontSize = 12.sp)
            }
        }
    }

@Composable
private fun UsageAppRow(
        usage: AppTrafficUsage,
        app: InstalledApp?,
        maxAppBytes: Long,
        chartMode: Boolean,
        color: Color,
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(18.dp))
                .background(Card)
                .padding(14.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (!chartMode) {
                if (app?.icon != null) {
                    Image(
                        bitmap = app.icon.asImageBitmap(),
                        contentDescription = null,
                        modifier = Modifier.size(44.dp).clip(RoundedCornerShape(10.dp)),
                        contentScale = ContentScale.Crop,
                    )
                } else {
                    Box(
                        modifier = Modifier.size(44.dp).clip(RoundedCornerShape(10.dp)).background(Field),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(usage.appLabel.take(1).uppercase(), color = Cyan, fontWeight = FontWeight.Bold)
                    }
                }
                Spacer(Modifier.width(12.dp))
            }
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(5.dp)) {
                Text(
                    usage.appLabel,
                    color = PrimaryText,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                )
                if (chartMode) {
                    androidx.compose.material3.LinearProgressIndicator(
                        progress = {
                            if (maxAppBytes == 0L) 0f else (usage.totalBytes.toFloat() / maxAppBytes).coerceIn(0f, 1f)
                        },
                        modifier = Modifier.fillMaxWidth().height(8.dp).clip(CircleShape),
                        color = color,
                        trackColor = Field,
                    )
                    Text(
                        "Total ${formatBytes(usage.totalBytes)}",
                        color = color,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold,
                    )
                } else {
                    Text(
                        "↓ ${formatBytes(usage.downloadBytes)}   ↑ ${formatBytes(usage.uploadBytes)}",
                        color = Cyan,
                        fontSize = 12.sp,
                    )
                    androidx.compose.material3.LinearProgressIndicator(
                        progress = {
                            if (maxAppBytes == 0L) 0f else (usage.totalBytes.toFloat() / maxAppBytes).coerceIn(0f, 1f)
                        },
                        modifier = Modifier.fillMaxWidth().height(4.dp).clip(CircleShape),
                        color = color,
                        trackColor = Field,
                    )
                }
            }
            if (!chartMode) {
                Spacer(Modifier.width(10.dp))
                Column(horizontalAlignment = Alignment.End) {
                    Text(formatBytes(usage.downloadBytes), color = Cyan, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                    Text(formatBytes(usage.uploadBytes), color = Color(0xFF59D6AA), fontSize = 12.sp)
                }
            }
        }
    }

private val usagePalette = listOf(
    Color(0xFF22C978),
    Color(0xFFF2C811),
    Color(0xFFE64E43),
    Color(0xFF3298D4),
    Color(0xFF496A9C),
    Color(0xFF8A9B70),
    Color(0xFFCE967C),
    Color(0xFFBA7E82),
)

private data class CellularStatus(
    val carrier: String,
    val networkType: String,
    val signalDbm: Int?,
    val connection: String,
    val error: String? = null,
)

private fun readNetworkStatus(context: Context): String {
    val connectivity = context.getSystemService(ConnectivityManager::class.java)
    val activeTransports = connectivity.allNetworks
        .mapNotNull(connectivity::getNetworkCapabilities)
        .filter { it.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) }
        .flatMap { capabilities ->
            buildList {
                if (capabilities.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR)) add("Mobile data active")
                if (capabilities.hasTransport(NetworkCapabilities.TRANSPORT_WIFI)) add("Wi-Fi active")
            }
        }
        .distinct()
    return activeTransports.takeIf { it.isNotEmpty() }?.joinToString(" · ")
        ?: "No active Wi-Fi/mobile data network"
}

private fun readCellularStatus(context: Context): CellularStatus {
    val cellularPermissionGranted =
        ContextCompat.checkSelfPermission(context, Manifest.permission.READ_PHONE_STATE) ==
            PackageManager.PERMISSION_GRANTED &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION) ==
            PackageManager.PERMISSION_GRANTED
    val connection = readNetworkStatus(context)
    val wifiActive = connection.contains("Wi-Fi")
    if (!cellularPermissionGranted && !wifiActive) {
        return CellularStatus(
            carrier = "Permission required",
            networkType = "Unavailable",
            signalDbm = null,
            connection = connection,
        )
    }

    return try {
        val telephony = if (cellularPermissionGranted) {
            context.getSystemService(TelephonyManager::class.java)
        } else {
            null
        }
        val cellularSignal = telephony?.allCellInfo
            ?.mapNotNull { cell -> cell.cellSignalStrength.dbm.takeIf { it != Int.MAX_VALUE } }
            ?.maxOrNull()
        val fallbackCellularSignal = telephony?.signalStrength?.cellSignalStrengths
            ?.mapNotNull { signal -> signal.dbm.takeIf { it != Int.MAX_VALUE } }
            ?.maxOrNull()
        val wifiSignal = if (wifiActive) {
            context.applicationContext.getSystemService(WifiManager::class.java)
                ?.connectionInfo
                ?.rssi
                ?.takeIf { it != Int.MAX_VALUE && it != -127 }
        } else {
            null
        }
        val signal = cellularSignal ?: fallbackCellularSignal ?: wifiSignal
        val carrier = telephony?.simOperatorName.orEmpty()
            .ifBlank { telephony?.networkOperatorName.orEmpty() }
            .ifBlank { if (wifiActive) "Wi-Fi" else "SIM name unavailable" }
        val networkType = if (wifiActive && (telephony == null || telephony.dataNetworkType == TelephonyManager.NETWORK_TYPE_UNKNOWN)) {
            "Wi-Fi"
        } else when (telephony?.dataNetworkType ?: TelephonyManager.NETWORK_TYPE_UNKNOWN) {
            TelephonyManager.NETWORK_TYPE_NR -> "5G NR"
            TelephonyManager.NETWORK_TYPE_LTE -> "4G LTE"
            TelephonyManager.NETWORK_TYPE_HSPAP,
            TelephonyManager.NETWORK_TYPE_HSPA,
            TelephonyManager.NETWORK_TYPE_HSDPA,
            TelephonyManager.NETWORK_TYPE_HSUPA,
            TelephonyManager.NETWORK_TYPE_UMTS -> "3G"
            TelephonyManager.NETWORK_TYPE_GPRS,
            TelephonyManager.NETWORK_TYPE_EDGE,
            TelephonyManager.NETWORK_TYPE_GSM -> "2G"
            TelephonyManager.NETWORK_TYPE_UNKNOWN -> "Unknown"
            else -> "Mobile network"
        }
        CellularStatus(
            carrier = carrier,
            networkType = networkType,
            signalDbm = signal,
            connection = connection,
        )
    } catch (failure: SecurityException) {
        CellularStatus(
            carrier = "Unavailable",
            networkType = "Unavailable",
            signalDbm = null,
            connection = connection,
            error = "Android denied SIM or signal access. Check app permissions and try again.",
        )
    }
}

private fun formatBytes(bytes: Long): String = when {
    bytes >= 1_000_000_000L -> String.format(Locale.US, "%.2f GB", bytes / 1_000_000_000.0)
    bytes >= 1_000_000L -> String.format(Locale.US, "%.2f MB", bytes / 1_000_000.0)
    bytes >= 1_000L -> String.format(Locale.US, "%.2f KB", bytes / 1_000.0)
    else -> "$bytes B"
}

private fun usageCsv(rows: List<AppTrafficUsage>): String = buildString {
    appendLine("App,Package,Download bytes,Upload bytes,Total bytes")
    rows.forEach { row ->
        val escapedLabel = row.appLabel.replace("\"", "\"\"")
        val escapedPackage = row.packageName.replace("\"", "\"\"")
        appendLine(
            "\"$escapedLabel\",\"$escapedPackage\",${row.downloadBytes},${row.uploadBytes},${row.totalBytes}",
        )
    }
}

@Composable
private fun CurrentRate(label: String, bytesPerSecond: Long, color: Color) {
    Column {
        Text(label, color = SecondaryText, fontSize = 9.sp, letterSpacing = 1.2.sp)
        Spacer(Modifier.height(4.dp))
        Text(
            if (VpnServiceController.runtime.value.stage == EngineStage.FORWARDING) {
                formatBitsPerSecond(bytesPerSecond)
            } else {
                "— Mb/s"
            },
            color = color,
            fontSize = 17.sp,
            fontWeight = FontWeight.Bold,
        )
    }
}

@Composable
private fun SpeedLimits(
    download: String,
    upload: String,
    downloadUnit: String,
    uploadUnit: String,
    enabled: Boolean,
    onDownloadChange: (String) -> Unit,
    onUploadChange: (String) -> Unit,
    onDownloadUnitChange: (String) -> Unit,
    onUploadUnitChange: (String) -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .shadow(10.dp, RoundedCornerShape(22.dp))
            .clip(RoundedCornerShape(22.dp))
            .background(Brush.linearGradient(listOf(Color(0xFF35464B), Color(0xFF20282C))))
            .border(1.dp, Color(0xFF4E6970), RoundedCornerShape(22.dp))
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        SpeedInput(
            label = "Download",
            value = download,
            unit = downloadUnit,
            direction = "↓",
            accent = Cyan,
            enabled = enabled,
            onValueChange = onDownloadChange,
            onUnitChange = onDownloadUnitChange,
        )
        SpeedInput(
            label = "Upload",
            value = upload,
            unit = uploadUnit,
            direction = "↑",
            accent = Color(0xFF59D6AA),
            enabled = enabled,
            onValueChange = onUploadChange,
            onUnitChange = onUploadUnitChange,
        )
    }
}

@Composable
private fun SlowConnectionPreset(onApply: () -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(17.dp))
            .background(Brush.horizontalGradient(listOf(Color(0xFF283337), Color(0xFF172226))))
            .border(1.dp, Color(0xFFFFA64D), RoundedCornerShape(17.dp))
            .clickable(onClick = onApply).padding(horizontal = 15.dp, vertical = 13.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
            Text("SLOW CONNECTION", color = Color(0xFFFFB45F), fontSize = 12.sp, fontWeight = FontWeight.Black, letterSpacing = 0.7.sp)
            Text("128 Kb/s", color = Color.White, fontSize = 16.sp, fontWeight = FontWeight.Bold)
        }
        Text("USE PRESET  ›", color = Color(0xFFFFB45F), fontSize = 10.sp, fontWeight = FontWeight.Black)
    }
}

@Composable
private fun SpeedInput(
    label: String,
    value: String,
    unit: String,
    direction: String,
    accent: Color,
    enabled: Boolean,
    onValueChange: (String) -> Unit,
    onUnitChange: (String) -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(15.dp))
            .shadow(5.dp, RoundedCornerShape(15.dp))
            .background(Field)
            .padding(horizontal = 10.dp, vertical = 5.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(direction, color = accent, fontSize = 23.sp, fontWeight = FontWeight.Bold)
        Spacer(Modifier.width(8.dp))
        OutlinedTextField(
            value = value,
            onValueChange = { text ->
                onValueChange(text.filter { it.isDigit() || it == '.' })
            },
            modifier = Modifier.weight(1f),
            enabled = enabled,
            label = { Text(label) },
            singleLine = true,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
            shape = RoundedCornerShape(12.dp),
        )
        Spacer(Modifier.width(8.dp))
        UnitSelector(unit, enabled, onUnitChange)
    }
}

@Composable
private fun UnitSelector(
    unit: String,
    enabled: Boolean,
    onUnitChange: (String) -> Unit,
) {
    var expanded by remember { mutableStateOf(false) }
    Box {
        Row(
            modifier = Modifier
                .clip(RoundedCornerShape(10.dp))
                .background(if (enabled) Color(0xFF1D2729) else Color(0xFF333333))
                .clickable(enabled = enabled) { expanded = true }
                .padding(horizontal = 10.dp, vertical = 11.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(unit, color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
            Spacer(Modifier.width(6.dp))
            Text("⌄", color = SecondaryText, fontSize = 12.sp)
        }
        DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
            listOf("Mb/s", "Kb/s").forEach { option ->
                DropdownMenuItem(
                    text = { Text(option) },
                    onClick = {
                        onUnitChange(option)
                        expanded = false
                    },
                )
            }
        }
    }
}

@Composable
private fun AppRow(
    app: InstalledApp,
    selected: Boolean,
    enabled: Boolean,
    download: String,
    downloadUnit: String,
    upload: String,
    uploadUnit: String,
    onSelectedChange: (Boolean) -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(17.dp))
            .background(Card)
            .clickable(enabled = enabled) { onSelectedChange(!selected) }
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (app.icon != null) {
            Image(
                bitmap = app.icon.asImageBitmap(),
                contentDescription = null,
                modifier = Modifier
                    .size(44.dp)
                    .clip(RoundedCornerShape(10.dp)),
                contentScale = ContentScale.Crop,
            )
        } else {
            Box(
                modifier = Modifier
                    .size(44.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(Color(0xFF344A52)),
                contentAlignment = Alignment.Center,
            ) {
                Text(app.label.take(1).uppercase(), color = Cyan, fontWeight = FontWeight.Bold)
            }
        }
        Spacer(Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                app.label,
                color = Color.White,
                fontSize = 14.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
            )
            Text(
                if (selected) {
                    "↓ $download $downloadUnit  ↑ $upload $uploadUnit per app"
                } else {
                    "Not limited"
                },
                color = if (selected) Cyan else SecondaryText,
                fontSize = 10.sp,
                maxLines = 1,
            )
        }
        Switch(
            checked = selected,
            onCheckedChange = onSelectedChange,
            enabled = enabled,
            colors = SwitchDefaults.colors(checkedThumbColor = Color.White, checkedTrackColor = Cyan),
        )
    }
}

private fun formatBitsPerSecond(bytesPerSecond: Long): String {
    val bitsPerSecond = bytesPerSecond.coerceAtLeast(0L) * 8.0
    return when {
        bitsPerSecond >= 1_000_000.0 ->
            String.format(Locale.US, "%.2f Mb/s", bitsPerSecond / 1_000_000.0)
        bitsPerSecond >= 1_000.0 ->
            String.format(Locale.US, "%.0f Kb/s", bitsPerSecond / 1_000.0)
        else -> String.format(Locale.US, "%.0f b/s", bitsPerSecond)
    }
}

private fun formatMegabitsPerSecond(megabitsPerSecond: Double): String =
    String.format(Locale.US, "%.1f Mbps", megabitsPerSecond)

private fun formatLiveSpeedReadout(megabitsPerSecond: Double): Pair<String, String> =
    if (megabitsPerSecond >= 1.0) {
        String.format(Locale.US, "%.1f", megabitsPerSecond) to "Mbps"
    } else {
        val kilobitsPerSecond = megabitsPerSecond * 1_000.0
        String.format(Locale.US, if (kilobitsPerSecond < 10.0) "%.1f" else "%.0f", kilobitsPerSecond) to "Kbps"
    }

private suspend fun measureDownloadMbps(onProgress: suspend (Double) -> Unit): Double? =
    withContext(Dispatchers.IO) {
        val cacheBust = System.nanoTime()
        val connection = (URL("https://speed.cloudflare.com/__down?bytes=25000000&cacheBust=$cacheBust").openConnection() as HttpURLConnection)
        try {
            connection.connectTimeout = 6_000
            connection.readTimeout = 4_000
            connection.useCaches = false
            connection.setRequestProperty("Cache-Control", "no-cache")
            connection.setRequestProperty("Accept-Encoding", "identity")
            val startedAt = System.nanoTime()
            var lastUpdateAt = startedAt
            var bytes = 0L
            val buffer = ByteArray(32 * 1024)
            connection.inputStream.use { input ->
                while (System.nanoTime() - startedAt < 8_000_000_000L) {
                    val count = input.read(buffer)
                    if (count < 0) break
                    bytes += count
                    val now = System.nanoTime()
                    if (now - lastUpdateAt >= 100_000_000L) {
                        val seconds = (now - startedAt) / 1_000_000_000.0
                        if (seconds > 0.0) onProgress(bytes * 8.0 / seconds / 1_000_000.0)
                        lastUpdateAt = now
                    }
                }
            }
            val seconds = (System.nanoTime() - startedAt) / 1_000_000_000.0
            val result = (bytes * 8.0 / seconds / 1_000_000.0)
                .takeIf { bytes >= 128 * 1024L && seconds > 0.0 }
            if (result != null) onProgress(result)
            result
        } catch (_: IOException) {
            null
        } finally {
            connection.disconnect()
        }
    }

private suspend fun measureUploadMbps(onProgress: suspend (Double) -> Unit): Double? =
    withContext(Dispatchers.IO) {
        val payload = ByteArray(5_000_000)
        val cacheBust = System.nanoTime()
        val connection = (URL("https://speed.cloudflare.com/__up?cacheBust=$cacheBust").openConnection() as HttpURLConnection)
        try {
            connection.connectTimeout = 6_000
            connection.readTimeout = 5_000
            connection.doOutput = true
            connection.requestMethod = "POST"
            connection.useCaches = false
            connection.setFixedLengthStreamingMode(payload.size)
            val startedAt = System.nanoTime()
            var lastUpdateAt = startedAt
            var sentBytes = 0
            connection.outputStream.use { output ->
                while (sentBytes < payload.size) {
                    val count = minOf(32 * 1024, payload.size - sentBytes)
                    output.write(payload, sentBytes, count)
                    sentBytes += count
                    val now = System.nanoTime()
                    if (now - lastUpdateAt >= 100_000_000L) {
                        val seconds = (now - startedAt) / 1_000_000_000.0
                        if (seconds > 0.0) onProgress(sentBytes * 8.0 / seconds / 1_000_000.0)
                        lastUpdateAt = now
                    }
                }
                output.flush()
            }
            val transferSeconds = (System.nanoTime() - startedAt) / 1_000_000_000.0
            val result = (sentBytes * 8.0 / transferSeconds / 1_000_000.0)
                .takeIf { sentBytes > 0 && transferSeconds > 0.0 }
            if (result != null) onProgress(result)
            result.takeIf { connection.responseCode in 200..299 }
        } catch (_: IOException) {
            null
        } finally {
            connection.disconnect()
        }
    }

/**
 * Measures connection latency to Cloudflare's public endpoint. Android apps cannot
 * reliably send raw ICMP from every network, so this uses a short TCP connect and
 * presents the result as the app's practical ping/latency reading.
 */
private fun measurePingMs(): Long? {
    val samples = buildList {
        repeat(3) {
            val startedAt = System.nanoTime()
            try {
                Socket().use { socket ->
                    socket.connect(InetSocketAddress("1.1.1.1", 443), 1_500)
                }
                add((System.nanoTime() - startedAt) / 1_000_000L)
            } catch (_: IOException) {
                // A blocked TCP probe should not crash the speed test; try the next sample.
            }
        }
    }
    return samples.takeIf { it.isNotEmpty() }?.average()?.toLong()
}

private fun measureGooglePingBytes(): String = try {
    val startedAt = System.nanoTime()
    val connection = (URL("https://www.google.com/robots.txt?monolabs=${System.nanoTime()}").openConnection() as HttpURLConnection).apply {
        connectTimeout = 4_000
        readTimeout = 4_000
        requestMethod = "GET"
        useCaches = false
    }
    val bytes = try {
        check(connection.responseCode in 200..299) { "HTTP ${connection.responseCode}" }
        connection.inputStream.use { input ->
            val buffer = ByteArray(DEFAULT_BUFFER_SIZE)
            var total = 0L
            while (true) {
                val count = input.read(buffer)
                if (count < 0) break
                total += count
            }
            total
        }
    } finally {
        connection.disconnect()
    }
    val elapsedMs = (System.nanoTime() - startedAt) / 1_000_000L
    "Google ping · ${elapsedMs} ms · $bytes bytes received"
} catch (failure: Exception) {
    "Google ping unavailable · ${failure.localizedMessage ?: "network error"}"
}
