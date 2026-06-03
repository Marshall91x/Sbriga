package it.manu.sbriga.di

import android.content.Context
import it.manu.sbriga.agent.AgentOrchestrator
import it.manu.sbriga.ai.FakeLlmEngine
import it.manu.sbriga.ai.LlmEngine
import it.manu.sbriga.ai.MediaPipeLlmEngine
import it.manu.sbriga.data.AppointmentRepository
import it.manu.sbriga.tools.MockTools
import it.manu.sbriga.tools.ToolRegistry

/**
 * DI manuale (niente Hilt). Singola istanza creata in [it.manu.sbriga.SbrigaApp].
 *
 * Il flag [useRealModel] sceglie l'implementazione di [LlmEngine]: con false si usa il
 * [FakeLlmEngine] (gira ovunque, emulatore incluso); con true il [MediaPipeLlmEngine] reale.
 */
class AppContainer(private val appContext: Context) {

    /**
     * M3: portare a true SOLO su device fisico adeguato (Pixel 8 / Galaxy S23+) con il modello
     * `.task` già caricato in `/data/local/tmp/llm/model.task` (vedi CLAUDE.md §"Setup del modello").
     * Sull'emulatore lasciare false.
     */
    val useRealModel: Boolean = false

    val repository: AppointmentRepository by lazy { AppointmentRepository() }

    private val toolRegistry: ToolRegistry by lazy {
        ToolRegistry(MockTools(repository))
    }

    val llmEngine: LlmEngine by lazy {
        if (useRealModel) MediaPipeLlmEngine(appContext) else FakeLlmEngine()
    }

    val orchestrator: AgentOrchestrator by lazy {
        AgentOrchestrator(llmEngine, toolRegistry)
    }
}
