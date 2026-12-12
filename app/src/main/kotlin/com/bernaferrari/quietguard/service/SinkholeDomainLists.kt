package com.bernaferrari.quietguard.service

import android.content.Context
import android.util.Log
import com.bernaferrari.quietguard.data.PreferenceKeys
import com.bernaferrari.quietguard.data.PreferencesRepository
import java.io.File

/** Thread-safe cache for the hosts and malware domain lists used by the packet policy. */
internal class SinkholeDomainLists(
    private val context: Context,
    private val prefs: PreferencesRepository,
) {
    private val blockedHosts = HashSet<String>()
    private var lastHostsModified = 0L

    @Synchronized
    fun refreshHosts() =
        reload(
            enabled = prefs.getBoolean(PreferenceKeys.FILTER) && prefs.getBoolean("use_hosts", false),
            file = File(context.filesDir, HOSTS_FILE),
            target = blockedHosts,
            previousModified = lastHostsModified,
            setModified = { lastHostsModified = it },
            description = "Hosts",
        )

    @Synchronized
    fun isBlocked(domain: String): Boolean =
        domain.trimEnd('.').lowercase(java.util.Locale.ROOT) in blockedHosts

    @Synchronized fun blockedCount(): Int = blockedHosts.size

    @Synchronized
    fun clear() {
        blockedHosts.clear()
    }

    private fun reload(
        enabled: Boolean,
        file: File,
        target: HashSet<String>,
        previousModified: Long,
        setModified: (Long) -> Unit,
        description: String,
    ) {
        if (!enabled || !file.exists() || !file.canRead()) {
            Log.i(TAG, "$description file use=$enabled exists=${file.exists()}")
            target.clear()
            return
        }
        val modified = file.lastModified()
        if (modified == previousModified && target.isNotEmpty()) {
            Log.i(TAG, "$description file unchanged")
            return
        }
        val domains =
            DomainListLoader.load(file) { line ->
                Log.i(TAG, "Invalid ${description.lowercase()} file line: $line")
            }
                ?: run {
                    Log.e(TAG, "Unable to read ${description.lowercase()} file")
                    return
                }
        target.clear()
        target.addAll(domains)
        setModified(modified)
        Log.i(TAG, "${domains.size} ${description.lowercase()} read")
    }

    private companion object {
        const val TAG = "NetGuard.Service"
        const val HOSTS_FILE = "hosts.txt"
    }
}
