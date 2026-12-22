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

/** What can be exchanged with Health Connect. One of [usefulWithAnyOf] is enough: somebody may allow weight and refuse water. */
enum class HealthLink(private val usefulWithAnyOf: Set<String>, alsoAskedFor: Set<String> = emptySet()) {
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

    val permissions: Set<String> = usefulWithAnyOf + alsoAskedFor

    fun isAllowed(granted: Set<String>) = usefulWithAnyOf.any { it in granted }
}

data class HealthState(val isAvailable: Boolean = false, val allowed: Set<HealthLink> = emptySet())

class HealthConnection(private val clientOrNull: () -> HealthConnectClient?) {
    constructor(context: Context) : this({ if (HealthConnectClient.getSdkStatus(context) == HealthConnectClient.SDK_AVAILABLE) HealthConnectClient.getOrCreate(context) else null })

    fun client(): HealthConnectClient? = clientOrNull()

    suspend fun granted(): Set<String> {
        val client = client() ?: return emptySet()
        return try {
            client.permissionController.getGrantedPermissions()
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            // Health Connect is a process of its own, which can be updating or restarting.
            emptySet()
        }
    }

    suspend fun state(): HealthState {
        if (client() == null) return HealthState()
        val granted = granted()
        return HealthState(isAvailable = true, HealthLink.entries.filter { it.isAllowed(granted) }.toSet())
    }
}
