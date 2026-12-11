package com.vamshi.field.ui.update

import com.google.android.play.core.install.model.InstallStatus
import com.google.android.play.core.install.model.UpdateAvailability
import org.junit.Assert.assertEquals
import org.junit.Test

class UpdateBannerStateTest {

    private fun state(
        availability: Int? = UpdateAvailability.UPDATE_AVAILABLE,
        flexibleAllowed: Boolean = true,
        installStatus: Int? = InstallStatus.UNKNOWN,
        bytes: Long = 0,
        total: Long = 0,
        dismissed: Boolean = false
    ) = bannerStateFor(availability, flexibleAllowed, installStatus, bytes, total, dismissed)

    @Test
    fun `offers an update Play says is available`() {
        assertEquals(UpdateBannerState.Available, state())
    }

    @Test
    fun `stays hidden when Play has not answered`() {
        // Offline, installed from GitHub, or a debug build: appUpdateInfo fails and stays null.
        assertEquals(UpdateBannerState.Hidden, state(availability = null, installStatus = null))
    }

    @Test
    fun `stays hidden when no update or flexible not allowed`() {
        assertEquals(UpdateBannerState.Hidden, state(availability = UpdateAvailability.UPDATE_NOT_AVAILABLE))
        assertEquals(UpdateBannerState.Hidden, state(flexibleAllowed = false))
    }

    @Test
    fun `later hides the offer`() {
        assertEquals(UpdateBannerState.Hidden, state(dismissed = true))
    }

    @Test
    fun `shows download progress`() {
        assertEquals(
            UpdateBannerState.Downloading(0.25f),
            state(installStatus = InstallStatus.DOWNLOADING, bytes = 25, total = 100)
        )
        assertEquals(UpdateBannerState.Downloading(null), state(installStatus = InstallStatus.PENDING))
    }

    @Test
    fun `a finished download asks for a restart even after later`() {
        assertEquals(
            UpdateBannerState.ReadyToInstall,
            state(installStatus = InstallStatus.DOWNLOADED, dismissed = true)
        )
    }
}
