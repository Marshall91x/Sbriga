package it.manu.sbriga.ai

import kotlinx.coroutines.delay
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter
import java.util.Locale

/**
 * Engine SCRIPTATO per M0–M2: nessun modello, gira ovunque (emulatore incluso).
 *
 * Non "ragiona": ispeziona il prompt ricomposto (che contiene tutto lo storico e i
 * risultati dei tool, vedi [it.manu.sbriga.agent.Prompts]) e restituisce il prossimo
 * oggetto JSON della sequenza dell'Appendice A dello SPEC. Poiché l'orchestratore
 * ricostruisce il prompt completo a ogni giro, basta guardare cosa è già successo.
 */
class FakeLlmEngine : LlmEngine {

    override suspend fun warmUp() {
        // Nessun modello da caricare: simuliamo solo un piccolo "avvio".
        delay(150)
    }

    override suspend fun generate(prompt: String): String {
        // Piccola latenza per rendere la UI credibile (lo "sta pensando").
        delay(400)

        val listDone = prompt.contains("[risultato list_appointments]")
        val availabilityDone = prompt.contains("[risultato get_availability]")
        val rescheduleDone = prompt.contains("[risultato reschedule_appointment]") &&
            prompt.contains("\"ok\":true")
        val notifyDone = prompt.contains("[risultato notify_provider]")

        val appointmentId = detectAppointmentId(prompt)

        return when {
            // 1) Apri gli appuntamenti.
            !listDone -> action("list_appointments", emptyMap())

            // 2) Verifica gli orari liberi.
            !availabilityDone -> action(
                "get_availability",
                mapOf("appointmentId" to appointmentId, "dayPart" to detectDayPart(prompt))
            )

            // 3) Se l'utente non ha ancora confermato, proponi lo slot e chiedi conferma.
            !userConfirmed(prompt) -> {
                val slot = firstSlot(prompt)
                say("Trovo libero ${formatSlotHuman(slot)}, confermo?")
            }

            // 4) Confermato: sposta l'appuntamento sul primo slot proposto.
            !rescheduleDone -> action(
                "reschedule_appointment",
                mapOf("appointmentId" to appointmentId, "newDateTimeIso" to firstSlot(prompt))
            )

            // 5) Avvisa lo studio.
            !notifyDone -> action("notify_provider", mapOf("appointmentId" to appointmentId))

            // 6) Chiusura.
            else -> {
                val slot = firstSlot(prompt)
                final("Fatto! Appuntamento spostato a ${formatSlotHuman(slot)}.")
            }
        }
    }

    override fun close() { /* no-op */ }

    // --- helper di "comprensione" molto semplici (solo per la demo) ---

    private fun detectAppointmentId(prompt: String): String {
        val p = prompt.lowercase()
        return when {
            p.contains("dentista") -> "a1"
            p.contains("tagliando") || p.contains("auto") || p.contains("officina") -> "a2"
            p.contains("parrucchiere") || p.contains("capelli") -> "a3"
            else -> "a1"
        }
    }

    private fun detectDayPart(prompt: String): String {
        val p = prompt.lowercase()
        return when {
            p.contains("mattin") -> "friday_morning"
            p.contains("sera") -> "friday_evening"
            else -> "friday_afternoon"
        }
    }

    /** L'utente ha confermato se l'ULTIMO messaggio "Utente:" è un assenso (parole intere). */
    private fun userConfirmed(prompt: String): Boolean {
        val lastUser = prompt.lineSequence()
            .filter { it.startsWith("Utente:") }
            .lastOrNull()
            ?.removePrefix("Utente:")
            ?.trim()
            ?.lowercase()
            ?: return false
        if (lastUser.startsWith("no")) return false
        // Confronto su parole intere: evita falsi positivi (es. "si" dentro "visita").
        val words = lastUser.split(Regex("[^a-zàèéìò ]+")).flatMap { it.split(" ") }
        if (CONFIRM_WORDS.any { it in words }) return true
        return CONFIRM_PHRASES.any { lastUser.contains(it) }
    }

    /** Primo slot proposto, estratto dal risultato di get_availability nel prompt. */
    private fun firstSlot(prompt: String): String {
        val match = SLOT_REGEX.find(prompt)
        return match?.groupValues?.get(1) ?: "2026-06-05T15:30"
    }

    private fun formatSlotHuman(iso: String): String {
        val dt = runCatching { LocalDateTime.parse(iso) }.getOrNull() ?: return iso
        val day = dt.dayOfWeek.getDisplayName(java.time.format.TextStyle.FULL, Locale.ITALIAN)
        return "$day ${dt.dayOfMonth} alle ${dt.format(HHMM)}"
    }

    // --- costruttori di JSON del protocollo ---

    private fun action(tool: String, args: Map<String, String>): String {
        val argsJson = args.entries.joinToString(",") { "\"${it.key}\":\"${it.value}\"" }
        return """{"type":"action","tool":"$tool","args":{$argsJson}}"""
    }

    private fun say(text: String) = """{"type":"say","text":"${escape(text)}"}"""

    private fun final(text: String) = """{"type":"final","text":"${escape(text)}"}"""

    private fun escape(s: String) = s.replace("\\", "\\\\").replace("\"", "\\\"")

    companion object {
        private val CONFIRM_WORDS = setOf("sì", "si", "ok", "okay", "conferma", "confermo", "perfetto", "certo", "yes")
        private val CONFIRM_PHRASES = listOf("va bene", "d'accordo")
        private val SLOT_REGEX = Regex("\"slots\":\\[\"([^\"]+)\"")
        private val HHMM: DateTimeFormatter = DateTimeFormatter.ofPattern("HH:mm")
    }
}
