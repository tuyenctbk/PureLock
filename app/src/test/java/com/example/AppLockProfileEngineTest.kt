package com.example

import com.example.data.model.LockedAppEntity
import com.example.service.AppLockProfile
import com.example.service.AppLockProfileEngine
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AppLockProfileEngineTest {

    private fun sampleInstalledApps(initialLockedPackages: Set<String> = emptySet()): List<LockedAppEntity> {
        return listOf(
            LockedAppEntity(packageName = "com.bank.chase", appName = "Chase", category = "FINANCIAL", isLocked = initialLockedPackages.contains("com.bank.chase")),
            LockedAppEntity(packageName = "com.pay.venmo", appName = "Venmo", category = "FINANCIAL", isLocked = initialLockedPackages.contains("com.pay.venmo")),
            LockedAppEntity(packageName = "com.chat.whatsapp", appName = "WhatsApp", category = "SOCIAL", isLocked = initialLockedPackages.contains("com.chat.whatsapp")),
            LockedAppEntity(packageName = "com.android.settings", appName = "Settings", category = "SYSTEM", isLocked = initialLockedPackages.contains("com.android.settings")),
            LockedAppEntity(packageName = "com.video.youtube", appName = "YouTube", category = "MEDIA", isLocked = initialLockedPackages.contains("com.video.youtube")),
            LockedAppEntity(packageName = "com.game.chess", appName = "Chess", category = "GAMES", isLocked = initialLockedPackages.contains("com.game.chess")),
            LockedAppEntity(packageName = "com.notes.other", appName = "Notes", category = "OTHER", isLocked = initialLockedPackages.contains("com.notes.other"))
        )
    }

    @Test
    fun bankingProfile_locksOnlyFinancialApps() {
        val apps = sampleInstalledApps(setOf("com.video.youtube"))
        val plan = AppLockProfileEngine.computeProfilePlan(AppLockProfile.BANKING, apps)

        assertEquals(2, plan.totalLockedAfter)
        assertEquals(2, plan.newlyLockedCount)
        assertEquals(1, plan.newlyUnlockedCount)
        assertTrue(plan.targetLockMap["com.bank.chase"] == true)
        assertTrue(plan.targetLockMap["com.pay.venmo"] == true)
        assertFalse(plan.targetLockMap["com.chat.whatsapp"] == true)
        assertFalse(plan.targetLockMap["com.video.youtube"] == true)
    }

    @Test
    fun socialProfile_locksFinancialAndSocialApps() {
        val apps = sampleInstalledApps()
        val plan = AppLockProfileEngine.computeProfilePlan(AppLockProfile.SOCIAL, apps)

        assertEquals(3, plan.totalLockedAfter)
        assertEquals(3, plan.newlyLockedCount)
        assertEquals(0, plan.newlyUnlockedCount)
        assertTrue(plan.targetLockMap["com.bank.chase"] == true)
        assertTrue(plan.targetLockMap["com.pay.venmo"] == true)
        assertTrue(plan.targetLockMap["com.chat.whatsapp"] == true)
        assertFalse(plan.targetLockMap["com.android.settings"] == true)
    }

    @Test
    fun guestModeProfile_leavesOnlyMediaAndGamesUnlocked() {
        val apps = sampleInstalledApps()
        val plan = AppLockProfileEngine.computeProfilePlan(AppLockProfile.GUEST_MODE, apps)

        assertEquals(5, plan.totalLockedAfter)
        assertTrue(plan.targetLockMap["com.bank.chase"] == true)
        assertTrue(plan.targetLockMap["com.chat.whatsapp"] == true)
        assertTrue(plan.targetLockMap["com.android.settings"] == true)
        assertTrue(plan.targetLockMap["com.notes.other"] == true)
        assertFalse(plan.targetLockMap["com.video.youtube"] == true)
        assertFalse(plan.targetLockMap["com.game.chess"] == true)
    }

    @Test
    fun lockdownProfile_locksAllAppsAndDetectActiveProfileMatchesAccurately() {
        val allLocked = sampleInstalledApps(
            setOf(
                "com.bank.chase",
                "com.pay.venmo",
                "com.chat.whatsapp",
                "com.android.settings",
                "com.video.youtube",
                "com.game.chess",
                "com.notes.other"
            )
        )
        assertEquals(AppLockProfile.LOCKDOWN, AppLockProfileEngine.detectActiveProfile(allLocked))

        val guestLocked = sampleInstalledApps(
            setOf("com.bank.chase", "com.pay.venmo", "com.chat.whatsapp", "com.android.settings", "com.notes.other")
        )
        assertEquals(AppLockProfile.GUEST_MODE, AppLockProfileEngine.detectActiveProfile(guestLocked))

        val socialLocked = sampleInstalledApps(setOf("com.bank.chase", "com.pay.venmo", "com.chat.whatsapp"))
        assertEquals(AppLockProfile.SOCIAL, AppLockProfileEngine.detectActiveProfile(socialLocked))

        val bankingLocked = sampleInstalledApps(setOf("com.bank.chase", "com.pay.venmo"))
        assertEquals(AppLockProfile.BANKING, AppLockProfileEngine.detectActiveProfile(bankingLocked))

        val customSelection = sampleInstalledApps(setOf("com.bank.chase", "com.game.chess"))
        assertNull(AppLockProfileEngine.detectActiveProfile(customSelection))
    }

    @Test
    fun captureLockSnapshot_preservesExactOriginalStateForUndo() {
        val original = sampleInstalledApps(setOf("com.chat.whatsapp", "com.notes.other"))
        val snapshot = AppLockProfileEngine.captureLockSnapshot(original)

        assertEquals(original.size, snapshot.size)
        assertEquals(true, snapshot["com.chat.whatsapp"])
        assertEquals(true, snapshot["com.notes.other"])
        assertEquals(false, snapshot["com.bank.chase"])
        assertEquals(false, snapshot["com.game.chess"])
    }
}
