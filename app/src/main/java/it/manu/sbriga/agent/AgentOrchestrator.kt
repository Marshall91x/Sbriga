package it.manu.sbriga.agent

import it.manu.sbriga.ai.LlmEngine
import it.manu.sbriga.data.AgentStep
import it.manu.sbriga.data.StepStatus
import it.manu.sbriga.tools.ToolRegistry
import java.util.UUID

/**
 * Cuore dell'agente (SPEC §6): loop prompt → LLM → parse → tool → loop.
 *
 * Non conosce la UI: emette [Event] che il ViewModel traduce in stato osservabile.
 * Lo [history] è posseduto dal chiamante e persiste tra i turni dell'utente; qui viene
 * esteso con i turni dell'assistente e i risultati dei tool.
 */
class AgentOrchestrator(
    private val llmEngine: LlmEngine,
    private val toolRegistry: ToolRegistry
) {

    sealed interface Event {
        /** Messaggio dell'assistente verso l'utente; [isFinal] = conferma di chiusura. */
        data class AssistantMessage(val text: String, val isFinal: Boolean) : Event
        data class StepStarted(val step: AgentStep) : Event
        data class StepFinished(val stepId: String) : Event
    }

    /**
     * Carica il modello (delega a [LlmEngine.warmUp]). Per il Fake è quasi istantaneo; per
     * il modello reale è lento e può lanciare se il `.task` non è sul device. La UI passa
     * sempre da qui, senza toccare direttamente l'[LlmEngine] (convenzione MVVM di CLAUDE.md).
     */
    suspend fun warmUp() = llmEngine.warmUp()

    /**
     * Esegue un turno dell'agente: gira finché non produce un messaggio per l'utente
     * (say/final), sfora il guardrail, o fallisce il parsing troppe volte.
     */
    suspend fun run(history: MutableList<Turn>, onEvent: (Event) -> Unit) {
        var parseFailures = 0

        repeat(MAX_ITERATIONS) {
            val prompt = Prompts.buildPrompt(history)
            val raw = llmEngine.generate(prompt)
            val decision = JsonToolParser.parse(raw)

            if (decision == null) {
                parseFailures++
                if (parseFailures >= MAX_PARSE_FAILURES) {
                    onEvent(Event.AssistantMessage(FALLBACK_PARSE, isFinal = false))
                    return
                }
                return@repeat
            }
            parseFailures = 0

            when (decision) {
                is AgentDecision.Say -> {
                    history.add(Turn.Assistant(raw))
                    onEvent(Event.AssistantMessage(decision.text, isFinal = false))
                    return
                }

                is AgentDecision.Final -> {
                    history.add(Turn.Assistant(raw))
                    onEvent(Event.AssistantMessage(decision.text, isFinal = true))
                    return
                }

                is AgentDecision.Action -> {
                    val step = AgentStep(
                        id = UUID.randomUUID().toString(),
                        label = toolRegistry.labelFor(decision.tool),
                        status = StepStatus.RUNNING
                    )
                    onEvent(Event.StepStarted(step))
                    history.add(Turn.Assistant(raw))

                    val result = toolRegistry.execute(decision.tool, decision.args)
                    history.add(Turn.Tool(result))

                    onEvent(Event.StepFinished(step.id))
                }
            }
        }

        // Guardrail: troppe iterazioni senza chiudere.
        onEvent(Event.AssistantMessage(FALLBACK_GUARDRAIL, isFinal = false))
    }

    companion object {
        private const val MAX_ITERATIONS = 8
        private const val MAX_PARSE_FAILURES = 2
        private const val FALLBACK_PARSE =
            "Scusa, non ho capito bene. Puoi riformulare la richiesta?"
        private const val FALLBACK_GUARDRAIL =
            "Mi sono un po' perso. Riproviamo da capo?"
    }
}
