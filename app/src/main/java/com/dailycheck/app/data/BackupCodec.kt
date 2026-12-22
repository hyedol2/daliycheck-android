package com.dailycheck.app.data

import java.net.URI
import java.time.LocalDate
import kotlinx.serialization.decodeFromString
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

object BackupCodec {
    private val json = Json {
        prettyPrint = true
        encodeDefaults = true
        ignoreUnknownKeys = true
        isLenient = false
        explicitNulls = true
    }

    fun exportState(state: AppState): String = json.encodeToString(state)

    fun importState(raw: String, today: LocalDate = LocalDate.now()): Result<AppState> = runCatching {
        require(raw.isNotBlank()) { "백업 파일이 비어 있습니다." }
        require(raw.length <= 2_000_000) { "백업 파일이 너무 큽니다." }
        val decoded = json.decodeFromString<AppState>(raw)
        sanitize(decoded, today)
    }

    fun sanitize(state: AppState, today: LocalDate = LocalDate.now()): AppState {
        val cleanItems = state.items
            .take(200)
            .mapNotNull { item ->
                val id = item.id.trim().take(128)
                val name = item.name.trim().take(80)
                if (id.isBlank() || name.isBlank()) return@mapNotNull null
                val createdOn = parseDate(item.createdOn)?.toString() ?: today.toString()
                val pkg = item.packageName?.trim()?.take(200)?.takeIf(String::isNotBlank)
                val url = item.webUrl?.trim()?.take(2048)?.takeIf(::isHttpUrl)
                item.copy(
                    id = id,
                    name = name,
                    packageName = pkg,
                    webUrl = url,
                    expiryDays = item.expiryDays.coerceIn(0, 3650),
                    memo = item.memo.take(500),
                    createdOn = createdOn
                )
            }
            .distinctBy(RewardItem::id)

        val validIds = cleanItems.mapTo(hashSetOf(), RewardItem::id)
        val cleanRecords = state.completions
            .asSequence()
            .take(5000)
            .filter { it.itemId in validIds && parseDate(it.date)?.let { date -> !date.isAfter(today) } == true }
            .map { it.copy(date = LocalDate.parse(it.date).toString()) }
            .distinctBy { "${it.itemId}|${it.date}" }
            .toList()

        val settings = state.settings.copy(
            hour = state.settings.hour.coerceIn(0, 23),
            minute = state.settings.minute.coerceIn(0, 59)
        )
        return AppState(
            schemaVersion = 1,
            items = cleanItems,
            completions = cleanRecords,
            settings = settings
        )
    }

    private fun parseDate(value: String): LocalDate? = runCatching { LocalDate.parse(value) }.getOrNull()

    private fun isHttpUrl(value: String): Boolean = runCatching {
        val uri = URI(value)
        (uri.scheme.equals("https", ignoreCase = true) || uri.scheme.equals("http", ignoreCase = true)) &&
            !uri.host.isNullOrBlank()
    }.getOrDefault(false)
}
