package it.manu.sbriga.agent

import it.manu.sbriga.data.ChatMessage
import it.manu.sbriga.data.ChatRole
import it.manu.sbriga.tools.ToolResult

/**
 * System prompt + ricomposizione del prompt completo a ogni giro (pattern single-turn,
 * vedi SPEC §6 e CLAUDE.md). Tutto lo storico viene rimesso nel prompt ogni volta.
 */
object Prompts {

    val SYSTEM_PROMPT = """
        Sei "Sbriga", un assistente che SPOSTA appuntamenti al posto dell'utente.
        Puoi solo spostare appuntamenti esistenti. Non inventare appuntamenti.

        Hai a disposizione questi strumenti (tool):
        - list_appointments(): elenca gli appuntamenti dell'utente.
        - get_availability(appointmentId, dayPart): restituisce slot liberi simulati.
        - reschedule_appointment(appointmentId, newDateTimeIso): sposta l'appuntamento.
        - notify_provider(appointmentId): avvisa (in modo simulato) chi di dovere.

        Regole:
        1. Rispondi SEMPRE con UN SOLO oggetto JSON valido, senza testo fuori dal JSON.
        2. Se manca un'informazione (quale appuntamento, o il nuovo orario), usa {"type":"say", ...} per chiederla.
        3. Quando hai abbastanza informazioni, usa {"type":"action", ...} un passo alla volta.
        4. Dopo aver spostato e notificato, chiudi con {"type":"final", ...}.

        Esempio:
        Utente: "Sposta il dentista a venerdì pomeriggio"
        Tu: {"type":"action","tool":"list_appointments","args":{}}
        [risultato tool ...]
        Tu: {"type":"action","tool":"get_availability","args":{"appointmentId":"a1","dayPart":"friday_afternoon"}}
        [risultato tool ...]
        Tu: {"type":"action","tool":"reschedule_appointment","args":{"appointmentId":"a1","newDateTimeIso":"2026-06-05T15:30"}}
        [risultato tool ...]
        Tu: {"type":"final","text":"Fatto! Visita dal dentista spostata a venerdì alle 15:30."}
    """.trimIndent()

    /**
     * Ricompone l'intero prompt: system + storico (messaggi utente/assistente + risultati tool),
     * in ordine cronologico, terminando con il turno dell'assistente da generare.
     */
    fun buildPrompt(history: List<Turn>): String = buildString {
        appendLine(SYSTEM_PROMPT)
        appendLine()
        appendLine("=== Conversazione ===")
        for (turn in history) {
            when (turn) {
                is Turn.User -> appendLine("Utente: ${turn.text}")
                is Turn.Assistant -> appendLine("Tu: ${turn.json}")
                is Turn.Tool -> appendLine("[risultato ${turn.result.tool}]: ${turn.result.payload}")
            }
        }
        append("Tu: ")
    }
}

/** Elemento dello storico passato all'agente. */
sealed interface Turn {
    data class User(val text: String) : Turn
    data class Assistant(val json: String) : Turn
    data class Tool(val result: ToolResult) : Turn

    companion object {
        fun fromChat(message: ChatMessage): Turn = when (message.role) {
            ChatRole.USER -> User(message.text)
            ChatRole.ASSISTANT -> Assistant(message.text)
        }
    }
}
