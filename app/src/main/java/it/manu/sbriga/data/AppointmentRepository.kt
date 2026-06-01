package it.manu.sbriga.data

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.time.LocalDateTime

/**
 * Repository in memoria, seedato con dati mock.
 * La UI osserva [appointments]; i tool simulati lo aggiornano.
 */
class AppointmentRepository {

    private val _appointments = MutableStateFlow(MockData.seedAppointments())
    val appointments: StateFlow<List<Appointment>> = _appointments.asStateFlow()

    /** Id dell'ultimo appuntamento spostato, per evidenziarlo nella lista. */
    private val _lastRescheduledId = MutableStateFlow<String?>(null)
    val lastRescheduledId: StateFlow<String?> = _lastRescheduledId.asStateFlow()

    fun getById(id: String): Appointment? =
        _appointments.value.firstOrNull { it.id == id }

    /** Sposta un appuntamento esistente; ritorna true se trovato e aggiornato. */
    fun reschedule(id: String, newDateTime: LocalDateTime): Boolean {
        val current = _appointments.value
        if (current.none { it.id == id }) return false
        _appointments.value = current.map {
            if (it.id == id) it.copy(dateTime = newDateTime) else it
        }
        _lastRescheduledId.value = id
        return true
    }
}
