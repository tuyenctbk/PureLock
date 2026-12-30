package com.example.ui

import com.example.data.PureLockRepository
import com.example.data.model.LockedAppEntity
import com.example.data.model.ScheduleRuleEntity
import com.example.service.AppLockProfile
import com.example.service.AppLockProfileEngine
import com.example.service.AppLockProfilePlan
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

/**
 * Modular domain delegate for App Shield, lock profiles, schedules, and app package sync.
 */
class ShieldDomainDelegate(
    private val repository: PureLockRepository,
    private val coroutineScope: CoroutineScope
) {
    val allApps: StateFlow<List<LockedAppEntity>> = repository.allLockedApps
        .stateIn(
            scope = coroutineScope,
            started = SharingStarted.WhileSubscribed(5000),
            initialValue = emptyList()
        )

    val activeLockedAppsCount: StateFlow<Int> = repository.activeLockedApps
        .map { it.size }
        .stateIn(
            scope = coroutineScope,
            started = SharingStarted.WhileSubscribed(5000),
            initialValue = 0
        )

    val scheduleRules: StateFlow<List<ScheduleRuleEntity>> = repository.scheduleRules
        .stateIn(
            scope = coroutineScope,
            started = SharingStarted.WhileSubscribed(5000),
            initialValue = emptyList()
        )

    private val _isSyncingApps = MutableStateFlow(false)
    val isSyncingApps: StateFlow<Boolean> = _isSyncingApps.asStateFlow()

    fun syncInstalledApps(onComplete: (Int) -> Unit = {}) {
        coroutineScope.launch {
            _isSyncingApps.value = true
            try {
                val removed = repository.syncInstalledAppsWithDevice()
                onComplete(removed)
            } finally {
                _isSyncingApps.value = false
            }
        }
    }

    fun toggleAppLock(packageName: String, currentIsLocked: Boolean) {
        coroutineScope.launch {
            repository.toggleLockState(packageName, currentIsLocked)
        }
    }

    fun setAllAppsLockState(isLocked: Boolean) {
        coroutineScope.launch {
            repository.setAllAppsLockState(isLocked)
        }
    }

    fun applyAppLockProfile(
        profile: AppLockProfile,
        onApplied: (AppLockProfilePlan, Map<String, Boolean>) -> Unit = { _, _ -> }
    ) {
        val currentApps = allApps.value
        val previousSnapshot = AppLockProfileEngine.captureLockSnapshot(currentApps)
        val plan = AppLockProfileEngine.computeProfilePlan(profile, currentApps)
        coroutineScope.launch {
            repository.applyAppLockStates(
                targetLockMap = plan.targetLockMap,
                auditAction = "APP_LOCK_PROFILE_${profile.name}",
                auditDetails = "Applied ${profile.name} profile (${plan.totalLockedAfter} apps locked, +${plan.newlyLockedCount}/-${plan.newlyUnlockedCount})."
            )
            onApplied(plan, previousSnapshot)
        }
    }

    fun restoreAppLockSnapshot(snapshot: Map<String, Boolean>) {
        if (snapshot.isEmpty()) return
        coroutineScope.launch {
            repository.applyAppLockStates(
                targetLockMap = snapshot,
                auditAction = "APP_LOCK_PROFILE_UNDO",
                auditDetails = "Restored previous app lock selection (${snapshot.count { it.value }} apps locked)."
            )
        }
    }

    fun triggerImmediateLockAll() {
        coroutineScope.launch {
            repository.setAllAppsLockState(true)
            repository.logSecurityEvent("IMMEDIATE_LOCK_TRIGGERED", "Immediate Lock executed for all apps")
        }
    }

    fun addScheduleRule(rule: ScheduleRuleEntity) {
        coroutineScope.launch {
            repository.addScheduleRule(rule)
        }
    }

    fun deleteScheduleRule(id: Long) {
        coroutineScope.launch {
            repository.deleteScheduleRule(id)
        }
    }

    fun toggleScheduleRule(id: Long, isEnabled: Boolean) {
        coroutineScope.launch {
            repository.toggleScheduleRule(id, isEnabled)
        }
    }

    fun resetUnlockStats() {
        coroutineScope.launch {
            repository.resetUnlockCounts()
        }
    }
}
