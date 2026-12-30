package app.stillbell.health

import android.content.Context
import android.content.Intent
import android.os.RemoteException
import androidx.core.net.toUri
import androidx.health.connect.client.HealthConnectClient
import androidx.health.connect.client.HealthConnectFeatures
import androidx.health.connect.client.feature.ExperimentalMindfulnessSessionApi
import androidx.health.connect.client.permission.HealthPermission
import androidx.health.connect.client.records.MindfulnessSessionRecord
import androidx.health.connect.client.records.metadata.Device
import androidx.health.connect.client.records.metadata.Metadata
import app.stillbell.data.SettingsStore
import app.stillbell.data.Sit
import app.stillbell.data.SitDao
import java.io.IOException
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

enum class HealthStatus {
    /** This phone has no Health Connect, or a version that cannot store mindfulness sessions. */
    Unsupported,

    /** Health Connect has to be installed or updated from the Play Store first. */
    NeedsUpdate,
    Ready,
}

/**
 * Shares finished sits with other health apps through Health Connect, the successor of Google Fit.
 * Write only: the app never reads health data.
 */
@OptIn(ExperimentalMindfulnessSessionApi::class)
class HealthConnect(
    private val context: Context,
    private val dao: SitDao,
    private val settings: SettingsStore,
) {
    private val lock = Mutex()

    val permissions = setOf(HealthPermission.getWritePermission(MindfulnessSessionRecord::class))

    fun status(): HealthStatus = when (HealthConnectClient.getSdkStatus(context)) {
        HealthConnectClient.SDK_AVAILABLE -> {
            val mindfulness = client().features
                .getFeatureStatus(HealthConnectFeatures.FEATURE_MINDFULNESS_SESSION)
            if (mindfulness == HealthConnectFeatures.FEATURE_STATUS_AVAILABLE) {
                HealthStatus.Ready
            } else {
                HealthStatus.Unsupported
            }
        }
        HealthConnectClient.SDK_UNAVAILABLE_PROVIDER_UPDATE_REQUIRED -> HealthStatus.NeedsUpdate
        else -> HealthStatus.Unsupported
    }

    suspend fun isAllowed(): Boolean = status() == HealthStatus.Ready && attempt {
        client().permissionController.getGrantedPermissions().containsAll(permissions)
    } == true

    /**
     * Sends every sit that Health Connect does not have yet. Sits are keyed by their own id, so sending one
     * twice is harmless, and one that fails now goes along with the next.
     */
    suspend fun sync() = lock.withLock {
        if (!settings.settings.first().healthConnect || !isAllowed()) return@withLock
        dao.notInHealthConnect().chunked(BATCH).forEach { sits ->
            attempt {
                client().insertRecords(sits.map(::record))
                dao.markInHealthConnect(sits.map { it.id }, true)
            }
        }
    }

    suspend fun delete(sit: Sit) {
        if (!sit.inHealthConnect || !isAllowed()) return
        attempt {
            client().deleteRecords(MindfulnessSessionRecord::class, emptyList(), listOf(sit.id))
        }
    }

    fun installIntent(): Intent = Intent(Intent.ACTION_VIEW).apply {
        setPackage("com.android.vending")
        data = "market://details?id=$PROVIDER&url=healthconnect%3A%2F%2Fonboarding".toUri()
        putExtra("overlay", true)
        putExtra("callerId", context.packageName)
    }

    private fun client() = HealthConnectClient.getOrCreate(context)

    private fun record(sit: Sit) = MindfulnessSessionRecord(
        startTime = sit.start,
        startZoneOffset = sit.offset,
        endTime = sit.end,
        endZoneOffset = sit.offset,
        metadata = Metadata.activelyRecorded(
            device = Device(type = Device.TYPE_PHONE),
            clientRecordId = sit.id,
        ),
        mindfulnessSessionType = MindfulnessSessionRecord.MINDFULNESS_SESSION_TYPE_MEDITATION,
    )

    /** Health Connect lives in another process and may be missing, updating or rate limiting us. */
    private suspend fun <T> attempt(block: suspend () -> T): T? = try {
        block()
    } catch (_: RemoteException) {
        null
    } catch (_: IOException) {
        null
    } catch (_: SecurityException) {
        null
    } catch (_: IllegalStateException) {
        null
    }

    private companion object {
        const val PROVIDER = "com.google.android.apps.healthdata"
        const val BATCH = 500
    }
}
