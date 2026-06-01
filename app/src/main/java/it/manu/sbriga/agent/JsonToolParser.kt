package it.manu.sbriga.agent

import kotlinx.serialization.json.Json

/**
 * Parser tollerante (SPEC §6): i modelli piccoli aggiungono spesso testo extra attorno
 * al JSON. Estraiamo il primo blocco { ... } bilanciato e proviamo a deserializzarlo.
 */
object JsonToolParser {

    private val json = Json {
        ignoreUnknownKeys = true
        isLenient = true
    }

    /** Ritorna una [AgentDecision], oppure null se proprio non si riesce a parsare. */
    fun parse(raw: String): AgentDecision? {
        val block = extractFirstJsonObject(raw) ?: return null
        val msg = runCatching { json.decodeFromString<AgentMessage>(block) }.getOrNull() ?: return null

        return when (msg.type.lowercase()) {
            "action" -> {
                val tool = msg.tool?.takeIf { it.isNotBlank() } ?: return null
                AgentDecision.Action(tool, msg.args)
            }
            "final" -> AgentDecision.Final(msg.text.orEmpty())
            // "say" e qualunque altro tipo sconosciuto -> trattati come messaggio all'utente
            else -> AgentDecision.Say(msg.text.orEmpty())
        }
    }

    /** Estrae il primo oggetto JSON bilanciato dalla stringa (ignora { dentro le stringhe). */
    private fun extractFirstJsonObject(raw: String): String? {
        val start = raw.indexOf('{')
        if (start < 0) return null
        var depth = 0
        var inString = false
        var escaped = false
        for (i in start until raw.length) {
            val c = raw[i]
            if (inString) {
                when {
                    escaped -> escaped = false
                    c == '\\' -> escaped = true
                    c == '"' -> inString = false
                }
                continue
            }
            when (c) {
                '"' -> inString = true
                '{' -> depth++
                '}' -> {
                    depth--
                    if (depth == 0) return raw.substring(start, i + 1)
                }
            }
        }
        return null
    }
}
