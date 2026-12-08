package com.example.ui.screens

import android.annotation.SuppressLint
import android.net.Uri
import android.webkit.CookieManager
import android.webkit.WebChromeClient
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.UploadFile
import androidx.compose.material.icons.outlined.Cookie
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.Login
import androidx.compose.material.icons.outlined.Logout
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.data.db.AccountCookieEntity
import com.example.domain.logic.CookieFormatter
import com.example.ui.theme.StaggeredEntrance

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AccountsScreen(
    accounts: List<AccountCookieEntity>,
    reduceAnimations: Boolean,
    onBack: () -> Unit,
    onSaveWebViewCookies: (siteKey: String, currentUrl: String) -> Unit,
    onImportCookiesTxt: (siteKey: String, content: String) -> Unit,
    onAddCustomSite: (name: String, loginUrl: String) -> Unit,
    onSetAlwaysUseCookies: (siteKey: String, enabled: Boolean) -> Unit,
    onSignOut: (siteKey: String) -> Unit,
    onClearAll: () -> Unit,
) {
    val context = LocalContext.current
    var activeWebViewSite by remember { mutableStateOf<AccountCookieEntity?>(null) }
    var importTargetSiteKey by remember { mutableStateOf<String?>(null) }
    var showAddSiteDialog by remember { mutableStateOf(false) }
    val navBarBottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()

    val filePicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument(),
    ) { uri: Uri? ->
        val targetKey = importTargetSiteKey ?: return@rememberLauncherForActivityResult
        if (uri != null) {
            val content = runCatching {
                context.contentResolver.openInputStream(uri)?.bufferedReader()?.use { it.readText() }
            }.getOrNull()
            if (!content.isNullOrBlank()) {
                onImportCookiesTxt(targetKey, content)
            }
        }
        importTargetSiteKey = null
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Accounts & Cookies") },
                navigationIcon = {
                    IconButton(onClick = onBack, modifier = Modifier.testTag("accounts_back_button")) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                },
                actions = {
                    IconButton(onClick = { showAddSiteDialog = true }) {
                        Icon(Icons.Filled.Add, contentDescription = "Add custom site")
                    }
                    if (accounts.any { it.status != "not_signed_in" }) {
                        TextButton(onClick = onClearAll) { Text("Clear all") }
                    }
                },
            )
        },
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
            contentAlignment = Alignment.TopCenter,
        ) {
            LazyColumn(
                contentPadding = PaddingValues(
                    start = 20.dp,
                    end = 20.dp,
                    top = 12.dp,
                    bottom = navBarBottom + 24.dp,
                ),
                verticalArrangement = Arrangement.spacedBy(12.dp),
                modifier = Modifier
                    .widthIn(max = 680.dp)
                    .fillMaxSize(),
            ) {
                item(key = "privacy_card") {
                    Surface(
                        shape = RoundedCornerShape(24.dp),
                        color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.7f),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Row(
                            modifier = Modifier.padding(16.dp),
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                            verticalAlignment = Alignment.Top,
                        ) {
                            Icon(
                                Icons.Outlined.Lock,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onPrimaryContainer,
                            )
                            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Text(
                                    text = "Public-first + Encrypted Cookies",
                                    style = MaterialTheme.typography.titleSmall,
                                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                                )
                                Text(
                                    text = "Namao inspects public links without cookies by default. Stored cookies (AES-256-GCM) are only sent if a site requires login or you enable \"Always use cookies\" below.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.9f),
                                )
                            }
                        }
                    }
                }

                itemsIndexed(accounts, key = { _, it -> it.siteKey }) { idx, account ->
                    StaggeredEntrance(index = idx, reduceAnimations = reduceAnimations) {
                        AccountSiteCard(
                            account = account,
                            onSignIn = { activeWebViewSite = account },
                            onImportTxt = {
                                importTargetSiteKey = account.siteKey
                                filePicker.launch(arrayOf("text/plain", "text/*", "*/*"))
                            },
                            onSetAlwaysUseCookies = { enabled ->
                                onSetAlwaysUseCookies(account.siteKey, enabled)
                            },
                            onSignOut = { onSignOut(account.siteKey) },
                        )
                    }
                }
            }
        }
    }

    activeWebViewSite?.let { site ->
        CookieWebViewDialog(
            site = site,
            onDone = { currentUrl ->
                onSaveWebViewCookies(site.siteKey, currentUrl)
                activeWebViewSite = null
            },
            onDismiss = { activeWebViewSite = null },
        )
    }

    if (showAddSiteDialog) {
        var name by remember { mutableStateOf("") }
        var url by remember { mutableStateOf("https://") }
        AlertDialog(
            onDismissRequest = { showAddSiteDialog = false },
            title = { Text("Add custom site") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(
                        value = name,
                        onValueChange = { name = it },
                        label = { Text("Site name") },
                        singleLine = true,
                    )
                    OutlinedTextField(
                        value = url,
                        onValueChange = { url = it },
                        label = { Text("Login URL") },
                        singleLine = true,
                    )
                }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        onAddCustomSite(name, url)
                        showAddSiteDialog = false
                    },
                ) {
                    Text("Add")
                }
            },
            dismissButton = {
                TextButton(onClick = { showAddSiteDialog = false }) { Text("Cancel") }
            },
        )
    }
}

@Composable
private fun AccountSiteCard(
    account: AccountCookieEntity,
    onSignIn: () -> Unit,
    onImportTxt: () -> Unit,
    onSetAlwaysUseCookies: (Boolean) -> Unit,
    onSignOut: () -> Unit,
) {
    val isSignedIn = account.status == "signed_in"
    val isExpired = account.status == "expired"

    Surface(
        shape = RoundedCornerShape(24.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        tonalElevation = 1.dp,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = if (isSignedIn) {
                            MaterialTheme.colorScheme.primaryContainer
                        } else {
                            MaterialTheme.colorScheme.surfaceContainerHigh
                        },
                    ) {
                        Icon(
                            Icons.Outlined.Cookie,
                            contentDescription = null,
                            tint = if (isSignedIn) {
                                MaterialTheme.colorScheme.onPrimaryContainer
                            } else {
                                MaterialTheme.colorScheme.onSurfaceVariant
                            },
                            modifier = Modifier.padding(10.dp),
                        )
                    }
                    Column {
                        Text(account.displayName, style = MaterialTheme.typography.titleMedium)
                        val statusLabel = when {
                            isSignedIn -> "Signed in • ${account.cookieCount} cookies"
                            isExpired -> "Session expired — sign in again"
                            else -> "Not signed in"
                        }
                        Text(
                            text = statusLabel,
                            style = MaterialTheme.typography.bodySmall,
                            color = when {
                                isSignedIn -> MaterialTheme.colorScheme.primary
                                isExpired -> MaterialTheme.colorScheme.error
                                else -> MaterialTheme.colorScheme.onSurfaceVariant
                            },
                        )
                    }
                }
            }

            if (isSignedIn) {
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Always use cookies for this site",
                            style = MaterialTheme.typography.bodyMedium,
                        )
                        Text(
                            text = "Attach automatically even for public links",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    Switch(
                        checked = account.alwaysUseCookies,
                        onCheckedChange = onSetAlwaysUseCookies,
                        modifier = Modifier.testTag("always_use_cookies_${account.siteKey}"),
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Button(
                    onClick = onSignIn,
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier.weight(1f),
                ) {
                    Icon(Icons.Outlined.Login, contentDescription = null, Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(if (isSignedIn) "Refresh" else "Sign in")
                }

                FilledTonalButton(
                    onClick = onImportTxt,
                    shape = RoundedCornerShape(16.dp),
                ) {
                    Icon(Icons.Filled.UploadFile, contentDescription = null, Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("cookies.txt")
                }

                if (isSignedIn || isExpired) {
                    OutlinedButton(
                        onClick = onSignOut,
                        shape = RoundedCornerShape(16.dp),
                    ) {
                        Icon(Icons.Outlined.Logout, contentDescription = "Sign out", Modifier.size(16.dp))
                    }
                }
            }
        }
    }
}

@SuppressLint("SetJavaScriptEnabled")
@Composable
private fun CookieWebViewDialog(
    site: AccountCookieEntity,
    onDone: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    var currentUrl by remember { mutableStateOf(site.loginUrl) }
    var progress by remember { mutableIntStateOf(0) }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        Surface(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding(),
            color = MaterialTheme.colorScheme.background,
        ) {
            Column(modifier = Modifier.fillMaxSize()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    IconButton(onClick = onDismiss) {
                        Icon(Icons.Filled.Close, contentDescription = "Close browser")
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Sign in to ${site.displayName}",
                            style = MaterialTheme.typography.titleSmall,
                        )
                        Text(
                            text = currentUrl,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    Button(
                        onClick = { onDone(currentUrl) },
                        shape = RoundedCornerShape(18.dp),
                    ) {
                        Icon(Icons.Filled.Check, contentDescription = null, Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Done")
                    }
                }

                if (progress in 1..99) {
                    LinearProgressIndicator(
                        progress = { progress / 100f },
                        modifier = Modifier.fillMaxWidth(),
                    )
                }

                AndroidView(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f),
                    factory = { ctx ->
                        WebView(ctx).apply {
                            val cm = CookieManager.getInstance()
                            cm.setAcceptCookie(true)
                            cm.setAcceptThirdPartyCookies(this, true)
                            settings.javaScriptEnabled = true
                            settings.domStorageEnabled = true
                            settings.userAgentString = CookieFormatter.CHROME_MOBILE_USER_AGENT
                            webViewClient = object : WebViewClient() {
                                override fun onPageFinished(view: WebView?, url: String?) {
                                    if (!url.isNullOrBlank()) currentUrl = url
                                }
                            }
                            webChromeClient = object : WebChromeClient() {
                                override fun onProgressChanged(view: WebView?, newProgress: Int) {
                                    progress = newProgress
                                }
                            }
                            loadUrl(site.loginUrl)
                        }
                    },
                )
            }
        }
    }
}
