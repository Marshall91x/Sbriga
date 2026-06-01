package it.manu.sbriga.tools

import it.manu.sbriga.data.AppointmentRepository
import kotlinx.coroutines.delay
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter

/**
 * Tool SIMULATI: ritornano dati plausibili dopo un ritardo finto e operano sul
 * repository in memoria. Ognuno emette un "lavoro" visibile (il ritardo) così la
 * timeline nella UI risulta credibile. In futuro qui andrebbero integrazioni reali.
 */
class MockTools(
    private val repository: AppointmentRepository
) {

    /** Elenca gli appuntamenti seedati. */
    suspend fun listAppointments(): ToolResult {
        delay(900)
        val items = repository.appointments.value.joinToString(prefix = "[", postfix = "]") { a ->
            """{"id":"${a.id}","title":"${a.title}","provider":"${a.provider}",""" +
                """"dateTime":"${a.dateTime.format(ISO)}"}"""
        }
        return ToolResult("list_appointments", """{"appointments":$items}""")
    }

    /** Slot liberi finti, coerenti col [dayPart]. */
    suspend fun getAvailability(appointmentId: String, dayPart: String): ToolResult {
        delay(1100)
        val slots = fakeSlotsFor(dayPart)
        val slotsJson = slots.joinToString(prefix = "[", postfix = "]") { "\"$it\"" }
        return ToolResult(
            "get_availability",
            """{"appointmentId":"$appointmentId","dayPart":"$dayPart","slots":$slotsJson}"""
        )
    }

    /** Sposta l'appuntamento nel repository. */
    suspend fun rescheduleAppointment(appointmentId: String, newDateTimeIso: String): ToolResult {
        delay(1200)
        val parsed = runCatching { LocalDateTime.parse(newDateTimeIso) }.getOrNull()
        val ok = parsed != null && repository.reschedule(appointmentId, parsed)
        return ToolResult(
            "reschedule_appointment",
            """{"appointmentId":"$appointmentId","newDateTimeIso":"$newDateTimeIso","ok":$ok}"""
        )
    }

    /** Avvisa (in modo simulato) lo studio/provider. */
    suspend fun notifyProvider(appointmentId: String): ToolResult {
        delay(1000)
        return ToolResult(
            "notify_provider",
            """{"appointmentId":"$appointmentId","notified":true}"""
        )
    }

    private fun fakeSlotsFor(dayPart: String): List<String> = when {
        dayPart.contains("morning") -> listOf("2026-06-05T09:00", "2026-06-05T10:30", "2026-06-05T11:15")
        dayPart.contains("evening") -> listOf("2026-06-05T18:00", "2026-06-05T19:00")
        // default: pomeriggio
        else -> listOf("2026-06-05T15:30", "2026-06-05T16:45", "2026-06-05T17:30")
    }

    companion object {
        private val ISO: DateTimeFormatter = DateTimeFormatter.ISO_LOCAL_DATE_TIME
    }
}
