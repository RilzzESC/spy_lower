package id.rilzz.kuperqris

import android.Manifest
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val store = QrisConfigStore(applicationContext)

        setContent {
            val palette = darkColorScheme(
                primary = Color(0xFFFF7043),
                onPrimary = Color.White,
                primaryContainer = Color(0xFF3E2723),
                secondary = Color(0xFF26A69A),
                background = Color(0xFF0F1115),
                surface = Color(0xFF181B22),
                surfaceVariant = Color(0xFF222630)
            )
            MaterialTheme(colorScheme = palette) {
                Surface(modifier = Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
                    KuperQrisScreen(store = store)
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun KuperQrisScreen(store: QrisConfigStore) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var config by remember { mutableStateOf(store.load()) }
    var serverUrl by remember { mutableStateOf(config.serverUrl) }
    var apiKey by remember { mutableStateOf(config.apiKey) }
    var packagesText by remember { mutableStateOf(config.allowedPackages.joinToString(", ")) }
    var ttlSeconds by remember { mutableFloatStateOf(config.ttlSeconds.toFloat()) }
    var filterStrictQris by remember { mutableStateOf(config.filterStrictQris) }
    var logs by remember { mutableStateOf(store.getLogs()) }
    var statusFeedback by remember { mutableStateOf<String?>(null) }
    var isTesting by remember { mutableStateOf(false) }

    val notifPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { }

    val listenerEnabled = remember(config.isRunning, logs, statusFeedback) {
        isNotificationListenerEnabled(context)
    }

    fun refreshState() {
        config = store.load()
        logs = store.getLogs()
    }

    LaunchedEffect(Unit) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val granted = ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
            if (!granted) {
                notifPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
            }
        }
        while (true) {
            refreshState()
            delay(2000L)
        }
    }

    val isOnline = config.lastCheckStatus.startsWith("Online", ignoreCase = true)
    val dotColor by animateColorAsState(
        targetValue = when {
            !config.isRunning -> Color(0xFF9E9E9E)
            isOnline -> Color(0xFF00E676)
            else -> Color(0xFFFF5252)
        },
        label = "statusDot"
    )

    Scaffold(
        topBar = {
            TopAppBar(
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.background
                ),
                title = {
                    Column {
                        Text("Kuper QRIS Bridge", fontWeight = FontWeight.Bold)
                        Text(
                            "v2.2 • Single Health + Payment Filter",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                },
                actions = {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .padding(end = 16.dp)
                            .clip(RoundedCornerShape(50))
                            .background(MaterialTheme.colorScheme.surfaceVariant)
                            .padding(horizontal = 10.dp, vertical = 6.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(8.dp)
                                .clip(CircleShape)
                                .background(dotColor)
                        )
                        Spacer(Modifier.width(6.dp))
                        Text(
                            if (config.isRunning) {
                                if (isOnline) "ONLINE" else "CHECK"
                            } else "IDLE",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            )
        }
    ) { padding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
            contentPadding = PaddingValues(bottom = 24.dp)
        ) {
            item {
                Card(
                    shape = RoundedCornerShape(22.dp),
                    colors = CardDefaults.cardColors(
                        containerColor = if (config.isRunning)
                            Color(0xFF1B2E26)
                        else
                            MaterialTheme.colorScheme.surface
                    )
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(18.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                if (config.isRunning) "SERVICE RUNNING" else "SERVICE STOPPED",
                                fontWeight = FontWeight.ExtraBold,
                                style = MaterialTheme.typography.titleMedium,
                                color = if (config.isRunning) Color(0xFF69F0AE) else Color.White
                            )
                            Spacer(Modifier.height(4.dp))
                            Text(
                                if (config.isRunning)
                                    "Alarm + WakeLock + Queue aktif • TTL ${config.ttlSeconds}s"
                                else
                                    "Aktifkan untuk meneruskan notif & tampil di notif bar",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Switch(
                            checked = config.isRunning,
                            onCheckedChange = { checked ->
                                store.saveConfig(
                                    isRunning = checked,
                                    serverUrl = serverUrl,
                                    apiKey = apiKey,
                                    packagesCsv = packagesText,
                                    ttlSeconds = ttlSeconds.toInt(),
                                    filterStrictQris = filterStrictQris
                                )
                                if (checked) {
                                    KuperHeartbeatService.start(context, triggerHeartbeatNow = true)
                                    statusFeedback = "Service dijalankan (alarm + notif bar aktif)"
                                } else {
                                    KuperHeartbeatService.stop(context)
                                    statusFeedback = "Service dihentikan"
                                }
                                refreshState()
                            }
                        )
                    }
                }
            }

            if (!listenerEnabled) {
                item {
                    Card(
                        shape = RoundedCornerShape(16.dp),
                        colors = CardDefaults.cardColors(containerColor = Color(0xFF3E2723))
                    ) {
                        Column(modifier = Modifier.padding(14.dp)) {
                            Text(
                                "Izin Notification Access belum aktif",
                                fontWeight = FontWeight.Bold,
                                color = Color(0xFFFFAB91)
                            )
                            Spacer(Modifier.height(6.dp))
                            Button(
                                onClick = {
                                    context.startActivity(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS))
                                },
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text("Aktifkan Notification Access")
                            }
                        }
                    }
                }
            }

            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    MetricCard("Terkirim", config.forwardedCount.toString(), Modifier.weight(0.75f))
                    MetricCard("Antrean", config.pendingQueueCount.toString(), Modifier.weight(0.75f))
                    MetricCard("Server", config.lastCheckStatus, Modifier.weight(1.4f))
                }
            }

            item {
                Card(
                    shape = RoundedCornerShape(20.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Text("Konfigurasi & TTL Server", fontWeight = FontWeight.Bold)
                        OutlinedTextField(
                            value = serverUrl,
                            onValueChange = { serverUrl = it },
                            label = { Text("Webhook URL") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                        OutlinedTextField(
                            value = apiKey,
                            onValueChange = { apiKey = it },
                            label = { Text("Bearer Token (opsional)") },
                            visualTransformation = PasswordVisualTransformation(),
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                        OutlinedTextField(
                            value = packagesText,
                            onValueChange = { packagesText = it },
                            label = { Text("Package Name (pisah koma)") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )

                        Column {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text("Interval Cek Realtime (TTL)", style = MaterialTheme.typography.bodyMedium)
                                Text(
                                    "${ttlSeconds.toInt()} detik",
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.primary
                                )
                            }
                            Slider(
                                value = ttlSeconds,
                                onValueChange = { ttlSeconds = it },
                                valueRange = 5f..120f,
                                steps = 22
                            )
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text("Filter ketat pembayaran ShopeePay", style = MaterialTheme.typography.bodyMedium)
                                Text(
                                    "Cocok untuk 'Payment of Rp... received' maupun QRIS",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Switch(
                                checked = filterStrictQris,
                                onCheckedChange = { filterStrictQris = it }
                            )
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Button(
                                onClick = {
                                    store.saveConfig(
                                        isRunning = config.isRunning,
                                        serverUrl = serverUrl,
                                        apiKey = apiKey,
                                        packagesCsv = packagesText,
                                        ttlSeconds = ttlSeconds.toInt(),
                                        filterStrictQris = filterStrictQris
                                    )
                                    if (config.isRunning) {
                                        KuperHeartbeatService.start(context, triggerHeartbeatNow = true)
                                    }
                                    statusFeedback = "Konfigurasi & TTL tersimpan"
                                    refreshState()
                                },
                                modifier = Modifier.weight(1f)
                            ) {
                                Text("Simpan")
                            }

                            OutlinedButton(
                                enabled = !isTesting,
                                onClick = {
                                    isTesting = true
                                    statusFeedback = "Mengirim tes ke server..."
                                    scope.launch {
                                        val now = System.currentTimeMillis()
                                        val payload = JSONObject().apply {
                                            put("source", "shopeepay_payment_test")
                                            put("package_name", "id.rilzz.kuperqris")
                                            put("title", "Payment of Rp10 received")
                                            put("message", "A payment of Rp10 has been received. Ref: TEST.")
                                            put("amount_raw", "rp10")
                                            put("ref_code", "TEST")
                                            put("post_time_ms", now)
                                            put("device_time_ms", now)
                                        }.toString()
                                        val res = withContext(Dispatchers.IO) {
                                            val h = NetworkClient.checkHealth(serverUrl)
                                            store.recordHealthCheck(h.message, h.latencyMs)
                                            NetworkClient.postJson(serverUrl, apiKey, payload)
                                        }
                                        store.recordResult(res.message, "TES KONEKSI WEBHOOK", incremented = false)
                                        statusFeedback = res.message
                                        isTesting = false
                                        refreshState()
                                    }
                                },
                                modifier = Modifier.weight(1f)
                            ) {
                                Text(if (isTesting) "Mengirim..." else "Tes Kirim")
                            }
                        }

                        statusFeedback?.let {
                            Text(
                                it,
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.secondary
                            )
                        }
                    }
                }
            }

            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Riwayat Aktivitas & Payment", fontWeight = FontWeight.Bold)
                    TextButton(onClick = {
                        store.clearLogs()
                        refreshState()
                    }) {
                        Text("Bersihkan")
                    }
                }
            }

            if (logs.isEmpty()) {
                item {
                    Card(
                        shape = RoundedCornerShape(14.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
                    ) {
                        Text(
                            "Belum ada aktivitas. Tekan 'Tes Kirim' untuk memastikan jalur ke server aman.",
                            modifier = Modifier.padding(14.dp),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            } else {
                items(logs) { item ->
                    val timeStr = remember(item.timestamp) {
                        SimpleDateFormat("HH:mm:ss", Locale.getDefault()).format(Date(item.timestamp))
                    }
                    Card(
                        shape = RoundedCornerShape(14.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
                    ) {
                        Column(modifier = Modifier.padding(12.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(timeStr, style = MaterialTheme.typography.labelSmall)
                                Text(
                                    item.status,
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = if (item.status.startsWith("Terkirim") || item.status.startsWith("Retry Terkirim")) Color(0xFF69F0AE) else MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Spacer(Modifier.height(4.dp))
                            Text(item.title, style = MaterialTheme.typography.bodyMedium)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun MetricCard(label: String, value: String, modifier: Modifier = Modifier) {
    Card(
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        modifier = modifier
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Spacer(Modifier.height(4.dp))
            Text(value, fontWeight = FontWeight.Bold, maxLines = 1)
        }
    }
}

private fun isNotificationListenerEnabled(context: Context): Boolean {
    val enabled = Settings.Secure.getString(context.contentResolver, "enabled_notification_listeners")
        .orEmpty()
    val component = ComponentName(context, ShopeePayQrisListenerService::class.java).flattenToString()
    return enabled.contains(component)
}
