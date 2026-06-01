package it.manu.sbriga.tools

/**
 * Smista le chiamate ai tool simulati e fornisce le label mostrate nella timeline UI.
 */
class ToolRegistry(
    private val tools: MockTools
) {

    /** Esegue il tool [name] con [args]; ritorna il risultato da riaccodare allo storico. */
    suspend fun execute(name: String, args: Map<String, String>): ToolResult = when (name) {
        "list_appointments" -> tools.listAppointments()
        "get_availability" -> tools.getAvailability(
            appointmentId = args["appointmentId"].orEmpty(),
            dayPart = args["dayPart"].orEmpty()
        )
        "reschedule_appointment" -> tools.rescheduleAppointment(
            appointmentId = args["appointmentId"].orEmpty(),
            newDateTimeIso = args["newDateTimeIso"].orEmpty()
        )
        "notify_provider" -> tools.notifyProvider(
            appointmentId = args["appointmentId"].orEmpty()
        )
        else -> ToolResult(name, """{"error":"unknown_tool","tool":"$name"}""")
    }

    /** Testo mostrato nella timeline mentre il tool "lavora". */
    fun labelFor(name: String): String = when (name) {
        "list_appointments" -> "Apro i tuoi appuntamenti…"
        "get_availability" -> "Verifico gli orari liberi…"
        "reschedule_appointment" -> "Sposto l'appuntamento…"
        "notify_provider" -> "Avviso lo studio…"
        else -> "Eseguo un'operazione…"
    }
}
