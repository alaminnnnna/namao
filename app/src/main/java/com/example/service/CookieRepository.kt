package com.example.service

import android.webkit.CookieManager
import com.example.data.db.AccountCookieDao
import com.example.data.db.AccountCookieEntity
import com.example.data.prefs.SecureTokenStore
import com.example.domain.logic.CookieFormatter
import com.example.domain.logic.UrlExtractor
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.withContext

data class SupportedSitePreset(
    val siteKey: String,
    val displayName: String,
    val loginUrl: String,
    val domainPatterns: List<String>,
)

class CookieRepository(
    private val accountDao: AccountCookieDao,
    private val secureStore: SecureTokenStore,
) {
    val accounts: Flow<List<AccountCookieEntity>> = accountDao.observeAll()

    val presets = listOf(
        SupportedSitePreset(
            siteKey = "youtube",
            displayName = "YouTube",
            loginUrl = "https://accounts.google.com/ServiceLogin?service=youtube",
            domainPatterns = listOf("youtube.com", "youtu.be", "googlevideo.com", "google.com"),
        ),
        SupportedSitePreset(
            siteKey = "instagram",
            displayName = "Instagram",
            loginUrl = "https://www.instagram.com/accounts/login/",
            domainPatterns = listOf("instagram.com", "cdninstagram.com"),
        ),
        SupportedSitePreset(
            siteKey = "facebook",
            displayName = "Facebook",
            loginUrl = "https://m.facebook.com/login/",
            domainPatterns = listOf("facebook.com", "fb.watch", "fbcdn.net"),
        ),
        SupportedSitePreset(
            siteKey = "twitter",
            displayName = "X (Twitter)",
            loginUrl = "https://x.com/i/flow/login",
            domainPatterns = listOf("x.com", "twitter.com", "twimg.com"),
        ),
        SupportedSitePreset(
            siteKey = "tiktok",
            displayName = "TikTok",
            loginUrl = "https://www.tiktok.com/login",
            domainPatterns = listOf("tiktok.com", "tiktokcdn.com"),
        ),
        SupportedSitePreset(
            siteKey = "reddit",
            displayName = "Reddit",
            loginUrl = "https://www.reddit.com/login/",
            domainPatterns = listOf("reddit.com", "redd.it", "v.redd.it"),
        ),
    )

    suspend fun ensurePresetsSeeded() = withContext(Dispatchers.IO) {
        val existing = accountDao.getAll().associateBy { it.siteKey }
        presets.forEach { preset ->
            if (!existing.containsKey(preset.siteKey)) {
                accountDao.upsert(
                    AccountCookieEntity(
                        siteKey = preset.siteKey,
                        displayName = preset.displayName,
                        loginUrl = preset.loginUrl,
                        domainPatterns = preset.domainPatterns.joinToString(","),
                        status = "not_signed_in",
                        cookieCount = 0,
                    ),
                )
            }
        }
    }

    suspend fun saveFromWebView(siteKey: String, currentUrl: String): Int = withContext(Dispatchers.IO) {
        val account = accountDao.getByKey(siteKey) ?: return@withContext 0
        val cookieManager = CookieManager.getInstance()
        cookieManager.flush()

        val domains = account.domainPatterns.split(",").map { it.trim() }.filter { it.isNotEmpty() }
        val urlsToCheck = buildList {
            if (currentUrl.isNotBlank()) add(currentUrl)
            add(account.loginUrl)
            domains.forEach { d -> add("https://$d/") }
        }.distinct()

        val parsedCookies = urlsToCheck.flatMap { url ->
            val raw = cookieManager.getCookie(url).orEmpty()
            val domain = UrlExtractor.extractDomain(url)
            CookieFormatter.parseRawCookieHeader(domain = domain, rawCookieHeader = raw)
        }.distinctBy { "${it.domain}:${it.name}" }

        if (parsedCookies.isEmpty()) return@withContext 0

        val netscapeTxt = CookieFormatter.toNetscapeFile(parsedCookies)
        val header = CookieFormatter.toCookieHeader(parsedCookies)
        secureStore.saveCookieBundle(siteKey, netscapeTxt, header)
        accountDao.upsert(
            account.copy(
                status = "signed_in",
                cookieCount = parsedCookies.size,
                updatedAt = System.currentTimeMillis(),
            ),
        )
        parsedCookies.size
    }

    suspend fun importNetscapeCookies(siteKey: String, netscapeContent: String): Int = withContext(Dispatchers.IO) {
        val account = accountDao.getByKey(siteKey) ?: return@withContext 0
        val parsed = CookieFormatter.parseNetscapeFile(netscapeContent)
        if (parsed.isEmpty()) return@withContext 0

        val header = CookieFormatter.toCookieHeader(parsed)
        secureStore.saveCookieBundle(siteKey, netscapeContent, header)
        accountDao.upsert(
            account.copy(
                status = "signed_in",
                cookieCount = parsed.size,
                updatedAt = System.currentTimeMillis(),
            ),
        )
        parsed.size
    }

    suspend fun addCustomSite(name: String, loginUrl: String): AccountCookieEntity = withContext(Dispatchers.IO) {
        val domain = UrlExtractor.extractDomain(loginUrl)
        val siteKey = "custom_${domain.replace('.', '_')}"
        val entity = AccountCookieEntity(
            siteKey = siteKey,
            displayName = name.ifBlank { domain },
            loginUrl = loginUrl,
            domainPatterns = domain,
            status = "not_signed_in",
            cookieCount = 0,
        )
        accountDao.upsert(entity)
        entity
    }

    suspend fun signOut(siteKey: String) = withContext(Dispatchers.IO) {
        secureStore.deleteCookieBundle(siteKey)
        val account = accountDao.getByKey(siteKey) ?: return@withContext
        accountDao.upsert(
            account.copy(
                status = "not_signed_in",
                cookieCount = 0,
                updatedAt = System.currentTimeMillis(),
            ),
        )
    }

    suspend fun clearAll() = withContext(Dispatchers.IO) {
        val all = accountDao.getAll()
        secureStore.clearAllCookies(all.map { it.siteKey })
        all.forEach { account ->
            accountDao.upsert(
                account.copy(
                    status = "not_signed_in",
                    cookieCount = 0,
                    updatedAt = System.currentTimeMillis(),
                ),
            )
        }
        withContext(Dispatchers.Main) {
            runCatching {
                CookieManager.getInstance().removeAllCookies(null)
                CookieManager.getInstance().flush()
            }
        }
    }

    suspend fun markExpired(siteKey: String) = withContext(Dispatchers.IO) {
        val account = accountDao.getByKey(siteKey) ?: return@withContext
        if (account.status == "signed_in") {
            accountDao.upsert(account.copy(status = "expired", updatedAt = System.currentTimeMillis()))
        }
    }

    suspend fun setAlwaysUseCookies(siteKey: String, enabled: Boolean) = withContext(Dispatchers.IO) {
        val account = accountDao.getByKey(siteKey) ?: return@withContext
        accountDao.upsert(account.copy(alwaysUseCookies = enabled, updatedAt = System.currentTimeMillis()))
    }

    suspend fun findMatchingCookiesForUrl(
        url: String,
        requireAlwaysUseFlag: Boolean = false,
    ): Pair<String, String>? = withContext(Dispatchers.IO) {
        val domain = UrlExtractor.extractDomain(url)
        val accounts = accountDao.getAll().filter {
            it.status == "signed_in" && (!requireAlwaysUseFlag || it.alwaysUseCookies)
        }
        for (account in accounts) {
            val patterns = account.domainPatterns.split(",").map { it.trim().lowercase() }
            if (patterns.any { pattern -> domain == pattern || domain.endsWith(".$pattern") }) {
                val header = secureStore.getCookieHeader(account.siteKey)
                if (!header.isNullOrBlank()) {
                    return@withContext account.displayName to header
                }
            }
        }
        null
    }
}
