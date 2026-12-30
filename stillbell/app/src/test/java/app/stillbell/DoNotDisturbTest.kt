package app.stillbell

import android.app.AlarmManager
import android.app.Application
import android.app.NotificationManager
import android.service.notification.Condition
import androidx.core.content.getSystemService
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import app.stillbell.data.SettingsStore
import app.stillbell.playback.DoNotDisturb
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowNotificationManager
import org.robolectric.util.ReflectionHelpers

/** Android 15 turned the rules into modes, so this runs on a version before that and one after. */
@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class, sdk = [34, 36])
class DoNotDisturbTest {
    @get:Rule
    val folder = TemporaryFolder()

    private val app = RuntimeEnvironment.getApplication()
    private val system = checkNotNull(app.getSystemService<NotificationManager>())
    private val alarms = shadowOf(app.getSystemService<AlarmManager>())
    private lateinit var settings: SettingsStore

    private fun TestScope.doNotDisturb(): DoNotDisturb {
        settings = SettingsStore(
            PreferenceDataStoreFactory.create(scope = backgroundScope) { folder.root.resolve("s.preferences_pb") },
        )
        return DoNotDisturb(app, settings)
    }

    // Only Android 15 and newer can be asked for this.
    private fun stateOf(rule: String): Int? = ReflectionHelpers
        .getStaticField<Map<String, Condition>>(ShadowNotificationManager::class.java, "automaticZenRuleStates")[rule]
        ?.state

    @Test
    fun `is there for the sit only, and does not pile up rules`() = runTest {
        val dnd = doNotDisturb()
        shadowOf(system).setNotificationPolicyAccessGranted(true)
        settings.setDoNotDisturb(true)
        repeat(3) {
            dnd.begin(60_000)
            val id = system.automaticZenRules.keys.single()
            assertEquals(Condition.STATE_TRUE, stateOf(id))
            assertEquals("a way back if the app dies", 1, alarms.scheduledAlarms.size)
            dnd.end()
            assertEquals(Condition.STATE_FALSE, stateOf(id))
            assertEquals(0, alarms.scheduledAlarms.size)
        }
    }

    @Test
    fun `does nothing unless it is both wanted and allowed`() = runTest {
        val dnd = doNotDisturb()
        settings.setDoNotDisturb(true)
        dnd.begin(60_000)
        dnd.end()
        shadowOf(system).setNotificationPolicyAccessGranted(true)
        settings.setDoNotDisturb(false)
        dnd.begin(60_000)
        dnd.end()
        assertTrue(system.automaticZenRules.isEmpty())
        assertEquals(0, alarms.scheduledAlarms.size)
    }

    @Test
    fun `notices when the bells would not be heard`() = runTest {
        val dnd = doNotDisturb()
        shadowOf(system).setNotificationPolicyAccessGranted(true)
        assertFalse(dnd.silencesBells())
        system.setInterruptionFilter(NotificationManager.INTERRUPTION_FILTER_NONE)
        assertTrue(dnd.silencesBells())
        system.setInterruptionFilter(NotificationManager.INTERRUPTION_FILTER_ALARMS)
        assertTrue(dnd.silencesBells())
    }

    @Test
    @Config(sdk = [28])
    fun `phones without rules are left alone`() = runTest {
        val dnd = doNotDisturb()
        shadowOf(system).setNotificationPolicyAccessGranted(true)
        settings.setDoNotDisturb(true)
        dnd.begin(60_000)
        dnd.end()
        assertFalse(dnd.isSupported)
        assertEquals(0, alarms.scheduledAlarms.size)
    }
}
