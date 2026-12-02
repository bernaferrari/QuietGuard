package com.bernaferrari.quietguard

import android.content.Context
import android.content.pm.ApplicationInfo
import android.content.pm.PackageInfo
import android.content.res.XmlResourceParser
import android.os.Build
import android.os.Process
import android.util.Log
import com.bernaferrari.quietguard.data.PreferenceKeys
import com.bernaferrari.quietguard.data.PreferencesRepository
import com.bernaferrari.quietguard.data.preferences
import com.bernaferrari.quietguard.platform.NetGuardPlatform
import com.bernaferrari.quietguard.ui.components.clearAppIconCache
import com.bernaferrari.quietguard.shared.R
import java.text.Collator
import java.util.Locale
import org.xmlpull.v1.XmlPullParser

class Rule private constructor(info: PackageInfo, context: Context) {
    var visible = true
        private set

    @JvmField var uid: Int = 0

    @JvmField var packageName: String? = null

    @JvmField var icon: Int = 0

    @JvmField var name: String? = null

    @JvmField var version: String? = null

    @JvmField var system: Boolean = false

    @JvmField var internet: Boolean = false

    @JvmField var enabled: Boolean = false

    @JvmField var pkg: Boolean = true

    @JvmField var wifi_default: Boolean = false

    @JvmField var other_default: Boolean = false

    @JvmField var screen_wifi_default: Boolean = false

    @JvmField var screen_other_default: Boolean = false

    @JvmField var roaming_default: Boolean = false

    @JvmField var wifi_blocked: Boolean = false

    @JvmField var other_blocked: Boolean = false

    @JvmField var screen_wifi: Boolean = false

    @JvmField var screen_other: Boolean = false

    @JvmField var roaming: Boolean = false

    @JvmField var lockdown: Boolean = false

    @JvmField var apply: Boolean = true

    @JvmField var notify: Boolean = true

    @JvmField var relateduids: Boolean = false

    @JvmField var related: Array<String>? = null

    @JvmField var hosts: Long = 0

    @JvmField var changed: Boolean = false

    @JvmField var expanded: Boolean = false

    init {
        val appInfo = requireNotNull(info.applicationInfo)
        val packageNameValue = info.packageName
        uid = appInfo.uid
        packageName = packageNameValue
        icon = appInfo.icon
        version = info.versionName
        val appId = appInfo.uid % 100000
        when {
            packageNameValue == "root" && appId == 0 -> {
                name = context.getString(R.string.title_root)
                system = true
                internet = true
                enabled = true
                pkg = false
            }

            packageNameValue == "android.media" && appId == 1013 -> {
                name = context.getString(R.string.title_mediaserver)
                system = true
                internet = true
                enabled = true
                pkg = false
            }

            packageNameValue == "android.multicast" && appId == 1020 -> {
                name = "MulticastDNSResponder"
                system = true
                internet = true
                enabled = true
                pkg = false
            }

            packageNameValue == "android.gps" && appId == 1021 -> {
                name = context.getString(R.string.title_gpsdaemon)
                system = true
                internet = true
                enabled = true
                pkg = false
            }

            packageNameValue == "android.dns" && appId == 1051 -> {
                name = context.getString(R.string.title_dnsdaemon)
                system = true
                internet = true
                enabled = true
                pkg = false
            }

            packageNameValue == "nobody" && appId == 9999 -> {
                name = context.getString(R.string.title_nobody)
                system = true
                internet = true
                enabled = true
                pkg = false
            }

            else -> {
                name = getLabel(info, context)
                system = isSystem(packageNameValue, context)
                internet = hasInternet(packageNameValue, context)
                enabled = isEnabled(info, context)
            }
        }
    }

    private fun updateChanged(
        default_wifi: Boolean,
        default_other: Boolean,
        default_roaming: Boolean,
    ) {
        changed =
            wifi_blocked != default_wifi ||
                other_blocked != default_other ||
                (wifi_blocked && screen_wifi != screen_wifi_default) ||
                (other_blocked && screen_other != screen_other_default) ||
                ((!other_blocked || screen_other) && roaming != default_roaming) ||
                hosts > 0 ||
                lockdown ||
                !apply
    }

    override fun toString(): String {
        return name ?: ""
    }

    companion object {
        private const val TAG = "NetGuard.Rule"

        private val cacheLock = Any()
        private var cachePackageInfo: List<PackageInfo>? = null
        private val cacheLabel = HashMap<PackageInfo, String>()
        private val cacheSystem = HashMap<String, Boolean>()
        private val cacheInternet = HashMap<String, Boolean>()
        private val cacheEnabled = HashMap<PackageInfo, Boolean>()

        private fun getPackages(context: Context): List<PackageInfo> {
            if (cachePackageInfo == null) {
                val pm = context.packageManager
                cachePackageInfo = pm.getInstalledPackages(0)
            }
            return ArrayList(cachePackageInfo ?: emptyList())
        }

        private fun getLabel(info: PackageInfo, context: Context): String {
            if (!cacheLabel.containsKey(info)) {
                val pm = context.packageManager
                val label = info.applicationInfo?.loadLabel(pm)?.toString() ?: ""
                cacheLabel[info] = label
            }
            return cacheLabel[info] ?: ""
        }

        private fun isSystem(packageName: String, context: Context): Boolean {
            if (!cacheSystem.containsKey(packageName)) {
                cacheSystem[packageName] = NetGuardPlatform.ruleHelpers.isSystem(packageName)
            }
            return cacheSystem[packageName] ?: false
        }

        private fun hasInternet(packageName: String, context: Context): Boolean {
            if (!cacheInternet.containsKey(packageName)) {
                cacheInternet[packageName] = NetGuardPlatform.ruleHelpers.hasInternet(packageName)
            }
            return cacheInternet[packageName] ?: false
        }

        private fun isEnabled(info: PackageInfo, context: Context): Boolean {
            if (!cacheEnabled.containsKey(info)) {
                cacheEnabled[info] = NetGuardPlatform.ruleHelpers.isEnabled(info.packageName)
            }
            return cacheEnabled[info] ?: false
        }

        @JvmStatic
        fun clearCache() {
            Log.i(TAG, "Clearing cache")
            synchronized(cacheLock) {
                cachePackageInfo = null
                cacheLabel.clear()
                cacheSystem.clear()
                cacheInternet.clear()
                cacheEnabled.clear()
                clearAppIconCache()
            }
        }

        @JvmStatic
        fun getRules(all: Boolean, context: Context, refresh: Boolean = false): List<Rule> {
            synchronized(cacheLock) {
                if (refresh) clearCache()
                val default_wifi = context.preferences().getBoolean(PreferenceKeys.WHITELIST_WIFI)
                val default_other = context.preferences().getBoolean(PreferenceKeys.WHITELIST_OTHER)
                var default_screen_wifi = context.preferences().getBoolean("screen_wifi", false)
                var default_screen_other = context.preferences().getBoolean("screen_other", false)
                val default_roaming = context.preferences().getBoolean("whitelist_roaming", true)

                val manage_system = context.preferences().getBoolean("manage_system", false)
                val screen_on = context.preferences().getBoolean(PreferenceKeys.SCREEN_ON)
                val show_user = context.preferences().getBoolean("show_user", true)
                val show_system = context.preferences().getBoolean("show_system", false)
                val show_nointernet = context.preferences().getBoolean("show_nointernet", true)
                val show_disabled = context.preferences().getBoolean("show_disabled", true)

                default_screen_wifi = default_screen_wifi && screen_on
                default_screen_other = default_screen_other && screen_on

                val pre_wifi_blocked = HashMap<String, Boolean>()
                val pre_other_blocked = HashMap<String, Boolean>()
                val pre_roaming = HashMap<String, Boolean>()
                val pre_related = HashMap<String, Array<String>>()
                val pre_system = HashMap<String, Boolean>()
                try {
                    val xml: XmlResourceParser = context.resources.getXml(R.xml.predefined)
                    var eventType = xml.eventType
                    while (eventType != XmlPullParser.END_DOCUMENT) {
                        if (eventType == XmlPullParser.START_TAG) {
                            when (xml.name) {
                                "wifi" -> {
                                    val pkg = xml.getAttributeValue(null, "package")
                                    val pblocked =
                                        xml.getAttributeBooleanValue(null, "blocked", false)
                                    pre_wifi_blocked[pkg] = pblocked
                                }

                                "other" -> {
                                    val pkg = xml.getAttributeValue(null, "package")
                                    val pblocked =
                                        xml.getAttributeBooleanValue(null, "blocked", false)
                                    val proaming =
                                        xml.getAttributeBooleanValue(
                                            null,
                                            "roaming",
                                            default_roaming,
                                        )
                                    pre_other_blocked[pkg] = pblocked
                                    pre_roaming[pkg] = proaming
                                }

                                "relation" -> {
                                    val pkg = xml.getAttributeValue(null, "package")
                                    val rel =
                                        xml.getAttributeValue(null, "related")
                                            .split(",")
                                            .toTypedArray()
                                    pre_related[pkg] = rel
                                }

                                "type" -> {
                                    val pkg = xml.getAttributeValue(null, "package")
                                    val system = xml.getAttributeBooleanValue(null, "system", true)
                                    pre_system[pkg] = system
                                }
                            }
                        }
                        eventType = xml.next()
                    }
                } catch (ex: Throwable) {
                    Log.e(TAG, ex.toString() + "\n" + Log.getStackTraceString(ex))
                }

                val listRules = ArrayList<Rule>()
                val listPI = getPackages(context).toMutableList()

                val userId = Process.myUid() / 100000

                val root =
                    PackageInfo().apply {
                        packageName = "root"
                        versionName = Build.VERSION.RELEASE
                        applicationInfo =
                            ApplicationInfo().apply {
                                uid = 0
                                icon = 0
                            }
                    }
                listPI.add(root)

                val media =
                    PackageInfo().apply {
                        packageName = "android.media"
                        versionName = Build.VERSION.RELEASE
                        applicationInfo =
                            ApplicationInfo().apply {
                                uid = 1013 + userId * 100000
                                icon = 0
                            }
                    }
                listPI.add(media)

                val mdr =
                    PackageInfo().apply {
                        packageName = "android.multicast"
                        versionName = Build.VERSION.RELEASE
                        applicationInfo =
                            ApplicationInfo().apply {
                                uid = 1020 + userId * 100000
                                icon = 0
                            }
                    }
                listPI.add(mdr)

                val gps =
                    PackageInfo().apply {
                        packageName = "android.gps"
                        versionName = Build.VERSION.RELEASE
                        applicationInfo =
                            ApplicationInfo().apply {
                                uid = 1021 + userId * 100000
                                icon = 0
                            }
                    }
                listPI.add(gps)

                val dns =
                    PackageInfo().apply {
                        packageName = "android.dns"
                        versionName = Build.VERSION.RELEASE
                        applicationInfo =
                            ApplicationInfo().apply {
                                uid = 1051 + userId * 100000
                                icon = 0
                            }
                    }
                listPI.add(dns)

                val nobody =
                    PackageInfo().apply {
                        packageName = "nobody"
                        versionName = Build.VERSION.RELEASE
                        applicationInfo =
                            ApplicationInfo().apply {
                                uid = 9999
                                icon = 0
                            }
                    }
                listPI.add(nobody)

                val hostCounts = AndroidFirewallDatabase.getInstance(context).getHostCounts()
                val packagesByUid = listPI.groupBy { it.applicationInfo?.uid }
                for (info in listPI) {
                    try {
                        val appInfo = info.applicationInfo ?: continue
                        if (appInfo.uid == Process.myUid()) continue

                        val rule = Rule(info, context)

                        if (pre_system.containsKey(info.packageName)) {
                            rule.system = pre_system[info.packageName] == true
                        }
                        if (appInfo.uid == Process.myUid()) rule.system = true

                        rule.visible =
                            (if (rule.system) show_system else show_user) &&
                                (show_nointernet || rule.internet) &&
                                (show_disabled || rule.enabled)
                        if (all || rule.visible) {
                            rule.wifi_default = pre_wifi_blocked[info.packageName] ?: default_wifi
                            rule.other_default =
                                pre_other_blocked[info.packageName] ?: default_other
                            rule.screen_wifi_default = default_screen_wifi
                            rule.screen_other_default = default_screen_other
                            rule.roaming_default = pre_roaming[info.packageName] ?: default_roaming

                            val packageName = info.packageName
                            rule.wifi_blocked =
                                (!(rule.system && !manage_system) &&
                                    context
                                        .preferences()
                                        .getBoolean(
                                            PreferencesRepository.namespaced("wifi", packageName),
                                            rule.wifi_default,
                                        ))
                            rule.other_blocked =
                                (!(rule.system && !manage_system) &&
                                    context
                                        .preferences()
                                        .getBoolean(
                                            PreferencesRepository.namespaced("other", packageName),
                                            rule.other_default,
                                        ))
                            rule.screen_wifi =
                                context
                                    .preferences()
                                    .getBoolean(
                                        PreferencesRepository.namespaced(
                                            "screen_wifi",
                                            packageName,
                                        ),
                                        rule.screen_wifi_default,
                                    ) && screen_on
                            rule.screen_other =
                                context
                                    .preferences()
                                    .getBoolean(
                                        PreferencesRepository.namespaced(
                                            "screen_other",
                                            packageName,
                                        ),
                                        rule.screen_other_default,
                                    ) && screen_on
                            rule.roaming =
                                context
                                    .preferences()
                                    .getBoolean(
                                        PreferencesRepository.namespaced("roaming", packageName),
                                        rule.roaming_default,
                                    )
                            rule.lockdown =
                                context
                                    .preferences()
                                    .getBoolean(
                                        PreferencesRepository.namespaced("lockdown", packageName),
                                        false,
                                    )

                            rule.apply =
                                context
                                    .preferences()
                                    .getBoolean(
                                        PreferencesRepository.namespaced("apply", packageName),
                                        true,
                                    )
                            rule.notify =
                                context
                                    .preferences()
                                    .getBoolean(
                                        PreferencesRepository.namespaced("notify", packageName),
                                        true,
                                    )

                            val listPkg = ArrayList<String>()
                            if (pre_related.containsKey(info.packageName)) {
                                listPkg.addAll(
                                    pre_related[info.packageName]?.toList() ?: emptyList()
                                )
                            }
                            for (pi in packagesByUid[rule.uid].orEmpty()) {
                                if (pi.packageName != rule.packageName) {
                                    rule.relateduids = true
                                    listPkg.add(pi.packageName)
                                }
                            }
                            rule.related = listPkg.toTypedArray()

                            rule.hosts = hostCounts[rule.uid] ?: 0
                            rule.updateChanged(default_wifi, default_other, default_roaming)

                            listRules.add(rule)
                        }
                    } catch (ex: Throwable) {
                        Log.e(TAG, ex.toString() + "\n" + Log.getStackTraceString(ex))
                    }
                }

                val collator =
                    Collator.getInstance(Locale.getDefault()).apply {
                        strength = Collator.SECONDARY
                    }

                val sort = context.preferences().getString("sort", "name")
                if (sort == "uid") {
                    listRules.sortWith { rule, other ->
                        when {
                            rule.uid < other.uid -> -1
                            rule.uid > other.uid -> 1
                            else -> {
                                val i = collator.compare(rule.name, other.name)
                                if (i == 0) {
                                    (rule.packageName ?: "").compareTo(other.packageName ?: "")
                                } else {
                                    i
                                }
                            }
                        }
                    }
                } else {
                    listRules.sortWith { rule, other ->
                        if (all || rule.changed == other.changed) {
                            val i = collator.compare(rule.name, other.name)
                            if (i == 0) {
                                (rule.packageName ?: "").compareTo(other.packageName ?: "")
                            } else {
                                i
                            }
                        } else {
                            if (rule.changed) -1 else 1
                        }
                    }
                }

                return listRules
            }
        }
    }
}
