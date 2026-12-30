package app.stillbell

import android.content.Intent
import app.stillbell.playback.SitService
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf

@RunWith(RobolectricTestRunner::class)
class SitServiceTest {
    @Test
    fun `leaves when the system brings it back without a sit`() {
        val service = Robolectric.buildService(SitService::class.java).create()
        service.get().onStartCommand(Intent(), 0, 1)
        assertFalse(shadowOf(service.get()).isStoppedBySelf)
        service.get().onStartCommand(null, 0, 2)
        assertTrue(shadowOf(service.get()).isStoppedBySelf)
        service.destroy()
    }
}
