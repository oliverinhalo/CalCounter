package app.calcounter.data.health

import android.content.Context
import androidx.health.connect.client.HealthConnectClient
import androidx.health.connect.client.permission.HealthPermission
import androidx.health.connect.client.records.ActiveCaloriesBurnedRecord
import androidx.health.connect.client.records.ExerciseSessionRecord
import androidx.health.connect.client.records.HydrationRecord
import androidx.health.connect.client.records.NutritionRecord
import androidx.health.connect.client.records.TotalCaloriesBurnedRecord
import androidx.health.connect.client.records.WeightRecord
import kotlinx.coroutines.CancellationException

/**
 * What can be exchanged with Health Connect, each switched on by itself.
 *
 * @property needed any one of these makes the link useful, so somebody may allow weight and refuse water.
 * @property extra asked for as well, but the link works without it.
 */
enum class HealthLink(val needed: Set<String>, extra: Set<String> = emptySet()) {
    Meals(setOf(HealthPermission.getWritePermission(NutritionRecord::class))),
    Body(
        setOf(
            HealthPermission.getWritePermission(WeightRecord::class), HealthPermission.getReadPermission(WeightRecord::class),
            HealthPermission.getWritePermission(HydrationRecord::class),
        ),
    ),
    Exercise(
        setOf(HealthPermission.getReadPermission(ExerciseSessionRecord::class)),
        setOf(HealthPermission.getReadPermission(ActiveCaloriesBurnedRecord::class), HealthPermission.getReadPermission(TotalCaloriesBurnedRecord::class)),
    ),
    ;

    val permissions: Set<String> = needed + extra

    fun isAllowed(granted: Set<String>) = needed.any { it in granted }
}

data class HealthState(val isAvailable: Boolean = false, val allowed: Set<HealthLink> = emptySet())

/**
 * The way to Health Connect, which can be missing, updating or closed to this app.
 *
 * @param open gives the client, or null while there is none.
 */
class HealthConnection(private val open: () -> HealthConnectClient?) {
    constructor(context: Context) : this({ if (HealthConnectClient.getSdkStatus(context) == HealthConnectClient.SDK_AVAILABLE) HealthConnectClient.getOrCreate(context) else null })

    fun client(): HealthConnectClient? = open()

    suspend fun granted(): Set<String> {
        val client = client() ?: return emptySet()
        return try {
            client.permissionController.getGrantedPermissions()
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            // Health Connect is a separate process that can be updating or restarting.
            emptySet()
        }
    }

    suspend fun state(): HealthState {
        if (client() == null) return HealthState()
        val granted = granted()
        return HealthState(isAvailable = true, HealthLink.entries.filter { it.isAllowed(granted) }.toSet())
    }
}
