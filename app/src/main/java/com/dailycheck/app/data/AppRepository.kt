package com.dailycheck.app.data

import android.content.Context
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import java.time.LocalDate
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

val Context.dailyCheckStore by preferencesDataStore(name = "dailycheck_state")
private val STATE_KEY = stringPreferencesKey("app_state_json")

class AppRepository(context: Context) {
    private val store = context.applicationContext.dailyCheckStore

    val state: Flow<AppState> = store.data.map { preferences ->
        val raw = preferences[STATE_KEY]
        if (raw.isNullOrBlank()) {
            InitialData.create()
        } else {
            BackupCodec.importState(raw).getOrElse { InitialData.create() }
        }
    }

    suspend fun current(): AppState = state.first()

    suspend fun ensureInitialized() {
        store.edit { preferences ->
            if (preferences[STATE_KEY].isNullOrBlank()) {
                preferences[STATE_KEY] = BackupCodec.exportState(InitialData.create())
            }
        }
    }

    suspend fun update(transform: (AppState) -> AppState) {
        store.edit { preferences ->
            val current = preferences[STATE_KEY]?.let { BackupCodec.importState(it).getOrNull() }
                ?: InitialData.create()
            preferences[STATE_KEY] = BackupCodec.exportState(BackupCodec.sanitize(transform(current)))
        }
    }

    suspend fun replace(state: AppState) {
        val clean = BackupCodec.sanitize(state)
        store.edit { preferences -> preferences[STATE_KEY] = BackupCodec.exportState(clean) }
    }

    suspend fun updateReminder(settings: ReminderSettings) {
        update { it.copy(settings = settings) }
    }

    suspend fun saveItem(item: RewardItem) {
        update { current ->
            val exists = current.items.any { it.id == item.id }
            val nextItems = if (exists) current.items.map { if (it.id == item.id) item else it } else current.items + item
            current.copy(items = nextItems)
        }
    }

    suspend fun deleteItem(itemId: String) {
        update { current ->
            current.copy(
                items = current.items.filterNot { it.id == itemId },
                completions = current.completions.filterNot { it.itemId == itemId }
            )
        }
    }

    suspend fun setCompletion(itemId: String, date: LocalDate, completed: Boolean) {
        update { current ->
            val item = current.items.firstOrNull { it.id == itemId } ?: return@update current
            current.copy(
                completions = com.dailycheck.app.logic.DailyCheckLogic.toggleCompletion(
                    item, current.completions, date, completed
                )
            )
        }
    }
}
