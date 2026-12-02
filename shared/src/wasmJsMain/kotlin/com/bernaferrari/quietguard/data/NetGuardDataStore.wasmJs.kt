package com.bernaferrari.quietguard.data

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.core.Preferences
import okio.Path.Companion.toPath

actual fun createPlatformDataStore(): DataStore<Preferences> =
    PreferenceDataStoreFactory.createWithPath(produceFile = { dataStoreFileName.toPath() })

internal actual fun readInitialPreferences(dataStore: DataStore<Preferences>): Preferences? = null
