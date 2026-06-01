package it.manu.sbriga.di

import android.content.Context
import it.manu.sbriga.agent.AgentOrchestrator
import it.manu.sbriga.ai.FakeLlmEngine
import it.manu.sbriga.ai.LlmEngine
import it.manu.sbriga.data.AppointmentRepository
import it.manu.sbriga.tools.MockTools
import it.manu.sbriga.tools.ToolRegistry

/**
 * DI manuale (niente Hilt). Singola istanza creata in [it.manu.sbriga.SbrigaApp].
 *
 * Il flag [useRealModel] selezionerà MediaPipeLlmEngine in M3: per ora resta false e
 * si usa sempre [FakeLlmEngine], così il flusso gira sull'emulatore senza modello.
 */
class AppContainer(private val appContext: Context) {

    /** M3: portare a true SOLO su device fisico adeguato con il modello caricato. */
    val useRealModel: Boolean = false

    val repository: AppointmentRepository by lazy { AppointmentRepository() }

    private val toolRegistry: ToolRegistry by lazy {
        ToolRegistry(MockTools(repository))
    }

    val llmEngine: LlmEngine by lazy {
        if (useRealModel) {
            // TODO(M3): MediaPipeLlmEngine(appContext) — solo su device fisico.
            FakeLlmEngine()
        } else {
            FakeLlmEngine()
        }
    }

    val orchestrator: AgentOrchestrator by lazy {
        AgentOrchestrator(llmEngine, toolRegistry)
    }
}
