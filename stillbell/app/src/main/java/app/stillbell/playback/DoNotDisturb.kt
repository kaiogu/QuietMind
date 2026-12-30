package app.stillbell.playback

import android.app.AlarmManager
import android.app.AutomaticZenRule
import android.app.NotificationManager
import android.app.NotificationManager.INTERRUPTION_FILTER_ALARMS
import android.app.NotificationManager.INTERRUPTION_FILTER_NONE
import android.app.NotificationManager.INTERRUPTION_FILTER_PRIORITY
import android.content.ComponentName
import android.content.Context
import android.os.Build
import android.os.SystemClock
import android.service.notification.Condition
import android.service.notification.ZenPolicy
import androidx.annotation.ChecksSdkIntAtLeast
import androidx.annotation.RequiresApi
import androidx.core.content.getSystemService
import app.stillbell.MainActivity
import app.stillbell.R
import app.stillbell.data.SettingsStore
import app.stillbell.reminder.AlarmReceiver
import kotlinx.coroutines.flow.first

/**
 * Do Not Disturb while a sit plays.
 *
 * The app adds one rule of its own and switches only that, so whatever else the user has set up stays as it is. Who
 * may still call is up to the user's own settings. Phones older than Android 10 have no such rules and go without.
 */
class DoNotDisturb(private val context: Context, private val settings: SettingsStore) {

    private val notifications = checkNotNull(context.getSystemService<NotificationManager>())
    private val alarms = checkNotNull(context.getSystemService<AlarmManager>())
    private val tidyUp get() = AlarmReceiver.intent(context, AlarmReceiver.TIDY_UP)

    @get:ChecksSdkIntAtLeast(api = Build.VERSION_CODES.Q)
    val isSupported = Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q

    @ChecksSdkIntAtLeast(api = Build.VERSION_CODES.Q)
    fun isAllowed(): Boolean = isSupported && notifications.isNotificationPolicyAccessGranted

    /** Switches it on, if the user wants that, for a sit that has [remainingMs] to go. */
    suspend fun begin(remainingMs: Long) {
        if (!settings.settings.first().doNotDisturb || !isAllowed()) return
        // Should the app die during the sit, this wakes it up to switch Do Not Disturb off again.
        val soonAfter = SystemClock.elapsedRealtime() + remainingMs + MARGIN_MS
        alarms.setAndAllowWhileIdle(AlarmManager.ELAPSED_REALTIME_WAKEUP, soonAfter, tidyUp)
        val id = notifications.automaticZenRules.keys.firstOrNull() ?: notifications.addAutomaticZenRule(newRule())
        switch(id, on = true)
    }

    fun end() {
        if (!isAllowed()) return
        alarms.cancel(tidyUp)
        notifications.automaticZenRules.keys.forEach { switch(it, on = false) }
    }

    /** Whether Do Not Disturb, by whoever's hand, is so strict right now that no bell would be heard. */
    fun silencesBells(): Boolean = when (notifications.currentInterruptionFilter) {
        INTERRUPTION_FILTER_NONE, INTERRUPTION_FILTER_ALARMS -> true
        INTERRUPTION_FILTER_PRIORITY -> Build.VERSION.SDK_INT >= Build.VERSION_CODES.R &&
            notifications.consolidatedNotificationPolicy.priorityCategories and
            NotificationManager.Policy.PRIORITY_CATEGORY_MEDIA == 0
        else -> false
    }

    @RequiresApi(Build.VERSION_CODES.Q)
    private fun switch(id: String, on: Boolean) {
        val rule = notifications.getAutomaticZenRule(id) ?: return
        val state = if (on) Condition.STATE_TRUE else Condition.STATE_FALSE
        val summary = context.getString(R.string.dnd_trigger)
        notifications.setAutomaticZenRuleState(
            id,
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.VANILLA_ICE_CREAM) {
                Condition(rule.conditionId, summary, state, Condition.SOURCE_USER_ACTION)
            } else {
                Condition(rule.conditionId, summary, state)
            },
        )
    }

    @RequiresApi(Build.VERSION_CODES.Q)
    private fun newRule(): AutomaticZenRule {
        val name = context.getString(R.string.app_name)
        val condition = Condition.newId(context).appendPath("sitting").build()
        val settingsPage = ComponentName(context, MainActivity::class.java)
        // The bells are media. Everything not mentioned here follows the user's own settings.
        val policy = ZenPolicy.Builder().allowMedia(true).allowAlarms(true).build()
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.VANILLA_ICE_CREAM) {
            return AutomaticZenRule(name, null, settingsPage, condition, policy, INTERRUPTION_FILTER_PRIORITY, true)
        }
        return AutomaticZenRule.Builder(name, condition)
            .setConfigurationActivity(settingsPage)
            .setZenPolicy(policy)
            .setInterruptionFilter(INTERRUPTION_FILTER_PRIORITY)
            .setIconResId(R.drawable.ic_bowl)
            .setTriggerDescription(context.getString(R.string.dnd_trigger))
            .build()
    }

    private companion object {
        const val MARGIN_MS = 60_000L
    }
}
