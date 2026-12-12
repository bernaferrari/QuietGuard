package com.bernaferrari.quietguard.data

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.MutablePreferences
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import kotlinx.atomicfu.locks.SynchronizedObject
import kotlinx.atomicfu.locks.synchronized
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.launch

class PreferencesRepository(
    private val dataStore: DataStore<Preferences>,
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.Default,
) {
    private val initial = readInitialPreferences(dataStore)
    private var committed = initial?.withProxyFiltering() ?: emptyPreferences()
    private val state = MutableStateFlow(committed)
    private val loadedState = MutableStateFlow(initial != null)
    private val listeners = mutableListOf<(String) -> Unit>()
    private val notifications =
        Channel<Pair<Set<String>, List<(String) -> Unit>>>(Channel.UNLIMITED)
    private val lock = SynchronizedObject()
    private val writes = Channel<Write>(Channel.UNLIMITED)
    private val pending = ArrayDeque<Write>()
    private val saveWarnings = Channel<Unit>(Channel.CONFLATED)
    private val rollbackEvents = MutableSharedFlow<Unit>(
        extraBufferCapacity = 1,
        onBufferOverflow = kotlinx.coroutines.channels.BufferOverflow.DROP_OLDEST,
    )

    private data class Write(
        val mutate: (MutablePreferences) -> Unit,
        val completion: CompletableDeferred<Unit>?,
    )

    private val changeEvents =
        MutableSharedFlow<Set<String>>(
            extraBufferCapacity = 64,
            onBufferOverflow = kotlinx.coroutines.channels.BufferOverflow.DROP_OLDEST,
        )
    // One writer preserves the order in which callers see changes in memory.
    private val scope = CoroutineScope(SupervisorJob() + ioDispatcher)

    val data: StateFlow<Preferences> = state.asStateFlow()
    val isLoaded: StateFlow<Boolean> = loadedState.asStateFlow()
    val changes: SharedFlow<Set<String>> = changeEvents.asSharedFlow()

    /** Failures of fire-and-forget edits. A background failure survives until the UI opens. */
    val unsavedChanges: Flow<Unit> = saveWarnings.receiveAsFlow()
    val rollbacks: SharedFlow<Unit> = rollbackEvents.asSharedFlow()

    val enabledFlow: Flow<Boolean> = data.map { it[KEY_ENABLED] ?: false }.distinctUntilChanged()

    init {
        scope.launch {
            for ((keys, listeners) in notifications) {
                for (key in keys) {
                    for (listener in listeners) {
                        runCatching { listener(key) }
                            .onFailure {
                                println("QuietGuard preference listener failed: ${it.message}")
                            }
                    }
                }
            }
        }
        scope.launch {
            if (initial == null) {
                val stored = dataStore.data.first()
                synchronized(lock) {
                    committed = stored.withProxyFiltering()
                    publishPending()
                    loadedState.value = true
                }
            }
            for (write in writes) {
                val saved = try {
                    dataStore.edit { write.mutate(it) }
                } catch (cancelled: CancellationException) {
                    write.completion?.cancel(cancelled)
                    throw cancelled
                } catch (failure: Exception) {
                    val reverted = synchronized(lock) {
                        val before = state.value
                        pending.removeFirst()
                        publishPending()
                        changedKeys(before, state.value)
                    }
                    if (write.completion != null) {
                        write.completion.completeExceptionally(failure)
                    } else {
                        saveWarnings.trySend(Unit)
                        // Retrying a failed legacy credential migration during every
                        // reload would otherwise keep the tunnel in a restart loop.
                        if (reverted.any { it != PreferenceKeys.ENABLED && !it.startsWith("socks5_") }) {
                            rollbackEvents.tryEmit(Unit)
                        }
                    }
                    continue
                }
                synchronized(lock) {
                    committed = saved
                    pending.removeFirst()
                    // Ordinary changes were already published. Awaited changes become
                    // visible only once the whole transaction has reached disk.
                    if (write.completion != null) publishPending()
                }
                write.completion?.complete(Unit)
            }
        }
    }

    /** Reapply later optimistic edits, preserving even newer changes to the same key. */
    private fun publishPending() {
        val merged = committed.toMutablePreferences()
        pending.forEach { if (it.completion == null) it.mutate(merged) }
        publish(merged.toPreferences())
    }

    fun addListener(listener: (String) -> Unit): () -> Unit {
        synchronized(lock) { listeners.add(listener) }
        return { synchronized(lock) { listeners.remove(listener) } }
    }

    fun getBoolean(key: BooleanPreference): Boolean = getBoolean(key.name, key.default)

    fun getBoolean(name: String, default: Boolean = false): Boolean =
        state.value[booleanPreferencesKey(name)] ?: default

    fun getInt(name: String, default: Int = 0): Int =
        state.value[intPreferencesKey(name)] ?: default

    fun getLong(name: String, default: Long = 0L): Long =
        state.value[longPreferencesKey(name)] ?: default

    fun getFloat(name: String, default: Float = 0f): Float =
        state.value[floatPreferencesKey(name)] ?: default

    fun getString(name: String, default: String? = null): String? =
        state.value[stringPreferencesKey(name)] ?: default

    fun getStringSet(name: String, default: Set<String> = emptySet()): Set<String> =
        state.value[stringSetPreferencesKey(name)] ?: default

    fun putBoolean(key: BooleanPreference, value: Boolean) = putBoolean(key.name, value)

    fun putBoolean(name: String, value: Boolean) = update {
        it[booleanPreferencesKey(name)] = value
    }

    fun putInt(name: String, value: Int) = update { it[intPreferencesKey(name)] = value }

    fun putLong(name: String, value: Long) = update { it[longPreferencesKey(name)] = value }

    fun putFloat(name: String, value: Float) = update { it[floatPreferencesKey(name)] = value }

    fun putString(name: String, value: String?) = update {
        val key = stringPreferencesKey(name)
        if (value == null) {
            it -= key
        } else {
            it[key] = value
        }
    }

    fun putStringSet(name: String, value: Set<String>) = update {
        it[stringSetPreferencesKey(name)] = value
    }

    fun remove(name: String) = update { preferences ->
        preferences.asMap().keys.filter { it.name == name }.forEach { key -> preferences -= key }
    }

    fun removeBoolean(name: String) = update { it -= booleanPreferencesKey(name) }

    fun removeString(name: String) = update { it -= stringPreferencesKey(name) }

    fun removeStringSet(name: String) = update { it -= stringSetPreferencesKey(name) }

    fun keysWithPrefix(prefix: String): Set<String> {
        if (prefix.isBlank()) return state.value.asMap().keys.map { it.name }.toSet()
        return state.value
            .asMap()
            .keys
            .map { it.name }
            .filter { it.startsWith("${prefix}_") }
            .toSet()
    }

    fun putBooleans(values: Map<String, Boolean?>) = update { prefs ->
        for ((name, value) in values) {
            val key = booleanPreferencesKey(name)
            if (value == null) prefs -= key else prefs[key] = value
        }
    }

    fun setAppearance(mode: String) = update { preferences ->
        preferences[stringPreferencesKey(PreferenceKeys.APPEARANCE)] = mode
        val legacy = booleanPreferencesKey("dark_theme")
        if (mode == "auto") preferences -= legacy else preferences[legacy] = mode == "dark"
    }

    suspend fun setEnabled(enabled: Boolean) {
        val completion = CompletableDeferred<Unit>()
        update(completion) { it[KEY_ENABLED] = enabled }
        completion.await()
    }

    internal fun migrateProxyCredentials(encrypted: String) = update { preferences ->
        val key = stringPreferencesKey(PreferenceKeys.SOCKS5_CREDENTIALS)
        if (key !in preferences) preferences[key] = encrypted
        preferences -= stringPreferencesKey("socks5_username")
        preferences -= stringPreferencesKey("socks5_password")
    }

    suspend fun saveNetworkSettings(
        strings: Map<String, String>,
        flags: Map<String, Boolean>,
        encryptedCredentials: String? = null,
    ) {
        val completion = CompletableDeferred<Unit>()
        update(completion) { preferences ->
            val oldAddress = preferences[stringPreferencesKey(PreferenceKeys.SOCKS5_ADDRESS)]
            val oldPort = preferences[stringPreferencesKey(PreferenceKeys.SOCKS5_PORT)]
            strings.forEach { (name, value) ->
                val key = stringPreferencesKey(name)
                if (value.isBlank()) preferences -= key else preferences[key] = value.trim()
            }
            // Credentials belong to one endpoint. Evaluate this inside the disk transaction
            // so another save cannot change the address between the check and the write.
            val endpointChanged =
                oldAddress != preferences[stringPreferencesKey(PreferenceKeys.SOCKS5_ADDRESS)] ||
                    oldPort != preferences[stringPreferencesKey(PreferenceKeys.SOCKS5_PORT)]
            if (encryptedCredentials != null || endpointChanged) {
                // An explicit empty marker prevents restoring removed legacy credentials.
                preferences[stringPreferencesKey(PreferenceKeys.SOCKS5_CREDENTIALS)] =
                    encryptedCredentials.orEmpty()
                preferences -= stringPreferencesKey("socks5_username")
                preferences -= stringPreferencesKey("socks5_password")
            }
            flags.forEach { (name, value) ->
                preferences[booleanPreferencesKey(name)] = value
            }
        }
        completion.await()
    }

    private fun update(
        completion: CompletableDeferred<Unit>? = null,
        mutator: (MutablePreferences) -> Unit,
    ) {
        val write = Write(
            mutate = { preferences ->
                mutator(preferences)
                if (preferences[KEY_PROXY] == true) preferences[KEY_FILTER] = true
            },
            completion = completion,
        )
        synchronized(lock) {
            if (completion == null) {
                val updated = state.value.toMutablePreferences()
                write.mutate(updated)
                if (loadedState.value && pending.isEmpty() && updated == state.value) return
                publish(updated.toPreferences())
            }
            pending.addLast(write)
            check(writes.trySend(write).isSuccess)
        }
    }

    // Repair legacy configurations immediately, before the service constructs its first tunnel.
    private fun Preferences.withProxyFiltering(): Preferences =
        if (this[KEY_PROXY] == true && this[KEY_FILTER] != true) {
            toMutablePreferences().apply { this[KEY_FILTER] = true }.toPreferences()
        } else this

    private fun publish(next: Preferences) {
        val keys = changedKeys(state.value, next)
        state.value = next
        if (keys.isNotEmpty()) {
            changeEvents.tryEmit(keys)
            val snapshot = synchronized(lock) { listeners.toList() }
            if (snapshot.isNotEmpty()) notifications.trySend(keys to snapshot)
        }
    }

    fun changedKeys(old: Preferences, new: Preferences): Set<String> {
        val before = old.asMap()
        val after = new.asMap()
        return (before.keys + after.keys)
            .filterTo(mutableSetOf()) { before[it] != after[it] }
            .mapTo(mutableSetOf()) { it.name }
    }

    companion object {
        private val KEY_FILTER = booleanPreferencesKey(PreferenceKeys.FILTER)
        private val KEY_PROXY = booleanPreferencesKey(PreferenceKeys.SOCKS5_ENABLED.name)
        private val KEY_ENABLED = booleanPreferencesKey(PreferenceKeys.ENABLED)

        fun namespaced(prefix: String, key: String): String =
            if (prefix.isBlank()) key else "${prefix}_${key}"

        fun uidKey(prefix: String, uid: Int): String = namespaced(prefix, uid.toString())
    }
}
