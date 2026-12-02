package com.personal.geminiagent.ui

import android.Manifest
import android.accessibilityservice.AccessibilityServiceInfo
import android.app.Activity
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.speech.RecognizerIntent
import android.view.accessibility.AccessibilityManager
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import com.personal.geminiagent.agent.AgentController
import com.personal.geminiagent.data.AgentPreferences
import com.personal.geminiagent.service.AgentAccessibilityService
import com.personal.geminiagent.service.AgentForegroundService

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            MaterialTheme {
                AgentHomeScreen()
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AgentHomeScreen() {
    val context = LocalContext.current
    val prefs = remember { AgentPreferences(context) }

    var commandText by remember { mutableStateOf("") }
    var showSettings by remember { mutableStateOf(false) }

    val isRunning by AgentController.isRunning.collectAsState()
    val status by AgentController.status.collectAsState()
    val logs by AgentController.logs.collectAsState()

    var refreshTick by remember { mutableIntStateOf(0) }
    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) refreshTick++
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    val hasAccessibility = remember(refreshTick) { isAccessibilityEnabled(context) }
    val hasOverlay = remember(refreshTick) { Settings.canDrawOverlays(context) }
    val hasMic = remember(refreshTick) {
        ContextCompat.checkSelfPermission(
            context, Manifest.permission.RECORD_AUDIO
        ) == PackageManager.PERMISSION_GRANTED
    }

    val permissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { refreshTick++ }

    val voiceLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { result ->
        if (result.resultCode == Activity.RESULT_OK) {
            val matches = result.data?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS)
            val spoken = matches?.firstOrNull().orEmpty()
            if (spoken.isNotBlank()) {
                commandText = spoken
            }
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        text = "Gemini Phone Agent",
                        fontWeight = FontWeight.Bold
                    )
                },
                actions = {
                    IconButton(onClick = { showSettings = true }) {
                        Icon(Icons.Default.Settings, contentDescription = "Settings")
                    }
                }
            )
        }
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .padding(horizontal = 16.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // Permission setup status
            Card(
                colors = CardDefaults.cardColors(containerColor = Color(0xFFF1F5F9)),
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("ज़रूरी अनुमतियाँ (Setup)", fontWeight = FontWeight.SemiBold)
                    PermissionRow("Accessibility Service", hasAccessibility) {
                        context.startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
                    }
                    PermissionRow("Floating STOP Overlay", hasOverlay) {
                        val intent = Intent(
                            Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                            Uri.parse("package:${context.packageName}")
                        )
                        context.startActivity(intent)
                    }
                    PermissionRow("Microphone & Notification", hasMic) {
                        val perms = buildList {
                            add(Manifest.permission.RECORD_AUDIO)
                            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                                add(Manifest.permission.POST_NOTIFICATIONS)
                            }
                        }
                        permissionLauncher.launch(perms.toTypedArray())
                    }
                }
            }

            // Command Input + Mic
            OutlinedTextField(
                value = commandText,
                onValueChange = { commandText = it },
                label = { Text("बोलकर या लिखकर कमांड दें (Hindi / Hinglish / English)") },
                placeholder = { Text("जैसे: YouTube खोलो, UPSC History सर्च करो और पहला वीडियो चलाओ") },
                minLines = 2,
                maxLines = 4,
                modifier = Modifier.fillMaxWidth(),
                trailingIcon = {
                    IconButton(onClick = {
                        val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
                            putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                            putExtra(RecognizerIntent.EXTRA_LANGUAGE, "hi-IN")
                            putExtra(RecognizerIntent.EXTRA_PROMPT, "अपना कमांड बोलें...")
                        }
                        try {
                            voiceLauncher.launch(intent)
                        } catch (_: Exception) {
                            Toast.makeText(context, "Voice input उपलब्ध नहीं है", Toast.LENGTH_SHORT).show()
                        }
                    }) {
                        Icon(Icons.Default.Mic, contentDescription = "Voice Input", tint = Color(0xFF1D4ED8))
                    }
                }
            )

            // Quick test chips
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                AssistChip(
                    onClick = { commandText = "YouTube खोलो और UPSC History सर्च करो" },
                    label = { Text("YouTube Search") }
                )
                AssistChip(
                    onClick = { commandText = "Settings खोलो और Wi-Fi पर क्लिक करो" },
                    label = { Text("Open Wi-Fi") }
                )
            }

            // Start / Emergency STOP button
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                if (!isRunning) {
                    Button(
                        onClick = {
                            if (prefs.apiKey.isBlank()) {
                                showSettings = true
                                Toast.makeText(context, "पहले Settings में Gemini API Key डालें", Toast.LENGTH_LONG).show()
                                return@Button
                            }
                            if (!hasAccessibility) {
                                Toast.makeText(context, "पहले Accessibility Service ON करें", Toast.LENGTH_LONG).show()
                                context.startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
                                return@Button
                            }
                            if (commandText.isBlank()) {
                                Toast.makeText(context, "कृपया कोई कमांड लिखें या बोलें", Toast.LENGTH_SHORT).show()
                                return@Button
                            }
                            AgentForegroundService.start(context, commandText)
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF1D4ED8)),
                        modifier = Modifier.weight(1f).height(50.dp)
                    ) {
                        Icon(Icons.Default.PlayArrow, contentDescription = null)
                        Spacer(Modifier.width(6.dp))
                        Text("Start Agent", fontWeight = FontWeight.Bold)
                    }
                } else {
                    Button(
                        onClick = {
                            AgentController.stop("ऐप से STOP दबाया गया")
                            AgentForegroundService.requestStop(context)
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFDC2626)),
                        modifier = Modifier.weight(1f).height(50.dp)
                    ) {
                        Icon(Icons.Default.Stop, contentDescription = null)
                        Spacer(Modifier.width(6.dp))
                        Text("STOP IMMEDIATELY", fontWeight = FontWeight.Bold)
                    }
                }
            }

            // Live status bar
            Text(
                text = "स्टेटस: $status",
                fontWeight = FontWeight.Medium,
                color = if (isRunning) Color(0xFF1D4ED8) else Color(0xFF334155)
            )

            // Action Log
            Text("लाइव एक्शन लॉग", fontWeight = FontWeight.SemiBold)
            LazyColumn(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
                    .background(Color(0xFFF8FAFC), RoundedCornerShape(10.dp))
                    .padding(10.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                items(logs) { entry ->
                    Column {
                        Text(
                            text = "Step ${entry.step} · ${entry.action}",
                            fontWeight = FontWeight.Bold,
                            color = if (entry.isError) Color(0xFFDC2626) else Color(0xFF0F172A)
                        )
                        Text(
                            text = entry.detail,
                            color = Color(0xFF475569),
                            style = MaterialTheme.typography.bodySmall
                        )
                    }
                }
            }
        }
    }

    if (showSettings) {
        SettingsDialog(
            prefs = prefs,
            onDismiss = { showSettings = false }
        )
    }
}

@Composable
private fun PermissionRow(title: String, granted: Boolean, onFix: () -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(
            text = if (granted) "✓ $title" else "✗ $title",
            color = if (granted) Color(0xFF15803D) else Color(0xFFB91C1C),
            fontWeight = FontWeight.Medium
        )
        if (!granted) {
            OutlinedButton(onClick = onFix) {
                Text("ON करें")
            }
        }
    }
}

@Composable
private fun SettingsDialog(prefs: AgentPreferences, onDismiss: () -> Unit) {
    var apiKey by remember { mutableStateOf(prefs.apiKey) }
    var modelName by remember { mutableStateOf(prefs.modelName) }
    var maxStepsText by remember { mutableStateOf(prefs.maxSteps.toString()) }
    var blockSensitive by remember { mutableStateOf(prefs.blockSensitiveApps) }
    var speakStatus by remember { mutableStateOf(prefs.speakStatus) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Agent Settings", fontWeight = FontWeight.Bold) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = apiKey,
                    onValueChange = { apiKey = it },
                    label = { Text("Gemini API Key") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = modelName,
                    onValueChange = { modelName = it },
                    label = { Text("Model (e.g. gemini-4-hydrogen)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = maxStepsText,
                    onValueChange = { maxStepsText = it.filter { ch -> ch.isDigit() } },
                    label = { Text("Max Steps Limit (5–100)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text("UPI/Banking Safety Lock")
                    Switch(checked = blockSensitive, onCheckedChange = { blockSensitive = it })
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text("Hindi Voice Status (TTS)")
                    Switch(checked = speakStatus, onCheckedChange = { speakStatus = it })
                }
            }
        },
        confirmButton = {
            Button(onClick = {
                prefs.apiKey = apiKey
                prefs.modelName = modelName
                prefs.maxSteps = maxStepsText.toIntOrNull() ?: 25
                prefs.blockSensitiveApps = blockSensitive
                prefs.speakStatus = speakStatus
                onDismiss()
            }) {
                Text("Save")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel")
            }
        }
    )
}

private fun isAccessibilityEnabled(context: Context): Boolean {
    if (AgentAccessibilityService.instance != null) return true
    val am = context.getSystemService(Context.ACCESSIBILITY_SERVICE) as AccessibilityManager
    val enabled = am.getEnabledAccessibilityServiceList(AccessibilityServiceInfo.FEEDBACK_ALL_MASK)
    return enabled.any {
        it.resolveInfo.serviceInfo.packageName == context.packageName
    }
}
