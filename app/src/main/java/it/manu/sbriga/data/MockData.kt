package it.manu.sbriga.data

import java.time.LocalDateTime

/** Appuntamenti seed (vedi SPEC §7). */
object MockData {
    fun seedAppointments(): List<Appointment> = listOf(
        Appointment(
            id = "a1",
            title = "Dentista",
            provider = "Studio Bianchi",
            dateTime = LocalDateTime.of(2026, 6, 3, 10, 0),
            location = "Via Roma 12"
        ),
        Appointment(
            id = "a2",
            title = "Tagliando auto",
            provider = "Officina Rossi",
            dateTime = LocalDateTime.of(2026, 6, 11, 9, 0),
            location = "Via Milano 4"
        ),
        Appointment(
            id = "a3",
            title = "Parrucchiere",
            provider = "Hair Studio",
            dateTime = LocalDateTime.of(2026, 6, 5, 18, 0)
        )
    )
}
