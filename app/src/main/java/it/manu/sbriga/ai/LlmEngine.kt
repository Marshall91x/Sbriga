package it.manu.sbriga.ai

/**
 * Unica porta verso il modello AI. Tutto l'accesso passa da qui (regola d'oro di CLAUDE.md):
 * - [FakeLlmEngine]: risposte JSON scriptate, gira ovunque (M0–M2).
 * - MediaPipeLlmEngine: modello reale on-device (M3, da aggiungere).
 *
 * Nessun tipo specifico dell'implementazione deve uscire da questa interfaccia.
 */
interface LlmEngine {
    /** Carica il modello/sessione. Per il Fake è un no-op. */
    suspend fun warmUp()

    /** Restituisce la risposta testuale grezza del modello per il [prompt] dato. */
    suspend fun generate(prompt: String): String

    fun close()
}
