package com.example.ui.screens

import android.os.Build
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.outlined.CleaningServices
import androidx.compose.material.icons.outlined.ContentPaste
import androidx.compose.material.icons.outlined.Cookie
import androidx.compose.material.icons.outlined.Explore
import androidx.compose.material.icons.outlined.Folder
import androidx.compose.material.icons.outlined.Palette
import androidx.compose.material.icons.outlined.Speed
import androidx.compose.material.icons.outlined.Storage
import androidx.compose.material.icons.outlined.Wifi
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.data.prefs.NamaoSettings
import com.example.data.prefs.TelegramConfig
import com.example.domain.logic.UrlExtractor
import com.example.ui.components.ExpressiveSegmentedControl
import com.example.ui.components.ExpressiveStepSlider
import com.example.ui.theme.SeedPalette
import com.example.ui.theme.StaggeredEntrance
import com.example.ui.theme.ThemeMode
import kotlinx.coroutines.flow.distinctUntilChanged

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SettingsScreen(
    settings: NamaoSettings,
    signedInAccountsCount: Int,
    telegramConfig: TelegramConfig,
    availableStorageBytes: Long,
    tempCacheBytes: Long,
    onSetThemeMode: (ThemeMode) -> Unit,
    onSetDynamicColor: (Boolean) -> Unit,
    onSetSeedPalette: (SeedPalette) -> Unit,
    onSetAmoledBlack: (Boolean) -> Unit,
    onSetReduceAnimations: (Boolean) -> Unit,
    onSetDownloadFolder: (String) -> Unit,
    onSetConnections: (Int) -> Unit,
    onSetMaxConcurrent: (Int) -> Unit,
    onSetSpeedLimitKbps: (Int) -> Unit,
    onSetWifiOnly: (Boolean) -> Unit,
    onSetAutoRetry: (Boolean) -> Unit,
    onSetResumeOnBoot: (Boolean) -> Unit,
    onSetClipboardAutoDetect: (Boolean) -> Unit,
    onSetAutoFetchOnDetect: (Boolean) -> Unit,
    onOpenAccounts: () -> Unit,
    onOpenTelegram: () -> Unit,
    onClearTempCache: () -> Unit,
    onReplayOnboarding: () -> Unit,
    onScrollDirectionChanged: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
) {
    val listState = rememberLazyListState()
    var showFolderDialog by remember { mutableStateOf(false) }
    val navBarBottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()

    LaunchedEffect(listState) {
        var prevIdx = 0
        var prevOff = 0
        snapshotFlow { listState.firstVisibleItemIndex to listState.firstVisibleItemScrollOffset }
            .distinctUntilChanged()
            .collect { (idx, off) ->
                if (idx > prevIdx || (idx == prevIdx && off > prevOff + 14)) onScrollDirectionChanged(true)
                else if (idx < prevIdx || (idx == prevIdx && off < prevOff - 14)) onScrollDirectionChanged(false)
                prevIdx = idx
                prevOff = off
            }
    }

    Box(
        modifier = modifier.fillMaxSize(),
        contentAlignment = Alignment.TopCenter,
    ) {
        LazyColumn(
            state = listState,
            contentPadding = PaddingValues(
                start = 20.dp,
                end = 20.dp,
                top = 12.dp,
                bottom = navBarBottom + 108.dp,
            ),
            verticalArrangement = Arrangement.spacedBy(16.dp),
            modifier = Modifier
                .widthIn(max = 680.dp)
                .fillMaxSize()
                .statusBarsPadding(),
        ) {
            item(key = "header") {
                Text(
                    text = "Settings",
                    style = MaterialTheme.typography.displaySmall,
                )
            }

            // Integrations: Accounts & Cookies + Telegram
            item(key = "integrations") {
                StaggeredEntrance(index = 0, reduceAnimations = settings.reduceAnimations) {
                    SettingsGroupCard(title = "Accounts & Cloud") {
                        SettingsNavRow(
                            icon = Icons.Outlined.Cookie,
                            title = "Accounts & Cookies",
                            subtitle = if (signedInAccountsCount > 0) {
                                "$signedInAccountsCount site(s) signed in with encrypted cookies"
                            } else {
                                "Sign in via secure WebView or import cookies.txt"
                            },
                            testTag = "settings_accounts_row",
                            onClick = onOpenAccounts,
                        )
                        HorizontalDivider(
                            color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f),
                            modifier = Modifier.padding(horizontal = 16.dp),
                        )
                        SettingsNavRow(
                            icon = Icons.AutoMirrored.Rounded.Send,
                            title = "Telegram Cloud Backup",
                            subtitle = if (telegramConfig.isConfigured) {
                                "Connected ${telegramConfig.botUsername} • Auto-send ${if (settings.telegramAutoSend) "ON" else "OFF"}"
                            } else {
                                "Send finished downloads to Telegram automatically"
                            },
                            testTag = "settings_telegram_row",
                            onClick = onOpenTelegram,
                        )
                    }
                }
            }

            // Appearance
            item(key = "appearance") {
                StaggeredEntrance(index = 1, reduceAnimations = settings.reduceAnimations) {
                    SettingsGroupCard(title = "Appearance") {
                        Column(
                            modifier = Modifier.padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(Icons.Outlined.Palette, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                                Spacer(Modifier.width(10.dp))
                                Text("Theme mode", style = MaterialTheme.typography.titleSmall)
                            }
                            ExpressiveSegmentedControl(
                                options = ThemeMode.entries.map { it to it.label },
                                selected = settings.themeMode,
                                reduceAnimations = settings.reduceAnimations,
                                onSelect = onSetThemeMode,
                            )
                        }

                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                            SettingsSwitchRow(
                                title = "Material You dynamic color",
                                subtitle = "Match colors from your Pixel / phone wallpaper",
                                checked = settings.dynamicColor,
                                onCheckedChange = onSetDynamicColor,
                            )
                        }

                        if (!settings.dynamicColor || Build.VERSION.SDK_INT < Build.VERSION_CODES.S) {
                            Column(
                                modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                Text("Accent color palette", style = MaterialTheme.typography.titleSmall)
                                FlowRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                    SeedPalette.entries.forEach { palette ->
                                        val selected = settings.seedPalette == palette
                                        Surface(
                                            shape = CircleShape,
                                            color = palette.previewColor,
                                            border = if (selected) {
                                                BorderStroke(3.dp, MaterialTheme.colorScheme.onSurface)
                                            } else {
                                                null
                                            },
                                            modifier = Modifier
                                                .size(38.dp)
                                                .clip(CircleShape)
                                                .clickable { onSetSeedPalette(palette) },
                                        ) {}
                                    }
                                }
                            }
                        }

                        SettingsSwitchRow(
                            title = "Pure black (AMOLED) dark",
                            subtitle = "True #000000 backgrounds in dark theme",
                            checked = settings.amoledBlack,
                            onCheckedChange = onSetAmoledBlack,
                        )

                        SettingsSwitchRow(
                            title = "Reduce animations",
                            subtitle = "Minimal transitions and static progress bars",
                            checked = settings.reduceAnimations,
                            onCheckedChange = onSetReduceAnimations,
                        )
                    }
                }
            }

            // Downloads engine
            item(key = "downloads_engine") {
                StaggeredEntrance(index = 2, reduceAnimations = settings.reduceAnimations) {
                    SettingsGroupCard(title = "Download Engine") {
                        SettingsNavRow(
                            icon = Icons.Outlined.Folder,
                            title = "Download folder",
                            subtitle = "Downloads/${settings.downloadFolderName}/",
                            onClick = { showFolderDialog = true },
                        )
                        HorizontalDivider(
                            color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f),
                            modifier = Modifier.padding(horizontal = 16.dp),
                        )

                        Column(
                            modifier = Modifier.padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                            ) {
                                Text("Connections per download", style = MaterialTheme.typography.titleSmall)
                                Text(
                                    text = "${settings.connectionsPerDownload}",
                                    style = MaterialTheme.typography.labelLarge,
                                    color = MaterialTheme.colorScheme.primary,
                                )
                            }
                            ExpressiveStepSlider(
                                value = settings.connectionsPerDownload,
                                range = 1..16,
                                onValueChange = onSetConnections,
                                modifier = Modifier.testTag("connections_slider"),
                            )
                        }

                        Column(
                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                            ) {
                                Text("Max concurrent downloads", style = MaterialTheme.typography.titleSmall)
                                Text(
                                    text = "${settings.maxConcurrentDownloads}",
                                    style = MaterialTheme.typography.labelLarge,
                                    color = MaterialTheme.colorScheme.primary,
                                )
                            }
                            ExpressiveStepSlider(
                                value = settings.maxConcurrentDownloads,
                                range = 1..5,
                                onValueChange = onSetMaxConcurrent,
                                modifier = Modifier.testTag("concurrent_slider"),
                            )
                        }

                        Column(
                            modifier = Modifier.padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(Icons.Outlined.Speed, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                                Spacer(Modifier.width(8.dp))
                                Text("Speed limit", style = MaterialTheme.typography.titleSmall)
                            }
                            val limits = listOf(
                                0 to "Unlimited",
                                512 to "512 KB/s",
                                2048 to "2 MB/s",
                                5120 to "5 MB/s",
                                10240 to "10 MB/s",
                            )
                            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                limits.forEach { (kbps, label) ->
                                    FilterChip(
                                        selected = settings.speedLimitKbps == kbps,
                                        onClick = { onSetSpeedLimitKbps(kbps) },
                                        label = { Text(label) },
                                    )
                                }
                            }
                        }

                        SettingsSwitchRow(
                            icon = Icons.Outlined.Wifi,
                            title = "Wi-Fi only",
                            subtitle = "Pause active downloads on cellular data",
                            checked = settings.wifiOnly,
                            onCheckedChange = onSetWifiOnly,
                        )
                        SettingsSwitchRow(
                            title = "Auto-retry on network drops",
                            subtitle = "Exponential backoff for transient failures",
                            checked = settings.autoRetry,
                            onCheckedChange = onSetAutoRetry,
                        )
                        SettingsSwitchRow(
                            title = "Resume queue after reboot",
                            subtitle = "Restore unfinished tasks on device startup",
                            checked = settings.resumeOnBoot,
                            onCheckedChange = onSetResumeOnBoot,
                        )
                    }
                }
            }

            // Clipboard
            item(key = "clipboard") {
                StaggeredEntrance(index = 3, reduceAnimations = settings.reduceAnimations) {
                    SettingsGroupCard(title = "Clipboard") {
                        SettingsSwitchRow(
                            icon = Icons.Outlined.ContentPaste,
                            title = "Detect copied links on open",
                            subtitle = "Checks clipboard locally on focus — never uploaded",
                            checked = settings.clipboardAutoDetect,
                            onCheckedChange = onSetClipboardAutoDetect,
                        )
                        SettingsSwitchRow(
                            title = "Auto-fetch on detect",
                            subtitle = "Automatically inspect detected clipboard URLs",
                            checked = settings.autoFetchOnDetect,
                            onCheckedChange = onSetAutoFetchOnDetect,
                        )
                    }
                }
            }

            // Storage & Walkthrough
            item(key = "storage") {
                StaggeredEntrance(index = 4, reduceAnimations = settings.reduceAnimations) {
                    SettingsGroupCard(title = "Storage & Help") {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(16.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier.weight(1f),
                            ) {
                                Icon(Icons.Outlined.Storage, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                                Spacer(Modifier.width(12.dp))
                                Column {
                                    Text("Device storage", style = MaterialTheme.typography.titleSmall)
                                    Text(
                                        text = "${UrlExtractor.formatBytes(availableStorageBytes)} free • Temp cache: ${UrlExtractor.formatBytes(tempCacheBytes)}",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                            }
                            OutlinedButton(onClick = onClearTempCache) {
                                Icon(Icons.Outlined.CleaningServices, contentDescription = null, Modifier.size(16.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Clean")
                            }
                        }
                        HorizontalDivider(
                            color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f),
                            modifier = Modifier.padding(horizontal = 16.dp),
                        )
                        SettingsNavRow(
                            icon = Icons.Outlined.Explore,
                            title = "Replay welcome guide",
                            subtitle = "Review clipboard privacy & notification setup",
                            testTag = "replay_onboarding_row",
                            onClick = onReplayOnboarding,
                        )
                    }
                }
            }
        }
    }

    if (showFolderDialog) {
        var folderDraft by remember { mutableStateOf(settings.downloadFolderName) }
        AlertDialog(
            onDismissRequest = { showFolderDialog = false },
            title = { Text("Downloads subfolder") },
            text = {
                OutlinedTextField(
                    value = folderDraft,
                    onValueChange = { folderDraft = it },
                    label = { Text("Folder inside Downloads/") },
                    singleLine = true,
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        onSetDownloadFolder(folderDraft)
                        showFolderDialog = false
                    },
                ) {
                    Text("Save")
                }
            },
            dismissButton = {
                TextButton(onClick = { showFolderDialog = false }) { Text("Cancel") }
            },
        )
    }
}

@Composable
private fun SettingsGroupCard(
    title: String,
    content: @Composable () -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(
            text = title,
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.primary,
            modifier = Modifier.padding(start = 6.dp),
        )
        Surface(
            shape = RoundedCornerShape(26.dp),
            color = MaterialTheme.colorScheme.surfaceContainerLow,
            tonalElevation = 1.dp,
            modifier = Modifier.fillMaxWidth(),
        ) {
            Column(modifier = Modifier.fillMaxWidth()) {
                content()
            }
        }
    }
}

@Composable
private fun SettingsNavRow(
    icon: ImageVector,
    title: String,
    subtitle: String,
    testTag: String? = null,
    onClick: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .then(if (testTag != null) Modifier.testTag(testTag) else Modifier)
            .clickable(onClick = onClick)
            .padding(16.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
        Column(modifier = Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleSmall)
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Icon(
            Icons.AutoMirrored.Rounded.KeyboardArrowRight,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun SettingsSwitchRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    icon: ImageVector? = null,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onCheckedChange(!checked) }
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        if (icon != null) {
            Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
        }
        Column(modifier = Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleSmall)
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}
