package com.bernaferrari.quietguard.data

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.mutablePreferencesOf
import androidx.datastore.preferences.core.stringPreferencesKey
import java.io.File
import java.io.IOException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.take
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PreferencesRepositoryTest {
    @Test
    fun namespacedKeyUsesPrefix() {
        assertEquals("wifi_42", PreferencesRepository.namespaced("wifi", "42"))
        assertEquals("enabled", PreferencesRepository.namespaced("", "enabled"))
    }

    @Test
    fun uidKeyUsesIntString() {
        assertEquals("notify_1000", PreferencesRepository.uidKey("notify", 1000))
    }

    @Test
    fun gettersReflectWrittenValues() {
        runBlocking {
            val repository = createRepository()
            repository.putBoolean("filter", true)
            repository.putInt("delay", 5)
            repository.putString("theme", "blue")
            repository.putStringSet("wifi_home", setOf("home", "office"))
            assertTrue(repository.getBoolean("filter"))
            assertEquals(5, repository.getInt("delay"))
            assertEquals("blue", repository.getString("theme"))
            assertEquals(setOf("home", "office"), repository.getStringSet("wifi_home"))
            repository.setEnabled(true)
            assertTrue(repository.getBoolean("enabled"))
        }
    }

    @Test
    fun startupReadsPersistedEnabledStateBeforeReturning() = runBlocking {
        val store = createDataStore()
        store.edit { it[booleanPreferencesKey("enabled")] = true }

        val repository = PreferencesRepository(store)

        assertTrue(repository.isLoaded.value)
        assertTrue(repository.getBoolean("enabled"))
    }

    @Test
    fun writesKeepDiskAndMemoryInSubmissionOrder() = runBlocking {
        val store = createDataStore()
        val repository = PreferencesRepository(store)

        repository.putBoolean("enabled", true)
        assertTrue(repository.getBoolean("enabled"))
        repository.setEnabled(false)

        assertFalse(repository.getBoolean("enabled"))
        assertEquals(false, store.data.first()[booleanPreferencesKey("enabled")])
    }

    @Test
    fun defaultPolicyAllowsAppsUntilRulesAreConfigured() {
        val repository = createRepository()
        assertFalse(repository.getBoolean(PreferenceKeys.WHITELIST_WIFI))
        assertFalse(repository.getBoolean(PreferenceKeys.WHITELIST_OTHER))
        assertTrue(repository.getBoolean(PreferenceKeys.FILTER_UDP))
    }

    @Test
    fun changesEmitsUpdatedKeyNames() {
        runBlocking {
            val repository = createRepository()
            val changes =
                async(start = CoroutineStart.UNDISPATCHED) {
                    repository.changes.take(2).toList()
                }
            repository.putString("theme", "teal")
            repository.putString("theme", "blue")
            assertEquals(List(2) { setOf("theme") }, withTimeout(2_000) { changes.await() })
        }
    }

    @Test
    fun changedKeysDetectsAddUpdateAndRemove() {
        val repository = createRepository()
        val empty = emptyPreferences()
        val withTheme = mutablePreferencesOf(stringPreferencesKey("theme") to "teal")
        val updated = mutablePreferencesOf(stringPreferencesKey("theme") to "blue")

        assertEquals(setOf("theme"), repository.changedKeys(empty, withTheme))
        assertEquals(setOf("theme"), repository.changedKeys(withTheme, updated))
        assertEquals(setOf("theme"), repository.changedKeys(withTheme, empty))
    }

    @Test
    fun networkSettingsSaveCommitsOneAtomicPreferenceUpdate() = runBlocking {
        val repository = createRepository()
        repository.putString("dns2", "old")
        val changes =
            async(start = CoroutineStart.UNDISPATCHED) {
                repository.changes.take(1).toList()
            }

        repository.saveNetworkSettings(
            strings = mapOf("dns" to " 1.1.1.1 ", "dns2" to ""),
            flags = mapOf("filter" to true, "socks5_enabled" to true),
        )

        assertEquals(
            listOf(setOf("dns", "dns2", "filter", "socks5_enabled")),
            withTimeout(2_000) { changes.await() },
        )
        assertEquals("1.1.1.1", repository.getString("dns"))
        assertEquals(null, repository.getString("dns2"))
        assertTrue(repository.getBoolean("filter"))
        assertTrue(repository.getBoolean("socks5_enabled"))
    }

    @Test
    fun keysWithPrefixReturnsMatchingNames() {
        runBlocking {
            val repository = createRepository()
            repository.putBoolean("wifi_com.example", true)
            repository.putBoolean("wifi_com.other", false)
            repository.putBoolean("other_com.example", true)

            withTimeout(2_000) {
                repository.data.first { prefs ->
                    prefs.asMap().keys.count { it.name.startsWith("wifi_") } == 2
                }
            }

            assertEquals(
                setOf("wifi_com.example", "wifi_com.other"),
                repository.keysWithPrefix("wifi"),
            )
        }
    }

    @Test
    fun typedRemovalHandlesStoredAndMissingPreferences() {
        runBlocking {
            val repository = createRepository()
            repository.putBoolean("lockdown_app", true)
            repository.putString("dark_theme", "dark")

            withTimeout(2_000) {
                repository.data.first { prefs ->
                    prefs[booleanPreferencesKey("lockdown_app")] == true &&
                        prefs[stringPreferencesKey("dark_theme")] == "dark"
                }
            }

            repository.removeBoolean("lockdown_app")
            repository.removeString("dark_theme")
            repository.removeBoolean("missing_boolean")

            withTimeout(2_000) {
                repository.data.first { prefs ->
                    booleanPreferencesKey("lockdown_app") !in prefs &&
                        stringPreferencesKey("dark_theme") !in prefs
                }
            }

            assertFalse(repository.getBoolean("lockdown_app"))
            assertEquals(null, repository.getString("dark_theme"))
        }
    }

    @Test
    fun failedRuleEditRollsBackWarnsAndAllowsRetry() = runBlocking {
        val store = FailFirstEdit(createDataStore())
        val repository = PreferencesRepository(store)
        val rollback = async(start = CoroutineStart.UNDISPATCHED) { repository.rollbacks.first() }
        val rule = "wifi_com.example"
        repository.putBoolean(rule, true)
        assertTrue(repository.getBoolean(rule))
        store.release.complete(Unit)
        withTimeout(5_000) {
            rollback.await()
            repository.unsavedChanges.first()
        }
        assertFalse(repository.getBoolean(rule))

        repository.putBoolean(rule, true)
        repository.setEnabled(true) // Drain earlier edits.
        assertEquals(true, store.data.first()[booleanPreferencesKey(rule)])
    }

    @Test
    fun failedEditPreservesQueuedChangesIncludingRepeatedValue() = runBlocking {
        val store = FailFirstEdit(createDataStore())
        val repository = PreferencesRepository(store)
        repository.putBoolean("lockdown", true)
        repository.putBoolean("lockdown", true)
        repository.putString("theme", "blue")
        store.release.complete(Unit)
        withTimeout(5_000) { repository.unsavedChanges.first() }
        assertTrue(repository.getBoolean("lockdown"))
        assertEquals("blue", repository.getString("theme"))
        repository.setEnabled(true)
        assertEquals(repository.data.value, store.data.first())
    }

    @Test
    fun failedNetworkTransactionNeverPublishesPartialProxySettings() = runBlocking {
        val disk = createDataStore()
        val address = stringPreferencesKey(PreferenceKeys.SOCKS5_ADDRESS)
        val credentials = stringPreferencesKey(PreferenceKeys.SOCKS5_CREDENTIALS)
        disk.edit {
            it[address] = "192.0.2.1"
            it[credentials] = "old ciphertext"
        }
        val store = FailFirstEdit(disk)
        val repository = PreferencesRepository(store)
        val submitted = async(start = CoroutineStart.UNDISPATCHED) {
            runCatching {
                repository.saveNetworkSettings(
                    strings = mapOf(address.name to "192.0.2.2"),
                    flags = mapOf(PreferenceKeys.SOCKS5_ENABLED.name to true),
                    encryptedCredentials = "new ciphertext",
                )
            }
        }
        assertEquals(disk.data.first(), repository.data.value)
        store.release.complete(Unit)
        assertTrue(withTimeout(5_000) { submitted.await() }.exceptionOrNull() is IOException)
        assertEquals(disk.data.first(), repository.data.value)
        assertEquals("old ciphertext", repository.getString(credentials.name))
        assertEquals("192.0.2.1", repository.getString(address.name))
    }

    @Test
    fun legacyProxyRequiresFilteringUntilProxyIsDisabled() = runBlocking {
        val store = createDataStore()
        val proxy = booleanPreferencesKey(PreferenceKeys.SOCKS5_ENABLED.name)
        val filter = booleanPreferencesKey(PreferenceKeys.FILTER)
        store.edit {
            it[proxy] = true
            it[filter] = false
        }
        val repository = PreferencesRepository(store)
        assertTrue(repository.getBoolean(filter.name))
        repository.putBoolean(filter.name, false)
        repository.setEnabled(true)
        assertEquals(true, store.data.first()[filter])
        repository.saveNetworkSettings(emptyMap(), mapOf(proxy.name to false))
        repository.putBoolean(filter.name, false)
        repository.setEnabled(false)
        assertEquals(false, store.data.first()[filter])
    }

    @Test
    fun credentialsAndEndpointCommitTogetherAndRemovalCannotReviveLegacyValues() = runBlocking {
        val store = createDataStore()
        store.edit {
            it[stringPreferencesKey("socks5_username")] = "user"
            it[stringPreferencesKey("socks5_password")] = "pass"
        }
        val repository = PreferencesRepository(store)
        val key = PreferenceKeys.SOCKS5_CREDENTIALS
        repository.saveNetworkSettings(
            mapOf(PreferenceKeys.SOCKS5_ADDRESS to "192.0.2.1"),
            mapOf(PreferenceKeys.SOCKS5_ENABLED.name to true),
            encryptedCredentials = "ciphertext",
        )
        assertEquals("ciphertext", repository.getString(key))
        assertEquals(null, repository.getString("socks5_username"))
        assertEquals(null, repository.getString("socks5_password"))
        assertTrue(repository.getBoolean(PreferenceKeys.FILTER))
        repository.saveNetworkSettings(emptyMap(), emptyMap(), encryptedCredentials = "")
        repository.migrateProxyCredentials("stale ciphertext")
        repository.setEnabled(true)
        assertEquals("", store.data.first()[stringPreferencesKey(key)])
    }

    @Test
    fun credentialsStayOnTheirOwnProxyEndpoint() = runBlocking {
        val repository = createRepository()
        val address = PreferenceKeys.SOCKS5_ADDRESS
        val port = PreferenceKeys.SOCKS5_PORT
        val key = PreferenceKeys.SOCKS5_CREDENTIALS
        val server = mapOf(address to "192.0.2.1", port to "1080")
        repository.saveNetworkSettings(server, emptyMap(), "original")
        repository.saveNetworkSettings(server + ("dns" to "192.0.2.2"), emptyMap())
        assertEquals("original", repository.getString(key))
        repository.saveNetworkSettings(mapOf(port to "1081"), emptyMap())
        assertEquals("", repository.getString(key))
        repository.saveNetworkSettings(server, emptyMap(), "replacement")
        assertEquals("replacement", repository.getString(key))
        repository.saveNetworkSettings(mapOf(address to "192.0.2.3"), emptyMap())
        assertEquals("", repository.getString(key))
    }

    private class FailFirstEdit(private val store: DataStore<Preferences>) :
        DataStore<Preferences> by store {
        val release = CompletableDeferred<Unit>()
        private var fail = true

        override suspend fun updateData(
            transform: suspend (Preferences) -> Preferences,
        ): Preferences {
            if (fail) {
                fail = false
                release.await()
                throw IOException("Simulated write failure")
            }
            return store.updateData(transform)
        }
    }

    private fun createRepository() = PreferencesRepository(createDataStore())

    private fun createDataStore():
        androidx.datastore.core.DataStore<androidx.datastore.preferences.core.Preferences> {
        val file = File.createTempFile("prefs", ".preferences_pb")
        return PreferenceDataStoreFactory.create(produceFile = { file })
    }
}
