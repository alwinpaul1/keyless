package com.infiniteants.keyless

import com.google.android.play.core.install.model.UpdateAvailability.DEVELOPER_TRIGGERED_UPDATE_IN_PROGRESS
import com.google.android.play.core.install.model.UpdateAvailability.UPDATE_AVAILABLE
import com.google.android.play.core.install.model.UpdateAvailability.UPDATE_NOT_AVAILABLE
import com.infiniteants.keyless.Updates.Offer.OPTIONAL
import com.infiniteants.keyless.Updates.Offer.REQUIRED
import org.junit.Assert.assertEquals
import org.junit.Test

class UpdatesTest {
    private fun offer(
        availability: Int = UPDATE_AVAILABLE, allowed: Boolean = true, priority: Int = 2,
        available: Int = 6, current: Int = 5, offered: Int = 0,
    ) = Updates.offer(availability, allowed, priority, available, current, offered)

    @Test fun `an optional update is offered once per version`() {
        assertEquals(OPTIONAL, offer())
        assertEquals(null, offer(offered = 6))
        assertEquals(OPTIONAL, offer(available = 7, offered = 6))
    }

    @Test fun `a required update is shown every time`() {
        assertEquals(REQUIRED, offer(priority = 5))
        assertEquals(REQUIRED, offer(priority = 5, offered = 6))
        assertEquals(REQUIRED, offer(DEVELOPER_TRIGGERED_UPDATE_IN_PROGRESS, allowed = false, priority = 5, offered = 6))
    }

    @Test fun `nothing is shown when there is nothing to install`() {
        assertEquals(null, offer(UPDATE_NOT_AVAILABLE, priority = 5))
        assertEquals(null, offer(allowed = false, priority = 5))
        assertEquals(null, offer(DEVELOPER_TRIGGERED_UPDATE_IN_PROGRESS, priority = 5, available = 5))
    }
}
