package org.openminimal.launcher.widget

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import java.io.IOException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

/**
 * Widget persistence in its own [DataStore], separate from launcher settings, so a settings reset
 * can never forget which host ids this launcher owns. Every mutation is one atomic read-modify-write.
 */
class WidgetStore(private val dataStore: DataStore<Preferences>) {

    val snapshots: Flow<WidgetStoreSnapshot> = dataStore.data
        .catch { if (it is IOException) emit(emptyPreferences()) else throw it }
        .map { it.toSnapshot() }

    suspend fun read(): WidgetStoreSnapshot = snapshots.first()

    /** Applies [transform] atomically and returns the stored result. */
    suspend fun update(transform: (WidgetStoreSnapshot) -> WidgetStoreSnapshot): WidgetStoreSnapshot {
        var written = WidgetStoreSnapshot()
        dataStore.edit { prefs ->
            written = transform(prefs.toSnapshot()).copy(initialized = true)
            prefs.write(written)
        }
        return written
    }

    private object Keys {
        const val SCHEMA = 1
        val schema = intPreferencesKey("widget_schema")
        val placements = stringPreferencesKey("widget_placements")
        val pending = stringPreferencesKey("widget_pending")
        val doomed = stringPreferencesKey("widget_doomed")
        val restored = stringPreferencesKey("widget_restored")
        val nextRestoredId = intPreferencesKey("widget_restored_next_id")
    }

    private fun Preferences.toSnapshot(): WidgetStoreSnapshot {
        val restored = WidgetCodec.decodeRestoredSetup(this[Keys.restored])
        return WidgetStoreSnapshot(
            placements = WidgetCodec.decodePlacements(this[Keys.placements]),
            pending = WidgetCodec.decodePending(this[Keys.pending]),
            doomed = WidgetCodec.decodeIds(this[Keys.doomed]),
            initialized = this[Keys.schema] != null,
            restoredSetup = restored,
            // A store written before the counter existed still has ids 1..n in use.
            nextRestoredEntryId = maxOf(this[Keys.nextRestoredId] ?: 1, restored.nextFreeEntryId),
        )
    }

    private fun androidx.datastore.preferences.core.MutablePreferences.write(s: WidgetStoreSnapshot) {
        this[Keys.schema] = Keys.SCHEMA
        this[Keys.placements] = WidgetCodec.encodePlacements(s.placements)
        val pending = s.pending
        if (pending != null) this[Keys.pending] = WidgetCodec.encodePending(pending) else remove(Keys.pending)
        this[Keys.doomed] = WidgetCodec.encodeIds(s.doomed)
        if (s.restoredSetup.actions.isNotEmpty() || s.restoredSetup.builtInMissed > 0) {
            this[Keys.restored] = WidgetCodec.encodeRestoredSetup(s.restoredSetup)
        } else {
            remove(Keys.restored)
        }
        // Outlives the set itself: ids are never reused, even after every entry was settled or dismissed.
        val nextId = maxOf(s.nextRestoredEntryId, s.restoredSetup.nextFreeEntryId)
        if (nextId > 1) this[Keys.nextRestoredId] = nextId else remove(Keys.nextRestoredId)
    }
}
