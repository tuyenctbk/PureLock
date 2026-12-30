package com.example.service

import com.example.data.model.LockedAppEntity

/**
 * Curated 1-tap App Shield lock profiles that apply predictable, reversible app protection sets.
 */
enum class AppLockProfile {
    /** Locks all FINANCIAL apps (banking, wallets, payments). */
    BANKING,

    /** Locks all SOCIAL and FINANCIAL apps (messages, social feeds, banking). */
    SOCIAL,

    /** Locks everything except MEDIA and GAMES — ideal when lending your phone to a friend or child. */
    GUEST_MODE,

    /** Locks 100% of installed apps for maximum immediate security. */
    LOCKDOWN
}

data class AppLockProfilePlan(
    val profile: AppLockProfile,
    val targetLockMap: Map<String, Boolean>,
    val newlyLockedCount: Int,
    val newlyUnlockedCount: Int,
    val totalLockedAfter: Int
)

/**
 * Pure offline App Lock Profile calculator & active-preset detector.
 */
object AppLockProfileEngine {

    fun shouldLockAppForProfile(profile: AppLockProfile, app: LockedAppEntity): Boolean {
        val cat = app.category.uppercase()
        return when (profile) {
            AppLockProfile.BANKING -> cat == "FINANCIAL"
            AppLockProfile.SOCIAL -> cat == "SOCIAL" || cat == "FINANCIAL"
            AppLockProfile.GUEST_MODE -> cat != "MEDIA" && cat != "GAMES"
            AppLockProfile.LOCKDOWN -> true
        }
    }

    fun computeProfilePlan(
        profile: AppLockProfile,
        apps: List<LockedAppEntity>
    ): AppLockProfilePlan {
        val targetMap = LinkedHashMap<String, Boolean>(apps.size)
        var newlyLocked = 0
        var newlyUnlocked = 0
        var totalLocked = 0

        for (app in apps) {
            val targetLocked = shouldLockAppForProfile(profile, app)
            targetMap[app.packageName] = targetLocked
            if (targetLocked) totalLocked++
            if (targetLocked && !app.isLocked) newlyLocked++
            if (!targetLocked && app.isLocked) newlyUnlocked++
        }

        return AppLockProfilePlan(
            profile = profile,
            targetLockMap = targetMap,
            newlyLockedCount = newlyLocked,
            newlyUnlockedCount = newlyUnlocked,
            totalLockedAfter = totalLocked
        )
    }

    /**
     * Captures the current lock state per package so a profile change can be undone in 1 tap.
     */
    fun captureLockSnapshot(apps: List<LockedAppEntity>): Map<String, Boolean> {
        return apps.associate { it.packageName to it.isLocked }
    }

    /**
     * Returns the matching [AppLockProfile] if the current lock state matches a curated preset
     * (prioritizing the most specific preset when categories overlap), or null for custom sets.
     */
    fun detectActiveProfile(apps: List<LockedAppEntity>): AppLockProfile? {
        if (apps.isEmpty()) return null
        val priorityOrder = listOf(
            AppLockProfile.LOCKDOWN,
            AppLockProfile.GUEST_MODE,
            AppLockProfile.SOCIAL,
            AppLockProfile.BANKING
        )
        return priorityOrder.firstOrNull { profile ->
            val plan = computeProfilePlan(profile, apps)
            plan.totalLockedAfter > 0 &&
                plan.newlyLockedCount == 0 &&
                plan.newlyUnlockedCount == 0
        }
    }
}
