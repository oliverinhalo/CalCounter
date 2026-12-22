package app.calcounter

import androidx.health.connect.client.HealthConnectClient
import androidx.health.connect.client.PermissionController
import androidx.health.connect.client.aggregate.AggregationResult
import androidx.health.connect.client.records.Record
import androidx.health.connect.client.records.metadata.DataOrigin
import androidx.health.connect.client.records.metadata.Metadata
import androidx.health.connect.client.request.AggregateRequest
import androidx.health.connect.client.response.ReadRecordsResponse
import java.lang.reflect.Proxy
import java.time.Instant
import kotlin.reflect.KClass

/**
 * Health Connect as far as the app uses it, filled by hand. The library's own fake demands an unreleased client, and its
 * answers can't be made from outside, hence the reflection.
 */
class FakeHealthConnect(var granted: Set<String>) {
    val records = mutableListOf<Record>()

    /** What was written, by the id the app gave it. */
    val written = mutableMapOf<String, Record>()

    /** Active and total energy, by the app that recorded them. */
    val energy = mutableMapOf<String, Pair<Double?, Double?>>()

    private val permissions = proxy(PermissionController::class) { name, _ -> if (name == "getGrantedPermissions") granted else null }

    val client: HealthConnectClient = proxy(HealthConnectClient::class) { name, arguments ->
        when {
            name == "getPermissionController" -> permissions
            name == "readRecords" -> {
                val type = arguments[0].read<KClass<*>>("recordType")
                ReadRecordsResponse::class.java.constructors.first().newInstance(*fill(ReadRecordsResponse::class.java.constructors.first().parameterTypes, records.filter { type.isInstance(it) }))
            }
            name == "aggregate" -> {
                val (active, total) = (arguments[0] as AggregateRequest).read<Set<DataOrigin>>("dataOriginFilter").firstNotNullOf { energy[it.packageName] ?: (null to null) }
                val values = listOfNotNull(active?.let { "ActiveCaloriesBurned_energy_total" to it }, total?.let { "TotalCaloriesBurned_energy_total" to it }).toMap()
                AggregationResult::class.java.constructors.first { it.parameterCount == 3 }.newInstance(emptyMap<String, Long>(), values, emptySet<DataOrigin>())
            }
            name == "insertRecords" -> null.also { (arguments[0] as List<*>).forEach { written[(it as Record).metadata.clientRecordId!!] = it } }
            name.startsWith("deleteRecords") -> null.also { (arguments[2] as List<*>).forEach { written.remove(it) } }
            else -> error("Not expected: $name")
        }
    }

    private fun fill(types: Array<Class<*>>, records: List<Record>): Array<Any?> = types.map { if (it == List::class.java) records else null }.toTypedArray()

    companion object {
        /** As a record looks that [app] has written. */
        fun from(app: String, id: String = "$app-1"): Metadata = Metadata.unknownRecordingMethod().also {
            it.write("id", id)
            it.write("dataOrigin", DataOrigin(app))
            it.write("lastModifiedTime", Instant.EPOCH)
        }

        private fun <T : Any> proxy(type: KClass<T>, answer: (String, List<Any?>) -> Any?): T =
            type.java.cast(Proxy.newProxyInstance(type.java.classLoader, arrayOf(type.java)) { _, method, arguments -> answer(method.name, arguments.orEmpty().toList()) })!!

        @Suppress("UNCHECKED_CAST")
        private fun <T> Any?.read(field: String): T = this!!.javaClass.getDeclaredField(field).apply { isAccessible = true }.get(this) as T

        private fun Any.write(field: String, value: Any) = javaClass.getDeclaredField(field).apply { isAccessible = true }.set(this, value)
    }
}
