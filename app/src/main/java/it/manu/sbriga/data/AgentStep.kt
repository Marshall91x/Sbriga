package it.manu.sbriga.data

enum class StepStatus { RUNNING, DONE }

/** Un passaggio simulato dell'agente, mostrato nella timeline della chat. */
data class AgentStep(
    val id: String,
    val label: String,        // es. "Verifico gli orari liberi…"
    val status: StepStatus
)
