package com.example

import android.app.Application
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.data.PureLockDatabase
import com.example.data.PureLockPreferences
import com.example.data.PureLockRepository
import com.example.service.AppLockProfile
import com.example.ui.ShieldDomainDelegate
import com.example.ui.VaultDomainDelegate
import org.junit.After
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class VaultAndShieldDelegatesTest {

    private lateinit var db: PureLockDatabase
    private lateinit var repository: PureLockRepository
    private lateinit var app: Application

    @Before
    fun setup() {
        app = ApplicationProvider.getApplicationContext()
        db = Room.inMemoryDatabaseBuilder(app, PureLockDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        val prefs = PureLockPreferences(app)
        repository = PureLockRepository(
            app,
            db.appLockDao(),
            db.intruderDao(),
            db.logDao(),
            db.scheduleRuleDao(),
            db.encryptedVaultDao(),
            db.userSettingDao(),
            prefs
        )
    }

    @After
    fun tearDown() {
        db.close()
    }

    @Test
    fun shieldDomainDelegate_profileAndAppToggle_functionsCorrectly() {
        val delegate = ShieldDomainDelegate(
            repository = repository,
            coroutineScope = kotlinx.coroutines.CoroutineScope(kotlinx.coroutines.Dispatchers.Unconfined)
        )

        assertNotNull(delegate.allApps.value)
        assertEquals(0, delegate.activeLockedAppsCount.value)

        var planComputed = false
        delegate.applyAppLockProfile(AppLockProfile.BANKING) { plan, _ ->
            planComputed = true
            assertNotNull(plan)
        }
        assertTrue("Profile plan callback must execute", planComputed)
    }
}
