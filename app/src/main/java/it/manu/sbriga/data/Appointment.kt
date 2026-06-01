package it.manu.sbriga.data

import java.time.LocalDateTime

/** Un appuntamento dell'utente (dati mock, in memoria). */
data class Appointment(
    val id: String,
    val title: String,        // es. "Dentista"
    val provider: String,     // es. "Studio Bianchi"
    val dateTime: LocalDateTime,
    val location: String? = null
)
