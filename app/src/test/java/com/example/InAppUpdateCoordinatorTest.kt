package com.example

import com.example.service.InAppUpdateAction
import com.example.service.InAppUpdatePolicy
import com.example.service.InAppUpdatePolicyInput
import com.example.service.InAppUpdateStatus
import com.example.service.InAppUpdateUiState
import com.google.android.play.core.install.model.InstallStatus
import com.google.android.play.core.install.model.UpdateAvailability
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class InAppUpdateCoordinatorTest {

    @Test
    fun decide_promptsInstallWhenUpdateAlreadyDownloaded() {
        val action = InAppUpdatePolicy.decide(
            InAppUpdatePolicyInput(
                updateAvailability = UpdateAvailability.UPDATE_AVAILABLE,
                installStatus = InstallStatus.DOWNLOADED,
                isFlexibleAllowed = true,
                isImmediateAllowed = true,
                updatePriority = 0,
                stalenessDays = 0
            )
        )
        assertEquals(InAppUpdateAction.PROMPT_COMPLETE_INSTALL, action)
    }

    @Test
    fun decide_resumesImmediateWhenDeveloperTriggeredUpdateInProgress() {
        val action = InAppUpdatePolicy.decide(
            InAppUpdatePolicyInput(
                updateAvailability = UpdateAvailability.DEVELOPER_TRIGGERED_UPDATE_IN_PROGRESS,
                installStatus = InstallStatus.UNKNOWN,
                isFlexibleAllowed = true,
                isImmediateAllowed = true,
                updatePriority = 1,
                stalenessDays = 1
            )
        )
        assertEquals(InAppUpdateAction.START_IMMEDIATE, action)
    }

    @Test
    fun decide_selectsImmediateForHighPriorityOrStaleUpdates() {
        val highPriority = InAppUpdatePolicy.decide(
            InAppUpdatePolicyInput(
                updateAvailability = UpdateAvailability.UPDATE_AVAILABLE,
                installStatus = InstallStatus.UNKNOWN,
                isFlexibleAllowed = true,
                isImmediateAllowed = true,
                updatePriority = InAppUpdatePolicy.IMMEDIATE_PRIORITY_THRESHOLD,
                stalenessDays = 0
            )
        )
        assertEquals(InAppUpdateAction.START_IMMEDIATE, highPriority)

        val stale = InAppUpdatePolicy.decide(
            InAppUpdatePolicyInput(
                updateAvailability = UpdateAvailability.UPDATE_AVAILABLE,
                installStatus = InstallStatus.UNKNOWN,
                isFlexibleAllowed = true,
                isImmediateAllowed = true,
                updatePriority = 0,
                stalenessDays = InAppUpdatePolicy.IMMEDIATE_STALENESS_DAYS
            )
        )
        assertEquals(InAppUpdateAction.START_IMMEDIATE, stale)
    }

    @Test
    fun decide_selectsFlexibleForRoutineUpdatesAndFallsBackToImmediate() {
        val routine = InAppUpdatePolicy.decide(
            InAppUpdatePolicyInput(
                updateAvailability = UpdateAvailability.UPDATE_AVAILABLE,
                installStatus = InstallStatus.UNKNOWN,
                isFlexibleAllowed = true,
                isImmediateAllowed = true,
                updatePriority = 2,
                stalenessDays = 3
            )
        )
        assertEquals(InAppUpdateAction.START_FLEXIBLE, routine)

        val immediateOnly = InAppUpdatePolicy.decide(
            InAppUpdatePolicyInput(
                updateAvailability = UpdateAvailability.UPDATE_AVAILABLE,
                installStatus = InstallStatus.UNKNOWN,
                isFlexibleAllowed = false,
                isImmediateAllowed = true,
                updatePriority = 0,
                stalenessDays = null
            )
        )
        assertEquals(InAppUpdateAction.START_IMMEDIATE, immediateOnly)
    }

    @Test
    fun decide_returnsNoneWhenNoUpdateOrNoAllowedFlow() {
        val notAvailable = InAppUpdatePolicy.decide(
            InAppUpdatePolicyInput(
                updateAvailability = UpdateAvailability.UPDATE_NOT_AVAILABLE,
                installStatus = InstallStatus.UNKNOWN,
                isFlexibleAllowed = true,
                isImmediateAllowed = true,
                updatePriority = 5,
                stalenessDays = 30
            )
        )
        assertEquals(InAppUpdateAction.NONE, notAvailable)

        val neitherAllowed = InAppUpdatePolicy.decide(
            InAppUpdatePolicyInput(
                updateAvailability = UpdateAvailability.UPDATE_AVAILABLE,
                installStatus = InstallStatus.UNKNOWN,
                isFlexibleAllowed = false,
                isImmediateAllowed = false,
                updatePriority = 5,
                stalenessDays = 30
            )
        )
        assertEquals(InAppUpdateAction.NONE, neitherAllowed)
    }

    @Test
    fun downloadProgressPercent_computesClampedIntegerOrNull() {
        assertNull(InAppUpdateUiState(status = InAppUpdateStatus.DOWNLOADING, bytesDownloaded = 100L, totalBytesToDownload = 0L).downloadProgressPercent)
        assertEquals(0, InAppUpdateUiState(bytesDownloaded = -50L, totalBytesToDownload = 1000L).downloadProgressPercent)
        assertEquals(42, InAppUpdateUiState(bytesDownloaded = 420L, totalBytesToDownload = 1000L).downloadProgressPercent)
        assertEquals(100, InAppUpdateUiState(bytesDownloaded = 1500L, totalBytesToDownload = 1000L).downloadProgressPercent)
    }
}
