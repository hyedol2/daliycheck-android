package com.dailycheck.app.data

import java.time.LocalDate
import java.util.UUID
import kotlinx.serialization.Serializable

@Serializable
enum class Frequency {
    DAILY,
    WEEKLY
}

@Serializable
enum class ThemePreference {
    SYSTEM,
    LIGHT,
    DARK
}

@Serializable
data class RewardItem(
    val id: String = UUID.randomUUID().toString(),
    val name: String,
    val packageName: String? = null,
    val webUrl: String? = null,
    val frequency: Frequency = Frequency.DAILY,
    val expiryDays: Int = 0,
    val memo: String = "",
    val enabled: Boolean = true,
    val createdOn: String = LocalDate.now().toString()
)

@Serializable
data class CompletionRecord(
    val itemId: String,
    val date: String
)

@Serializable
data class ReminderSettings(
    val enabled: Boolean = false,
    val hour: Int = 20,
    val minute: Int = 0,
    val theme: ThemePreference = ThemePreference.SYSTEM
)

@Serializable
data class AppState(
    val schemaVersion: Int = 1,
    val items: List<RewardItem> = emptyList(),
    val completions: List<CompletionRecord> = emptyList(),
    val settings: ReminderSettings = ReminderSettings()
)

object InitialData {
    fun create(today: LocalDate = LocalDate.now()): AppState {
        val date = today.toString()
        val presets = listOf(
            RewardItem(
                id = "preset-playio",
                name = "플레이오",
                packageName = "com.gna.playio",
                webUrl = "https://play.google.com/store/apps/details?id=com.gna.playio",
                frequency = Frequency.DAILY,
                expiryDays = 30,
                memo = "30일 미접속 소멸 기준을 직접 확인하고 관리하세요.",
                createdOn = date
            ),
            RewardItem(
                id = "preset-cashwalk",
                name = "캐시워크",
                packageName = "com.cashwalk.cashwalk",
                webUrl = "https://play.google.com/store/apps/details?id=com.cashwalk.cashwalk",
                createdOn = date
            ),
            RewardItem(
                id = "preset-google-play-points",
                name = "Google Play 포인트",
                webUrl = "https://play.google.com/store/points",
                memo = "Google Play 포인트 페이지 열기",
                createdOn = date
            ),
            RewardItem(
                id = "preset-naver-pay",
                name = "네이버페이",
                packageName = "com.naverfin.payapp",
                webUrl = "https://new-m.pay.naver.com/",
                memo = "포인트·혜택 확인",
                createdOn = date
            ),
            RewardItem(
                id = "preset-toss",
                name = "토스",
                packageName = "viva.republica.toss",
                webUrl = "https://toss.im/",
                createdOn = date
            ),
            RewardItem(
                id = "preset-olive-young",
                name = "올리브영",
                packageName = "com.oliveyoung",
                webUrl = "https://www.oliveyoung.co.kr/",
                createdOn = date
            ),
            RewardItem(
                id = "preset-coupang",
                name = "쿠팡",
                packageName = "com.coupang.mobile",
                webUrl = "https://m.coupang.com/",
                createdOn = date
            )
        )
        return AppState(items = presets)
    }
}
