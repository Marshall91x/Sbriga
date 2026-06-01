package it.manu.sbriga.tools

/**
 * Risultato di un tool simulato. [payload] è il testo (di solito JSON) che viene
 * riaccodato allo storico e rimesso nel prompt al giro successivo dell'agente.
 */
data class ToolResult(
    val tool: String,
    val payload: String
)
