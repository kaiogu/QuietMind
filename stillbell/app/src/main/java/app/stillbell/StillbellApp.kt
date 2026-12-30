package app.stillbell

import android.app.Application
import android.content.Context
import androidx.datastore.preferences.preferencesDataStoreFile
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.room.Room
import app.stillbell.data.SettingsStore
import app.stillbell.data.SitDatabase
import app.stillbell.data.SitRecorder
import app.stillbell.health.HealthConnect
import app.stillbell.playback.DoNotDisturb
import app.stillbell.playback.SitClient
import app.stillbell.playback.SitControls
import app.stillbell.reminder.Reminder
import java.time.Clock
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

class StillbellApp : Application() {
    val graph by lazy { AppGraph(this) }

    override fun onCreate() {
        super.onCreate()
        // A new process cannot have a sit running, so anything still checkpointed was cut off.
        graph.scope.launch {
            graph.doNotDisturb.end()
            graph.recorder.recover()
            graph.health.sync()
        }
        graph.scope.launch { graph.reminder.followSettings() }
    }
}

val Context.graph: AppGraph get() = (applicationContext as StillbellApp).graph

/** The app's long-lived objects, wired by hand: there are too few of them to need a framework. */
class AppGraph(app: Application) {
    val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    val clock: Clock get() = Clock.systemDefaultZone()

    private val database = Room.databaseBuilder(app, SitDatabase::class.java, "stillbell.db").build()
    val sits = database.sits()

    val settings = SettingsStore(
        PreferenceDataStoreFactory.create { app.preferencesDataStoreFile("settings") },
    )
    val health = HealthConnect(app, sits, settings)
    val recorder = SitRecorder(
        checkpoint = PreferenceDataStoreFactory.create { app.preferencesDataStoreFile("running_sit") },
        dao = sits,
        clock = { clock },
        afterRecording = { scope.launch { health.sync() } },
    )
    val controls: SitControls = SitClient(app)
    val doNotDisturb = DoNotDisturb(app, settings)
    val reminder = Reminder(app, sits, recorder, settings, clock = { clock })
}
