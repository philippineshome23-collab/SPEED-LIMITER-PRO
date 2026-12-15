package com.monolabs.speedlimiter

import android.net.VpnService
import android.os.Bundle
import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.net.wifi.WifiManager
import android.os.Build
import android.telephony.TelephonyManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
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
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import com.alphynia.pakomo.core.model.EngineStage
import com.alphynia.pakomo.core.model.InstalledApp
import com.alphynia.pakomo.core.model.NetworkRule
import com.alphynia.pakomo.core.model.TargetScope
import com.alphynia.pakomo.data.InstalledAppCatalog
import com.alphynia.pakomo.data.PakomoPreferences
import com.alphynia.pakomo.forwarding.FlowLog
import com.alphynia.pakomo.vpn.VpnServiceController
import com.google.android.gms.ads.AdError
import com.google.android.gms.ads.AdRequest
import com.google.android.gms.ads.FullScreenContentCallback
import com.google.android.gms.ads.LoadAdError
import com.google.android.gms.ads.MobileAds
import com.google.android.gms.ads.rewarded.RewardedAd
import com.google.android.gms.ads.rewarded.RewardedAdLoadCallback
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

private object MonoLabsUi {
    var darkMode by mutableStateOf(true)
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
    USAGE_CHART,
    SPEED_TEST,
    CELLULAR_STATUS,
    REGIONAL_LATENCY_DASHBOARD,
    LOGS,
}

private const val GOOGLE_TEST_REWARDED_AD_UNIT_ID = "ca-app-pub-3940256099942544/5224354917"

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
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
                    MonoLabsScreen(this)
                }
            }
        }
    }
}

@Composable
private fun MonoLabsScreen(activity: ComponentActivity) {
    val context = LocalContext.current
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
    var selectedPackages by remember {
        mutableStateOf(preferences.readSelectedPackages().toSet())
    }
    var query by remember { mutableStateOf("") }
    var showAllApps by remember { mutableStateOf(false) }
    val limitPreferences = remember {
        context.getSharedPreferences("monolabs_limits", android.content.Context.MODE_PRIVATE)
    }
    val rewardPreferences = remember {
        context.getSharedPreferences("monolabs_rewarded_unlock", Context.MODE_PRIVATE)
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
    var page by remember { mutableStateOf(MonoLabsPage.HOME) }
    var darkMode by remember { mutableStateOf(uiPreferences.getBoolean("dark_mode", true)) }
    var limitsDirty by remember { mutableStateOf(false) }
    var pendingConfigId by remember { mutableStateOf<Long?>(null) }
    var exportMessage by remember { mutableStateOf<String?>(null) }
    val connectionLogs = remember { mutableStateListOf<String>() }
    var networkStatus by remember { mutableStateOf(readNetworkStatus(context)) }
    var speedTestRunning by remember { mutableStateOf(false) }
    var speedTestPhase by remember { mutableStateOf("READY") }
    var speedTestResult by remember { mutableStateOf<String?>(null) }
    var speedTestPingMs by remember { mutableStateOf<Long?>(null) }
    var speedTestDownload by remember { mutableStateOf<String?>(null) }
    var speedTestUpload by remember { mutableStateOf<String?>(null) }
    var speedTestLiveMbps by remember { mutableStateOf<Double?>(null) }
    var regionalLatencyResults by remember { mutableStateOf(emptyMap<String, RegionalLatencyResult>()) }
    var regionalLatencyRefreshing by remember { mutableStateOf(false) }
    var regionalLatencyLastUpdatedMs by remember { mutableStateOf<Long?>(null) }
    var regionalLatencyRefreshToken by remember { mutableStateOf(0) }
    var selectedLatencyTargetId by remember {
        mutableStateOf(uiPreferences.getString("selected_latency_target_id", "sg") ?: "sg")
    }
    var showAllLatencyTargets by remember { mutableStateOf(false) }
    var bonusTargetsExpireAtMs by remember {
        mutableStateOf(rewardPreferences.getLong("bonus_targets_expire_at_ms", 0L))
    }
    var bonusTimeLeftSeconds by remember { mutableStateOf(0L) }
    var rewardedAdsCompleted by remember {
        mutableStateOf(rewardPreferences.getInt("rewarded_ads_completed", 0))
    }
    var adCooldownUntilMs by remember {
        mutableStateOf(rewardPreferences.getLong("next_rewarded_ad_at_ms", 0L))
    }
    var adCooldownLeftSeconds by remember { mutableStateOf(0L) }
    var rewardedAd by remember { mutableStateOf<RewardedAd?>(null) }
    var rewardedAdLoading by remember { mutableStateOf(true) }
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
    val unlimitedProAccess = rewardAccessIsUnlimited(rewardedAdsCompleted)
    val bonusTargetsUnlocked = bonusTimeLeftSeconds > 0L || unlimitedProAccess
    val bonusTargetsAvailable = bonusTargetsUnlocked && rewardedAdsCompleted >= 5
    val vipTargetsUnlocked = bonusTargetsUnlocked && rewardedAdsCompleted >= 15
    val proTargetsUnlocked = bonusTargetsUnlocked && rewardedAdsCompleted >= 30
    val availableRegionalTargets = remember(bonusTargetsUnlocked, rewardedAdsCompleted) {
        REGIONAL_LATENCY_TARGETS.filter { target ->
            when {
                target.id in BONUS_LATENCY_TARGET_IDS -> bonusTargetsAvailable
                target.id in VIP_LATENCY_TARGET_IDS -> vipTargetsUnlocked
                target.id in PRO_LATENCY_TARGET_IDS -> proTargetsUnlocked
                else -> true
            }
        }
    }
    val appLabels = remember(apps) { apps.associate { it.packageName to it.label } }
    val usageRows = remember(usageTotals, appLabels) { summarizeAppTraffic(usageTotals, appLabels) }
    val usageTotalBytes = usageRows.sumOf(AppTrafficUsage::totalBytes)
    val maxAppUsage = usageRows.maxOfOrNull(AppTrafficUsage::totalBytes) ?: 0L
    val rewardProgress = rewardAdTierProgress(rewardedAdsCompleted)

    fun addLog(message: String) {
        val timestamp = java.text.SimpleDateFormat("HH:mm:ss", Locale.getDefault())
            .format(java.util.Date())
        connectionLogs.add(0, "$timestamp  $message")
        while (connectionLogs.size > 200) connectionLogs.removeAt(connectionLogs.lastIndex)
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

    fun clearAppData() {
        VpnServiceController.stop(context)
        preferences.writeSelectedPackages(emptySet())
        limitPreferences.edit().clear().apply()
        uiPreferences.edit().clear().apply()
        rewardPreferences.edit().clear().apply()
        bonusTargetsExpireAtMs = 0L
        bonusTimeLeftSeconds = 0L
        rewardedAdsCompleted = 0
        adCooldownUntilMs = 0L
        adCooldownLeftSeconds = 0L
        selectedLatencyTargetId = "sg"
        connectionLogs.clear()
        selectedPackages = emptySet()
        apps = apps.map { it.copy(isSelected = false) }
        download = "5"
        upload = "5"
        downloadUnit = "Mb/s"
        uploadUnit = "Mb/s"
        darkMode = true
        page = MonoLabsPage.HOME
        error = null
        exportMessage = null
    }

    fun loadRewardedAd() {
        if (unlimitedProAccess || rewardedAd != null || rewardedAdLoading) return
        rewardedAdLoading = true
        RewardedAd.load(
            activity,
            GOOGLE_TEST_REWARDED_AD_UNIT_ID,
            AdRequest.Builder().build(),
            object : RewardedAdLoadCallback() {
                override fun onAdLoaded(ad: RewardedAd) {
                    rewardedAd = ad
                    rewardedAdLoading = false
                }

                override fun onAdFailedToLoad(error: LoadAdError) {
                    rewardedAd = null
                    rewardedAdLoading = false
                }
            },
        )
    }

    fun showRewardedAd() {
        val ad = rewardedAd
        if (ad == null) {
            loadRewardedAd()
            return
        }

        rewardedAd = null
        ad.fullScreenContentCallback = object : FullScreenContentCallback() {
            override fun onAdDismissedFullScreenContent() {
                adCooldownUntilMs = System.currentTimeMillis() + REWARDED_AD_COOLDOWN_MS
                rewardPreferences.edit().putLong("next_rewarded_ad_at_ms", adCooldownUntilMs).apply()
                loadRewardedAd()
            }

            override fun onAdFailedToShowFullScreenContent(adError: AdError) {
                loadRewardedAd()
            }
        }
        ad.show(activity) {
            rewardedAdsCompleted += 1
            rewardPreferences.edit().putInt("rewarded_ads_completed", rewardedAdsCompleted).apply()
            val progress = rewardAdTierProgress(rewardedAdsCompleted)
            addLog(
                if (rewardedAdsCompleted == 5) "BONUS 5/5"
                else "${progress.label} ${progress.completed}/${progress.required}",
            )
            if (rewardedAdsCompleted < 5) return@show
            if (rewardAccessIsUnlimited(rewardedAdsCompleted)) {
                bonusTargetsExpireAtMs = 0L
                bonusTimeLeftSeconds = 0L
                rewardPreferences.edit().remove("bonus_targets_expire_at_ms").apply()
                addLog("PRO 15/15 · UNLIMITED ACCESS")
                return@show
            }
            val now = System.currentTimeMillis()
            val newExpiry = maxOf(now, bonusTargetsExpireAtMs) + BONUS_TARGET_ACCESS_DURATION_MS
            rewardPreferences.edit().putLong("bonus_targets_expire_at_ms", newExpiry).apply()
            bonusTargetsExpireAtMs = newExpiry
        }
    }

    LaunchedEffect(Unit) {
        withContext(Dispatchers.IO) {
            suspendCancellableCoroutine { continuation ->
                MobileAds.initialize(activity.applicationContext) {
                    if (continuation.isActive) continuation.resume(Unit)
                }
            }
        }
        rewardedAdLoading = false
        loadRewardedAd()
    }

    LaunchedEffect(bonusTargetsExpireAtMs, rewardedAdsCompleted) {
        if (rewardAccessIsUnlimited(rewardedAdsCompleted)) {
            bonusTimeLeftSeconds = 0L
            rewardPreferences.edit().remove("bonus_targets_expire_at_ms").apply()
            if (bonusTargetsExpireAtMs != 0L) bonusTargetsExpireAtMs = 0L
            return@LaunchedEffect
        }
        if (bonusTargetsExpireAtMs <= 0L) {
            bonusTimeLeftSeconds = 0L
            return@LaunchedEffect
        }
        while (true) {
            val secondsLeft = bonusAccessSecondsRemaining(
                bonusTargetsExpireAtMs,
                System.currentTimeMillis(),
            )
            if (secondsLeft == 0L) {
                bonusTimeLeftSeconds = 0L
                rewardPreferences.edit().remove("bonus_targets_expire_at_ms").apply()
                bonusTargetsExpireAtMs = 0L
                break
            }
            bonusTimeLeftSeconds = secondsLeft
            delay(1_000L)
        }
    }

    LaunchedEffect(adCooldownUntilMs) {
        while (true) {
            val secondsLeft = bonusAccessSecondsRemaining(adCooldownUntilMs, System.currentTimeMillis())
            if (secondsLeft == 0L) {
                adCooldownLeftSeconds = 0L
                rewardPreferences.edit().remove("next_rewarded_ad_at_ms").apply()
                break
            }
            adCooldownLeftSeconds = secondsLeft
            delay(1_000L)
        }
    }

    LaunchedEffect(bonusTargetsUnlocked, rewardedAdsCompleted) {
        if (availableRegionalTargets.none { it.id == selectedLatencyTargetId }) {
            selectedLatencyTargetId = "sg"
        }
    }

    LaunchedEffect(Unit) {
        val result = withContext(Dispatchers.IO) {
            catalog.load(selectedPackages, emptyMap())
        }
        apps = result.apps
        selectedPackages = result.apps
            .filter(InstalledApp::isSelected)
            .mapTo(linkedSetOf(), InstalledApp::packageName)
        preferences.writeSelectedPackages(selectedPackages)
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

    LaunchedEffect(speedTestRunning) {
        if (!speedTestRunning) return@LaunchedEffect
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
        speedTestResult = if (speedTestDownload == null && speedTestUpload == null) {
            "Network test failed. Check your Wi-Fi or mobile data connection."
        } else {
            null
        }
        speedTestRunning = false
        speedTestPhase = if (speedTestResult == null) "DONE" else "FAILED"
    }

    fun startVpn() {
        val downloadKbps = speedLimitKbps(download, downloadUnit)
        val uploadKbps = speedLimitKbps(upload, uploadUnit)
        if (selectedPackages.isEmpty()) {
            error = "Pumili muna ng kahit isang app."
            addLog(error.orEmpty())
            return
        }
        if (downloadKbps == null || uploadKbps == null) {
            error = "Maglagay ng download at upload limit na higit sa zero."
            addLog(error.orEmpty())
            return
        }

        error = null
        limitsDirty = false
        networkStatus = readNetworkStatus(context)
        addLog("Connecting. $networkStatus")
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
        val selectedTarget = REGIONAL_LATENCY_TARGETS.firstOrNull { it.id == selectedLatencyTargetId }
        if (selectedTarget != null) {
            val city = if (selectedTarget.city.equals(selectedTarget.country, ignoreCase = true)) {
                selectedTarget.country
            } else {
                "${selectedTarget.city}, ${selectedTarget.country}"
            }
            uiPreferences.edit()
                .putString("selected_latency_target_id", selectedTarget.id)
                .putString("notification_location_label", "${selectedTarget.flag} $city")
                .apply()
        }
        VpnServiceController.start(
            context = context,
            scope = TargetScope.APPLICATIONS,
            selectedPackages = selectedPackages.toList(),
            targetDomains = emptyList(),
            domainsByPackage = emptyMap(),
            rule = rule,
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
        pendingConfigId = VpnServiceController.update(
            context = context,
            scope = TargetScope.APPLICATIONS,
            selectedPackages = selectedPackages.toList(),
            targetDomains = emptyList(),
            domainsByPackage = emptyMap(),
            rule = rule,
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
            error = "Kailangan ang VPN permission para malimitahan ang traffic."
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
            error = "Payagan ang MONOLABS notifications sa Android Settings para makita ang VPN status at live traffic rates."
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

    LaunchedEffect(page, regionalLatencyRefreshToken, bonusTargetsUnlocked) {
        if (page != MonoLabsPage.REGIONAL_LATENCY_DASHBOARD) return@LaunchedEffect
        regionalLatencyRefreshing = true
        try {
            regionalLatencyResults = measureRegionalLatencies(context, availableRegionalTargets)
            regionalLatencyLastUpdatedMs = System.currentTimeMillis()
        } finally {
            regionalLatencyRefreshing = false
        }
    }

    LaunchedEffect(page) {
        if (page != MonoLabsPage.REGIONAL_LATENCY_DASHBOARD) return@LaunchedEffect
        while (true) {
            delay(30_000)
            regionalLatencyRefreshToken += 1
        }
    }

    val filteredApps = remember(apps, query) {
        if (query.isBlank()) apps else apps.filter {
            it.label.contains(query.trim(), ignoreCase = true)
        }
    }
    val visibleApps = if (query.isBlank() && !showAllApps) filteredApps.take(5) else filteredApps
    val speedEditingEnabled = runtime.stage != EngineStage.STARTING

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    listOf(if (MonoLabsUi.darkMode) Color(0xFF15191C) else Color(0xFFE9EFF1), Screen, Screen)
                )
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
                running = runtime.stage == EngineStage.FORWARDING,
                uploadRate = runtime.stats.uploadBytesPerSecond,
                downloadRate = runtime.stats.downloadBytesPerSecond,
                onPageChange = { page = it },
                onExportCsv = { csvExporter.launch("monolabs-usage.csv") },
                onRefresh = ::refreshConnection,
                darkMode = darkMode,
                onToggleDarkMode = {
                    val enabled = !darkMode
                    darkMode = enabled
                    uiPreferences.edit().putBoolean("dark_mode", enabled).apply()
                },
                onClearAppData = ::clearAppData,
                onClearLogs = { connectionLogs.clear() },
            )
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
                RewardedUnlockCard(
                secondsLeft = bonusTimeLeftSeconds,
                tier = rewardProgress.label,
                tierCompleted = rewardProgress.completed,
                tierRequired = rewardProgress.required,
                unlimited = unlimitedProAccess,
                cooldownSeconds = adCooldownLeftSeconds,
                    adReady = rewardedAd != null,
                    adLoading = rewardedAdLoading,
                    onClick = {
                        if (adCooldownLeftSeconds > 0L) Unit
                        else if (rewardedAd != null) showRewardedAd() else loadRewardedAd()
                    },
                )
            }
            item {
                OutlinedTextField(
                    value = query,
                    onValueChange = {
                        query = it
                        showAllApps = false
                    },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true,
                    enabled = !running,
                    placeholder = { Text("Search installed apps", color = SecondaryText) },
                    shape = RoundedCornerShape(28.dp),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Text),
                )
            }
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text("Selected Apps", color = PrimaryText, fontSize = 17.sp, fontWeight = FontWeight.Bold)
                    Text("${selectedPackages.size} selected", color = SecondaryText, fontSize = 12.sp)
                }
            }
            if (visibleApps.isNotEmpty()) {
                items(visibleApps, key = InstalledApp::packageName) { app ->
                    AppRow(
                        app = app,
                        selected = app.packageName in selectedPackages,
                        enabled = !running,
                        download = download,
                        downloadUnit = downloadUnit,
                        upload = upload,
                        uploadUnit = uploadUnit,
                        onSelectedChange = { selected ->
                            val updated = selectedPackages.toMutableSet().apply {
                                if (selected) add(app.packageName) else remove(app.packageName)
                            }
                            selectedPackages = updated
                            preferences.writeSelectedPackages(updated)
                            apps = apps.map {
                                if (it.packageName == app.packageName) it.copy(isSelected = selected) else it
                            }
                        },
                    )
                }
            }
            if (query.isBlank() && filteredApps.size > 5) {
                item {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(24.dp))
                            .border(1.dp, Cyan, RoundedCornerShape(24.dp))
                            .clickable { showAllApps = !showAllApps }
                            .padding(vertical = 13.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            if (showAllApps) "Show fewer apps" else "Show all apps",
                            color = Cyan,
                            fontSize = 14.sp,
                            fontWeight = FontWeight.SemiBold,
                        )
                    }
                }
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
            MonoLabsPage.APP_USAGE, MonoLabsPage.USAGE_CHART -> item {
                UsagePage(
                    page = page,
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
                    measuring = speedTestRunning,
                    phase = speedTestPhase,
                    result = speedTestResult,
                    pingMs = speedTestPingMs,
                    download = speedTestDownload,
                    upload = speedTestUpload,
                    liveSpeedMbps = speedTestLiveMbps,
                    onStart = {
                        speedTestPhase = "STARTING"
                        speedTestResult = null
                        speedTestPingMs = null
                        speedTestDownload = null
                        speedTestUpload = null
                        speedTestLiveMbps = null
                        speedTestRunning = true
                    },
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
                RegionalLatencyDashboardPage(
                    results = regionalLatencyResults,
                    targets = REGIONAL_LATENCY_TARGETS,
                    unlockedTargetIds = availableRegionalTargets.mapTo(linkedSetOf()) { it.id },
                    showProTargets = rewardedAdsCompleted >= 15,
                    isRefreshing = regionalLatencyRefreshing,
                    lastUpdatedAtMs = regionalLatencyLastUpdatedMs,
                    selectedTargetId = selectedLatencyTargetId,
                    showAllTargets = showAllLatencyTargets,
                    darkMode = darkMode,
                    onRefresh = { regionalLatencyRefreshToken += 1 },
                    onToggleShowAll = { showAllLatencyTargets = !showAllLatencyTargets },
                    onLockedTargetClick = { page = MonoLabsPage.HOME },
                    onSelectTarget = {
                        selectedLatencyTargetId = it
                        val target = REGIONAL_LATENCY_TARGETS.firstOrNull { item -> item.id == it }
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
}

@Composable
private fun RewardedUnlockCard(
    secondsLeft: Long,
    tier: String,
    tierCompleted: Int,
    tierRequired: Int,
    unlimited: Boolean,
    cooldownSeconds: Long,
    adReady: Boolean,
    adLoading: Boolean,
    onClick: () -> Unit,
) {
    val active = secondsLeft > 0L && !unlimited
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .shadow(10.dp, RoundedCornerShape(22.dp))
            .clip(RoundedCornerShape(22.dp))
            .background(Brush.linearGradient(listOf(Color(0xFF173C42), Color(0xFF20282C))))
            .border(1.dp, Color(0xFF00C4D8).copy(alpha = 0.55f), RoundedCornerShape(22.dp))
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(9.dp),
    ) {
        Text(
            "LOCATION ACCESS",
            color = Cyan,
            fontSize = 11.sp,
            fontWeight = FontWeight.Black,
            letterSpacing = 0.8.sp,
        )
        if (unlimited) {
            Text(
                "UNLIMITED",
                color = PrimaryText,
                fontSize = 28.sp,
                fontWeight = FontWeight.Black,
                letterSpacing = 1.2.sp,
            )
        } else if (active) {
            Text(
                formatRewardAccessTime(secondsLeft),
                color = PrimaryText,
                fontSize = 28.sp,
                fontWeight = FontWeight.Black,
                letterSpacing = 1.2.sp,
            )
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(tier, color = PrimaryText, fontSize = 12.sp, fontWeight = FontWeight.Bold)
            Column(horizontalAlignment = Alignment.End) {
                Text("$tierCompleted/$tierRequired", color = Cyan, fontSize = 12.sp, fontWeight = FontWeight.Black)
                if (unlimited) {
                    Text("UNLIMITED", color = Cyan, fontSize = 9.sp, fontWeight = FontWeight.Black)
                }
            }
        }
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .shadow(5.dp, RoundedCornerShape(15.dp))
                .clip(RoundedCornerShape(15.dp))
                .background(
                    if (adLoading || cooldownSeconds > 0L) Brush.verticalGradient(listOf(Color(0xFF364247), Color(0xFF364247)))
                    else Brush.verticalGradient(listOf(Color(0xFF62F2FF), Color(0xFF00A9BC)))
                )
                .clickable(enabled = !unlimited && !adLoading && cooldownSeconds <= 0L, onClick = onClick)
                .padding(vertical = 13.dp),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                when {
                    unlimited -> "UNLIMITED ACCESS"
                    adLoading -> "LOADING VIDEO…"
                    cooldownSeconds > 0L -> "NEXT AD IN ${cooldownSeconds}s"
                    active && adReady -> "WATCH AD"
                    active -> "LOAD VIDEO"
                    adReady -> "WATCH AD"
                    else -> "RETRY AD"
                },
                color = if (adLoading) SecondaryText else Color.Black,
                fontSize = 11.sp,
                fontWeight = FontWeight.Black,
                letterSpacing = 0.5.sp,
            )
        }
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

@Composable
private fun Header(
    running: Boolean,
    uploadRate: Long,
    downloadRate: Long,
    onPageChange: (MonoLabsPage) -> Unit,
    onExportCsv: () -> Unit,
    onRefresh: () -> Unit,
    darkMode: Boolean,
    onToggleDarkMode: () -> Unit,
    onClearAppData: () -> Unit,
    onClearLogs: () -> Unit,
) {
    var menuExpanded by remember { mutableStateOf(false) }
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(
            modifier = Modifier
                .size(44.dp)
                .clip(RoundedCornerShape(13.dp))
                .background(Color(0xFF12313A)),
            contentAlignment = Alignment.Center,
        ) {
            Text("M", color = Cyan, fontSize = 24.sp, fontWeight = FontWeight.Black)
        }
        Spacer(Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text("MONOLABS", color = Cyan, fontSize = 23.sp, fontWeight = FontWeight.Bold)
            Text("Speed Limiter", color = SecondaryText, fontSize = 12.sp)
        }
        Box(
            modifier = Modifier
                .clip(CircleShape)
                .background(if (running) Color(0xFF15362C) else Color(0xFF303030))
                .padding(horizontal = 11.dp, vertical = 8.dp),
        ) {
            Text(
                if (running) "VPN ON" else "READY",
                color = if (running) Color(0xFF51E0A2) else SecondaryText,
                fontSize = 10.sp,
                fontWeight = FontWeight.Bold,
            )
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
            DropdownMenu(
                expanded = menuExpanded,
                onDismissRequest = { menuExpanded = false },
            ) {
                DropdownMenuItem(
                    text = { Text("MONOLABS Home") },
                    onClick = {
                        onPageChange(MonoLabsPage.HOME)
                        menuExpanded = false
                    },
                )
                DropdownMenuItem(
                    text = { Text("Locations") },
                    onClick = {
                        onPageChange(MonoLabsPage.REGIONAL_LATENCY_DASHBOARD)
                        menuExpanded = false
                    },
                )
                DropdownMenuItem(
                    text = { Text("App Data Usage") },
                    onClick = {
                        onPageChange(MonoLabsPage.APP_USAGE)
                        menuExpanded = false
                    },
                )
                DropdownMenuItem(
                    text = { Text("Usage Chart") },
                    onClick = {
                        onPageChange(MonoLabsPage.USAGE_CHART)
                        menuExpanded = false
                    },
                )
                DropdownMenuItem(
                    text = { Text("Speed Test") },
                    onClick = {
                        onPageChange(MonoLabsPage.SPEED_TEST)
                        menuExpanded = false
                    },
                )
                DropdownMenuItem(
                    text = { Text("Cellular Status") },
                    onClick = {
                        onPageChange(MonoLabsPage.CELLULAR_STATUS)
                        menuExpanded = false
                    },
                )
                DropdownMenuItem(
                    text = { Text("Connection Logs") },
                    onClick = {
                        onPageChange(MonoLabsPage.LOGS)
                        menuExpanded = false
                    },
                )
                DropdownMenuItem(
                    text = { Text("Export CSV") },
                    onClick = {
                        onExportCsv()
                        menuExpanded = false
                    },
                )
                DropdownMenuItem(
                    text = { Text(if (darkMode) "Light Mode" else "Dark Mode") },
                    onClick = {
                        onToggleDarkMode()
                        menuExpanded = false
                    },
                )
                DropdownMenuItem(
                    text = { Text("Clear Logs") },
                    onClick = {
                        onClearLogs()
                        menuExpanded = false
                    },
                )
                DropdownMenuItem(
                    text = { Text("Clear App Data") },
                    onClick = {
                        onClearAppData()
                        menuExpanded = false
                    },
                )
                DropdownMenuItem(
                    text = { Text("Refresh Connection") },
                    onClick = {
                        onRefresh()
                        menuExpanded = false
                    },
                )
            }
        }
    }
    Spacer(Modifier.height(14.dp))
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(18.dp))
            .background(Card)
            .border(1.dp, Color(0xFF3A3A3A), RoundedCornerShape(18.dp))
            .padding(horizontal = 16.dp, vertical = 13.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        CurrentRate("DOWNLOAD", downloadRate, Cyan)
        CurrentRate("UPLOAD", uploadRate, Color(0xFF59D6AA))
    }
}

@Composable
private fun SpeedTestPage(
    measuring: Boolean,
    phase: String,
    result: String?,
    pingMs: Long?,
    download: String?,
    upload: String?,
    liveSpeedMbps: Double?,
    onStart: () -> Unit,
) {
    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Text("NETWORK SPEED", color = Cyan, fontSize = 19.sp, fontWeight = FontWeight.Bold)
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
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 1150),
            ),
            label = "speed-ring-highlight",
        )
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(242.dp),
            contentAlignment = Alignment.Center,
        ) {
            Canvas(
                modifier = Modifier
                    .size(220.dp)
                    .padding(8.dp),
            ) {
                val ring = Stroke(width = 24f, cap = StrokeCap.Round)
                drawArc(
                    color = Field,
                    startAngle = -90f,
                    sweepAngle = 360f,
                    useCenter = false,
                    style = ring,
                )
                drawArc(
                    color = if (measuring) Cyan else Color(0xFF39D98A),
                    startAngle = -90f,
                    sweepAngle = 360f * animatedProgress,
                    useCenter = false,
                    style = ring,
                )
                if (measuring) {
                    drawArc(
                        color = Color.White.copy(alpha = 0.9f),
                        startAngle = highlightRotation - 90f,
                        sweepAngle = 34f,
                        useCenter = false,
                        style = Stroke(width = 7f, cap = StrokeCap.Round),
                    )
                }
            }
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center,
            ) {
                Text(
                    liveValue,
                    color = PrimaryText,
                    fontSize = 43.sp,
                    fontWeight = FontWeight.Black,
                    maxLines = 1,
                )
                Text(liveUnit, color = Cyan, fontSize = 15.sp, fontWeight = FontWeight.Bold)
                Spacer(Modifier.height(4.dp))
                Text(
                    if (measuring) phase else if (phase == "DONE") "COMPLETE" else phase,
                    color = SecondaryText,
                    fontSize = 9.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 1.sp,
                )
            }
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            SpeedResultCard("PING", pingMs?.let { "$it ms" } ?: "—", Cyan, Modifier.weight(1f))
            SpeedResultCard("DOWNLOAD", download ?: "—", Color(0xFF59D6AA), Modifier.weight(1f))
            SpeedResultCard("UPLOAD", upload ?: "—", Color(0xFFF2C811), Modifier.weight(1f))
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
        page: MonoLabsPage,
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
                if (page == MonoLabsPage.USAGE_CHART) "APP TRAFFIC · CHART" else "APP DATA USAGE",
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
                        chartMode = page == MonoLabsPage.USAGE_CHART,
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
        Text("PER-APP SPEED LIMIT", color = SecondaryText, fontSize = 10.sp, letterSpacing = 1.5.sp)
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
        val connection = (URL("https://speed.cloudflare.com/__down?bytes=10000000").openConnection() as HttpURLConnection)
        try {
            connection.connectTimeout = 5_000
            connection.readTimeout = 2_000
            connection.useCaches = false
            connection.setRequestProperty("Cache-Control", "no-cache")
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
                    if (now - lastUpdateAt >= 150_000_000L) {
                        val seconds = (now - startedAt) / 1_000_000_000.0
                        if (seconds > 0.0) onProgress(bytes * 8.0 / seconds / 1_000_000.0)
                        lastUpdateAt = now
                    }
                }
            }
            val seconds = (System.nanoTime() - startedAt) / 1_000_000_000.0
            val result = (bytes * 8.0 / seconds / 1_000_000.0)
                .takeIf { bytes > 0L && seconds > 0.0 }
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
        val payload = ByteArray(2_000_000)
        val connection = (URL("https://speed.cloudflare.com/__up").openConnection() as HttpURLConnection)
        try {
            connection.connectTimeout = 5_000
            connection.readTimeout = 3_000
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
                    if (now - lastUpdateAt >= 150_000_000L) {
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
            connection.responseCode
            result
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
