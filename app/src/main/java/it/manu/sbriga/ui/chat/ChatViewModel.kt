package it.manu.sbriga.ui.chat

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import it.manu.sbriga.agent.AgentOrchestrator
import it.manu.sbriga.agent.Turn
import it.manu.sbriga.data.AgentStep
import it.manu.sbriga.data.ChatMessage
import it.manu.sbriga.data.ChatRole
import it.manu.sbriga.data.StepStatus
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.util.UUID

data class ChatUiState(
    val messages: List<ChatMessage> = emptyList(),
    val steps: List<AgentStep> = emptyList(),
    val isWorking: Boolean = false,
    val showConfirmation: Boolean = false,
    /** True finché il modello non è caricato (warmUp). Col Fake dura pochissimo. */
    val isModelLoading: Boolean = true,
    /** Messaggio d'errore se il caricamento del modello fallisce (es. `.task` assente). */
    val modelError: String? = null
)

/**
 * MVVM: la UI osserva [uiState] e non chiama mai direttamente l'LlmEngine.
 * L'orchestratore gira su [Dispatchers.Default] così la UI resta reattiva.
 */
class ChatViewModel(
    private val orchestrator: AgentOrchestrator
) : ViewModel() {

    // Storico persistente tra i turni dell'utente (alimenta la ricomposizione del prompt).
    private val history = mutableListOf<Turn>()

    private val _uiState = MutableStateFlow(
        ChatUiState(
            messages = listOf(
                ChatMessage(
                    id = UUID.randomUUID().toString(),
                    role = ChatRole.ASSISTANT,
                    text = "Ciao! Sono Sbriga. Dimmi quale appuntamento vuoi spostare e a quando."
                )
            )
        )
    )
    val uiState: StateFlow<ChatUiState> = _uiState.asStateFlow()

    init {
        // Carica il modello in background. Col Fake è quasi istantaneo; col modello reale è
        // lento e può fallire (es. `.task` assente sul device). L'input resta bloccato finché
        // non è pronto (vedi [ChatScreen]).
        viewModelScope.launch(Dispatchers.Default) {
            val result = runCatching { orchestrator.warmUp() }
            _uiState.update {
                it.copy(
                    isModelLoading = false,
                    modelError = if (result.isFailure) {
                        "Impossibile caricare il modello on-device. Verifica di aver caricato " +
                            "il file .task sul device (adb push, vedi CLAUDE.md)."
                    } else {
                        null
                    }
                )
            }
        }
    }

    fun sendMessage(text: String) {
        val trimmed = text.trim()
        val state = _uiState.value
        if (trimmed.isEmpty() || state.isWorking || state.isModelLoading || state.modelError != null) return

        val userMessage = ChatMessage(UUID.randomUUID().toString(), ChatRole.USER, trimmed)
        history.add(Turn.User(trimmed))
        _uiState.update {
            it.copy(
                messages = it.messages + userMessage,
                steps = emptyList(),
                isWorking = true,
                showConfirmation = false
            )
        }

        viewModelScope.launch(Dispatchers.Default) {
            orchestrator.run(history) { event -> handleEvent(event) }
            _uiState.update { it.copy(isWorking = false) }
        }
    }

    private fun handleEvent(event: AgentOrchestrator.Event) {
        when (event) {
            is AgentOrchestrator.Event.AssistantMessage -> {
                val message = ChatMessage(UUID.randomUUID().toString(), ChatRole.ASSISTANT, event.text)
                _uiState.update {
                    it.copy(
                        messages = it.messages + message,
                        showConfirmation = it.showConfirmation || event.isFinal
                    )
                }
            }

            is AgentOrchestrator.Event.StepStarted -> {
                _uiState.update { it.copy(steps = it.steps + event.step) }
            }

            is AgentOrchestrator.Event.StepFinished -> {
                _uiState.update { state ->
                    state.copy(
                        steps = state.steps.map {
                            if (it.id == event.stepId) it.copy(status = StepStatus.DONE) else it
                        }
                    )
                }
            }
        }
    }

    /** Factory per iniettare l'orchestratore (dal container) nel ViewModel. */
    class Factory(
        private val orchestrator: AgentOrchestrator
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return ChatViewModel(orchestrator) as T
        }
    }
}
