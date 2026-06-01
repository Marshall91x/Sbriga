package it.manu.sbriga.agent

import kotlinx.serialization.Serializable

/**
 * Protocollo JSON dell'agente (SPEC §6). Il modello risponde con UN solo oggetto:
 *   {"type":"say","text":"..."}
 *   {"type":"action","tool":"...","args":{...}}
 *   {"type":"final","text":"..."}
 *
 * Modello "piatto" e tollerante: tutti i campi opzionali, così il parsing non esplode
 * se il modello piccolo omette qualcosa.
 */
@Serializable
data class AgentMessage(
    val type: String = "say",
    val text: String? = null,
    val tool: String? = null,
    val args: Map<String, String> = emptyMap()
)

/** Versioni tipizzate usate dall'orchestratore dopo il parsing. */
sealed interface AgentDecision {
    data class Say(val text: String) : AgentDecision
    data class Action(val tool: String, val args: Map<String, String>) : AgentDecision
    data class Final(val text: String) : AgentDecision
}
