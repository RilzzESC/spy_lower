package id.rilzz.kuperqris

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val store = QrisConfigStore(applicationContext)

        setContent {
            MaterialTheme(colorScheme = darkColorScheme()) {
                KuperQrisScreen(store = store)
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun KuperQrisScreen(store: QrisConfigStore) {
    val context = LocalContext.current
    var config by remember { mutableStateOf(store.load()) }
    var serverUrl by remember { mutableStateOf(config.serverUrl) }
    var apiKey by remember { mutableStateOf(config.apiKey) }
    var packagesText by remember { mutableStateOf(config.allowedPackages.joinToString(", ")) }
    var logs by remember { mutableStateOf(store.getLogs()) }
    var savedBanner by remember { mutableStateOf<String?>(null) }

    val listenerEnabled = remember(config.isRunning, logs) {
        isNotificationListenerEnabled(context)
    }

    fun refreshState() {
        config = store.load()
        logs = store.getLogs()
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text("Kuper QRIS Bridge", fontWeight = FontWeight.SemiBold)
                        Text(
                            "ShopeePay QRIS -> Server",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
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
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item {
                Card(
                    shape = RoundedCornerShape(20.dp),
                    colors = CardDefaults.cardColors(
                        containerColor = if (config.isRunning)
                            MaterialTheme.colorScheme.primaryContainer
                        else
                            MaterialTheme.colorScheme.surfaceVariant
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
                                if (config.isRunning) "STATUS: RUNNING" else "STATUS: STOPPED",
                                fontWeight = FontWeight.Bold,
                                style = MaterialTheme.typography.titleMedium
                            )
                            Text(
                                if (listenerEnabled)
                                    "Tetap meneruskan QRIS walau aplikasi ditutup"
                                else
                                    "Aktifkan izin Notification Access terlebih dahulu",
                                style = MaterialTheme.typography.bodySmall
                            )
                        }
                        Switch(
                            checked = config.isRunning,
                            onCheckedChange = { checked ->
                                store.saveConfig(checked, serverUrl, apiKey, packagesText)
                                refreshState()
                            }
                        )
                    }
                }
            }

            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    MetricCard("Terkirim", config.forwardedCount.toString(), Modifier.weight(1f))
                    MetricCard("Status Terakhir", config.lastStatus, Modifier.weight(1.4f))
                }
            }

            if (!listenerEnabled) {
                item {
                    Button(
                        onClick = {
                            context.startActivity(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS))
                        },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text("Buka Pengaturan Notification Access")
                    }
                }
            }

            item {
                Card(shape = RoundedCornerShape(20.dp)) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Text("Konfigurasi Server", fontWeight = FontWeight.SemiBold)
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
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Button(
                                onClick = {
                                    store.saveConfig(config.isRunning, serverUrl, apiKey, packagesText)
                                    refreshState()
                                    savedBanner = "Konfigurasi tersimpan"
                                },
                                modifier = Modifier.weight(1f)
                            ) {
                                Text("Simpan")
                            }
                            OutlinedButton(
                                onClick = { refreshState() }
                            ) {
                                Text("Refresh")
                            }
                        }
                        savedBanner?.let {
                            Text(it, style = MaterialTheme.typography.labelMedium)
                        }
                    }
                }
            }

            item {
                Text("Riwayat QRIS Terakhir", fontWeight = FontWeight.SemiBold)
            }

            items(logs) { item ->
                val timeStr = remember(item.timestamp) {
                    SimpleDateFormat("HH:mm:ss", Locale.getDefault()).format(Date(item.timestamp))
                }
                Card(shape = RoundedCornerShape(14.dp)) {
                    Column(modifier = Modifier.padding(12.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(timeStr, style = MaterialTheme.typography.labelSmall)
                            Text(item.status, style = MaterialTheme.typography.labelSmall)
                        }
                        Spacer(Modifier.height(4.dp))
                        Text(item.title, style = MaterialTheme.typography.bodyMedium)
                    }
                }
            }
        }
    }
}

@Composable
private fun MetricCard(label: String, value: String, modifier: Modifier = Modifier) {
    Card(shape = RoundedCornerShape(16.dp), modifier = modifier) {
        Column(modifier = Modifier.padding(14.dp)) {
            Text(label, style = MaterialTheme.typography.labelSmall)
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
