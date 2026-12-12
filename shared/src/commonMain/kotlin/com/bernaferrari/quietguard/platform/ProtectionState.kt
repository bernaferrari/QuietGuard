package com.bernaferrari.quietguard.platform

import com.bernaferrari.quietguard.domain.AppliedPolicy
import kotlinx.atomicfu.locks.SynchronizedObject
import kotlinx.atomicfu.locks.synchronized
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

enum class ProtectionState {
    Off,
    Updating,
    Active,
    Paused,
    NeedsAttention,
}

/**
 * Process-only enforcement state. Unlike the durable enabled preference, this is owned by the
 * live service instance and never survives a process restart.
 */
object ProtectionStateReporter {
    private val lock = SynchronizedObject()
    private var ownerToken = 0L
    private val mutableState = MutableStateFlow(ProtectionState.Off)
    val state: StateFlow<ProtectionState> = mutableState.asStateFlow()

    private val mutablePolicy = MutableStateFlow<AppliedPolicy?>(null)
    val policy = mutablePolicy.asStateFlow()

    fun claimOwner(): Long =
        synchronized(lock) {
            ownerToken += 1
            mutablePolicy.value = null
            mutableState.value = ProtectionState.Off
            ownerToken
        }

    fun publish(owner: Long, state: ProtectionState, policy: AppliedPolicy? = null) {
        synchronized(lock) {
            if (owner == ownerToken) {
                mutablePolicy.value = if (state == ProtectionState.Active) policy else null
                mutableState.value = state
            }
        }
    }

    /** Terminally retires a service owner without waiting for tunnel/native teardown. */
    fun retire(owner: Long) {
        synchronized(lock) {
            if (owner == ownerToken) {
                ownerToken += 1
                mutablePolicy.value = null
                mutableState.value = ProtectionState.Off
            }
        }
    }

    /** Demo/store hosts have no VPN service; publishing here intentionally supersedes any owner. */
    fun publishSimulated(state: ProtectionState) {
        synchronized(lock) {
            ownerToken += 1
            mutablePolicy.value = null
            mutableState.value = state
        }
    }
}

/** Opt-in simulation hook used only by non-production fixture hosts. */
object PlatformRuntime {
    var demoModeOverride = false
}
