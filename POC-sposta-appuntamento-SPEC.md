# POC Android — "Sbriga": Sposta un appuntamento (agente AI on-device)

> Documento di specifiche da usare come input per **Claude Code**.
> Scrivi il codice in **Kotlin**, prosa/commenti pure in italiano se vuoi, ma **tutti gli identificatori (classi, funzioni, variabili) in inglese**.

---

## 1. Obiettivo del POC

Dimostrare l'esperienza d'uso dell'idea: un assistente mobile a cui l'utente chiede **a voce/in chat di spostare un appuntamento**, e l'agente AI **ragiona, mostra i passaggi e "esegue" il compito**, restituendo l'appuntamento aggiornato.

Vogliamo validare due cose:
1. **L'effetto "wow"**: l'utente delega un fastidio e lo ritrova fatto, con i passaggi visibili.
2. **La fattibilità tecnica dell'AI on-device**: un modello che gira interamente sul telefono guida la conversazione e decide quali azioni invocare.

### Non-obiettivi (fuori scope per il POC)
- Nessuna integrazione reale con calendari, email, studi medici o servizi esterni → **le azioni sono simulate**.
- Nessun account / login.
- Nessun backend o cloud (tutto locale).
- Nessun pagamento reale (eventuale paywall è solo finto, a scopo dimostrativo).
- Nessuna gestione di più casi d'uso: **solo "sposta appuntamento"**.

---

## 2. Decisioni chiave (già prese)

| Tema | Scelta |
|------|--------|
| Caso d'uso | **Sposta un appuntamento** (unico) |
| Comportamento agente | **Azioni simulate** (l'AI pianifica ed "esegue" su tool finti) |
| AI | **On-device** (MediaPipe LLM Inference API) |
| Linguaggio / UI | **Kotlin + Jetpack Compose** |
| Interazione | **Chat testuale** (voce: fuori scope, ma lasciare l'astrazione per aggiungerla dopo) |
| Persistenza | **In-memory** (repository seedato con dati mock) |
| Auth | Nessuna |
| Monetizzazione | Paywall finto opzionale |
| minSdk / target | minSdk **26**, targetSdk recente |

---

## 3. Stack tecnologico

- **Kotlin** + **Jetpack Compose** (Material 3)
- **MVVM** con `ViewModel` + `StateFlow`
- **Coroutines** per il loop dell'agente e i ritardi simulati
- **kotlinx.serialization** per il protocollo JSON dei tool
- **MediaPipe LLM Inference API** — dipendenza `com.google.mediapipe:tasks-genai` (usa l'ultima versione disponibile; riferimento noto: linea `0.10.x`)
- DI: **manuale** (un semplice `AppContainer`), niente Hilt per non appesantire il POC
- Navigazione: `navigation-compose` (2 schermate)

> Documentazione di riferimento per l'integrazione del modello: la guida ufficiale **"LLM Inference guide for Android"** su `ai.google.dev/edge` (Google AI Edge / MediaPipe). Segui quella per le firme esatte delle API, che sono sperimentali e possono cambiare.

---

## 4. Architettura

Flusso a livelli, con l'agente come orchestratore tra UI, modello AI e tool simulati:

```
┌──────────────────────────────────────────────┐
│  UI (Compose)                                  │
│   - AppointmentsScreen   - ChatScreen          │
│   - AgentStepTimeline (passaggi simulati)      │
└───────────────▲────────────────────────────────┘
                │ state (StateFlow)
┌───────────────┴────────────────────────────────┐
│  ChatViewModel                                  │
└───────────────▲────────────────────────────────┘
                │
┌───────────────┴────────────────────────────────┐
│  AgentOrchestrator                              │
│   loop: prompt → LLM → parse → tool → loop      │
└───────▲───────────────────────▲─────────────────┘
        │                       │
┌───────┴────────┐    ┌─────────┴──────────────────┐
│  LlmEngine     │    │  ToolRegistry (mock)       │
│  (interface)   │    │  - list_appointments       │
│  ├ MediaPipe…  │    │  - get_availability        │
│  └ FakeLlm…    │    │  - reschedule_appointment  │
└────────────────┘    │  - notify_provider         │
                      └─────────▲──────────────────┘
                                │
                      ┌─────────┴──────────────────┐
                      │  AppointmentRepository      │
                      │  (in-memory, seedata)       │
                      └─────────────────────────────┘
```

**Principio guida**: `LlmEngine` è un'interfaccia. Esistono due implementazioni:
- `FakeLlmEngine` — risposte scriptate/deterministiche, **da costruire per prima**: rende l'app interamente dimostrabile senza modello.
- `MediaPipeLlmEngine` — il vero modello on-device, integrato dopo.

Si sceglie l'implementazione tramite un flag (es. `AppContainer.useRealModel`).

---

## 5. AI on-device (MediaPipe LLM Inference)

### Modello consigliato
- **Gemma 3 1B IT, q4** — file `.task` (~554 MB), id community `litert-community/Gemma3-1B-IT`, esempio file `Gemma3-1B-IT_multi-prefill-seq_q4_ekv2048.task`.
- Upgrade opzionale se il device ha RAM sufficiente: **Gemma 3n E2B** (qualità migliore, più pesante).
- Formato richiesto: **`.task`** (specifico di MediaPipe).

### Caricamento del modello (in sviluppo)
Non includere il modello nell'APK (troppo grande). Per il POC:
1. Scaricare il `.task` (HuggingFace `litert-community` o Kaggle).
2. `adb push <model>.task /data/local/tmp/llm/model.task`
3. All'avvio, l'app legge il path da una costante di config e crea `LlmInference`.
   - In produzione si farebbe download al primo avvio in `filesDir`; **per il POC va bene il path adb**.

### Interfaccia `LlmEngine`
```kotlin
interface LlmEngine {
    suspend fun warmUp()                       // carica il modello/sessione
    suspend fun generate(prompt: String): String  // risposta testuale grezza
    fun close()
}
```

`MediaPipeLlmEngine`:
- Crea `LlmInference` con `LlmInferenceOptions` (modelPath, maxTokens es. 1024, topK 64, topP 0.95, temperature ~0.6 per output più stabile).
- Usa `LlmInferenceSession` per gestire il contesto di conversazione.
- Backend CPU/GPU; gestire il caricamento su un dispatcher background.
- Esporre lo streaming token se semplice, altrimenti risposta completa (sufficiente per il POC).

`FakeLlmEngine`:
- Ignora il modello; restituisce JSON scriptati che seguono il protocollo (vedi §6) per simulare un agente che chiede l'orario mancante ed esegue lo spostamento.

> **Nota device**: l'inferenza on-device richiede ~2–4 GB di RAM liberi. Testare su un device fisico recente o su un emulatore con RAM adeguata. La MediaPipe LLM Inference API è **sperimentale**.

---

## 6. Design dell'agente

I modelli piccoli on-device **non sono affidabili col tool-calling nativo**. Usiamo perciò un **protocollo JSON prompt-based**, semplice e con few-shot.

### Contratto di output
Il modello deve rispondere con **un solo oggetto JSON**, di uno di questi tre tipi:

```json
{ "type": "say",    "text": "domanda o messaggio per l'utente" }
{ "type": "action", "tool": "tool_name", "args": { } }
{ "type": "final",  "text": "messaggio finale di conferma" }
```

### System prompt (bozza, da rifinire)
```
Sei "Sbriga", un assistente che SPOSTA appuntamenti al posto dell'utente.
Puoi solo spostare appuntamenti esistenti. Non inventare appuntamenti.

Hai a disposizione questi strumenti (tool):
- list_appointments(): elenca gli appuntamenti dell'utente.
- get_availability(appointmentId, dayPart): restituisce slot liberi simulati.
- reschedule_appointment(appointmentId, newDateTimeIso): sposta l'appuntamento.
- notify_provider(appointmentId): avvisa (in modo simulato) chi di dovere.

Regole:
1. Rispondi SEMPRE con UN SOLO oggetto JSON valido, senza testo fuori dal JSON.
2. Se manca un'informazione (quale appuntamento, o il nuovo orario), usa {"type":"say", ...} per chiederla.
3. Quando hai abbastanza informazioni, usa {"type":"action", ...} un passo alla volta.
4. Dopo aver spostato e notificato, chiudi con {"type":"final", ...}.

Esempio:
Utente: "Sposta il dentista a venerdì pomeriggio"
Tu: {"type":"action","tool":"list_appointments","args":{}}
[risultato tool ...]
Tu: {"type":"action","tool":"get_availability","args":{"appointmentId":"a1","dayPart":"friday_afternoon"}}
[risultato tool ...]
Tu: {"type":"action","tool":"reschedule_appointment","args":{"appointmentId":"a1","newDateTimeIso":"2026-06-05T15:30"}}
[risultato tool ...]
Tu: {"type":"final","text":"Fatto! Visita dal dentista spostata a venerdì alle 15:30."}
```

### Loop di orchestrazione (`AgentOrchestrator`)
```
1. Costruisci il prompt = systemPrompt + storico (messaggi + risultati tool).
2. raw = llmEngine.generate(prompt)
3. parsed = JsonToolParser.parse(raw)   // tollerante (vedi sotto)
4. switch parsed.type:
     - "say"    → mostra messaggio, attendi input utente, torna a 1
     - "action" → emetti uno "step" nella UI (es. "Verifico disponibilità…"),
                  esegui il tool mock (con ritardo simulato 0.8–1.5s),
                  appendi il risultato allo storico, torna a 1
     - "final"  → mostra conferma, aggiorna lista, fine
5. Guardrail: max 8 iterazioni; se il parsing fallisce 2 volte di fila,
   fai fallback a un messaggio testuale e chiedi di riformulare.
```

### Parser tollerante (`JsonToolParser`)
- Estrai il primo blocco `{ ... }` dalla risposta (i modelli piccoli aggiungono spesso testo extra).
- Prova `Json { ignoreUnknownKeys = true; isLenient = true }`.
- Se fallisce: tentativo di "repair" (vedi guardrail) o fallback a `{"type":"say"}`.

---

## 7. Tool simulati e dati mock

Tutti i tool sono **finti**: ritornano dati plausibili dopo un ritardo simulato e operano sul repository in memoria. Ognuno emette uno **step** visibile nella UI.

| Tool | Args | Comportamento simulato |
|------|------|------------------------|
| `list_appointments` | — | ritorna gli appuntamenti seedati |
| `get_availability` | `appointmentId`, `dayPart` | ritorna 2–3 slot finti coerenti col `dayPart` |
| `reschedule_appointment` | `appointmentId`, `newDateTimeIso` | aggiorna l'appuntamento nel repo, ritorna ok |
| `notify_provider` | `appointmentId` | ritorna "notifica inviata" (finto), ritardo ~1s |

**Step UI suggeriti** (testo mostrato durante l'esecuzione):
- `list_appointments` → "Apro i tuoi appuntamenti…"
- `get_availability` → "Verifico gli orari liberi…"
- `reschedule_appointment` → "Sposto l'appuntamento…"
- `notify_provider` → "Avviso lo studio…"

**Dati seed (esempio):**
```
a1 — Dentista, Studio Bianchi — mar 03/06/2026 10:00
a2 — Tagliando auto, Officina Rossi — mer 11/06/2026 09:00
a3 — Parrucchiere — gio 05/06/2026 18:00
```

---

## 8. Modello dati

```kotlin
data class Appointment(
    val id: String,
    val title: String,        // es. "Dentista"
    val provider: String,     // es. "Studio Bianchi"
    val dateTime: LocalDateTime,
    val location: String? = null
)

enum class ChatRole { USER, ASSISTANT }

data class ChatMessage(
    val id: String,
    val role: ChatRole,
    val text: String
)

// Per la timeline dei passaggi simulati dell'agente
data class AgentStep(
    val id: String,
    val label: String,        // es. "Verifico gli orari liberi…"
    val status: StepStatus    // RUNNING, DONE
)
enum class StepStatus { RUNNING, DONE }
```

---

## 9. UI / schermate (Compose)

### Schermata A — `AppointmentsScreen`
- Lista di card con titolo, provider, data/ora.
- Quando un appuntamento viene spostato, la card si aggiorna (evidenzia il cambio).
- Pulsante/FAB "Chiedi a Sbriga" → naviga a `ChatScreen`.

### Schermata B — `ChatScreen`
- Lista messaggi (utente / assistente).
- Campo di testo + invio.
- **`AgentStepTimeline`**: mentre l'agente lavora, mostra i passaggi (spinner su RUNNING, spunta su DONE). È il cuore dell'effetto "wow".
- Card di conferma finale con il nuovo orario + scorciatoia "Vedi appuntamento".
- (Opzionale) dopo N task, mostra un **finto paywall** ("Hai usato i task gratuiti — passa a Premium").

### Flusso utente di riferimento
1. L'utente apre la chat e scrive: *"Sposta la visita dal dentista a venerdì pomeriggio."*
2. L'agente, se serve, chiede conferma dell'orario (es. propone 15:30).
3. Mostra i passaggi simulati uno a uno.
4. Aggiorna l'appuntamento e mostra la conferma.

---

## 10. Struttura del progetto

```
com.example.sbrigapoc
├── SbrigaApp.kt                 // Application + AppContainer
├── di/
│   └── AppContainer.kt          // DI manuale, flag useRealModel
├── data/
│   ├── Appointment.kt
│   ├── ChatMessage.kt
│   ├── AgentStep.kt
│   ├── AppointmentRepository.kt // in-memory, seedata
│   └── MockData.kt
├── ai/
│   ├── LlmEngine.kt             // interface
│   ├── MediaPipeLlmEngine.kt
│   └── FakeLlmEngine.kt
├── agent/
│   ├── AgentOrchestrator.kt
│   ├── ToolCall.kt              // modelli @Serializable del protocollo
│   ├── JsonToolParser.kt
│   └── Prompts.kt               // system prompt + few-shot
├── tools/
│   ├── ToolRegistry.kt
│   ├── MockTools.kt
│   └── ToolResult.kt
└── ui/
    ├── theme/
    ├── MainActivity.kt          // NavHost
    ├── appointments/AppointmentsScreen.kt
    └── chat/
        ├── ChatScreen.kt
        ├── ChatViewModel.kt
        └── AgentStepTimeline.kt
```

---

## 11. Dipendenze (Gradle, indicative)

```kotlin
// versioni: usa le più recenti compatibili
implementation("androidx.core:core-ktx:…")
implementation(platform("androidx.compose:compose-bom:…"))
implementation("androidx.compose.material3:material3")
implementation("androidx.activity:activity-compose:…")
implementation("androidx.lifecycle:lifecycle-viewmodel-compose:…")
implementation("androidx.navigation:navigation-compose:…")
implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:…")
implementation("org.jetbrains.kotlinx:kotlinx-serialization-json:…")

// AI on-device
implementation("com.google.mediapipe:tasks-genai:0.10.+") // usa l'ultima
```

---

## 12. Setup & run

1. `git`/scaffold del progetto Android (Kotlin + Compose).
2. Scaricare il modello `Gemma3-1B-IT q4` `.task` da `litert-community`.
3. `adb push Gemma3-1B-IT_multi-prefill-seq_q4_ekv2048.task /data/local/tmp/llm/model.task`
4. Build & run. **Default: `useRealModel = false`** (FakeLlmEngine) per dimostrare subito.
5. Per provare l'AI vera: impostare `useRealModel = true` su un device/emulatore con RAM adeguata.

---

## 13. Roadmap a milestone (per Claude Code)

Costruisci in modo incrementale; ogni milestone deve **compilare ed essere eseguibile**.

- **M0 — Scaffold**: progetto, tema Material 3, `NavHost` con le 2 schermate vuote.
- **M1 — Appuntamenti**: `AppointmentRepository` in-memory + `AppointmentsScreen` con i dati seed.
- **M2 — Chat con FakeLlmEngine** ⭐ *(milestone dimostrabile)*: `ChatScreen` + `AgentOrchestrator` + `FakeLlmEngine` scriptato → l'intero flusso "sposta appuntamento" funziona con passaggi simulati, **senza modello**.
- **M3 — AI reale**: `MediaPipeLlmEngine` + caricamento modello; swap dietro `useRealModel`.
- **M4 — Robustezza**: `JsonToolParser` tollerante, guardrail sul loop, fallback.
- **M5 — Rifinitura**: animazione della timeline, card di conferma, (opz.) paywall finto.

> Inizia da **M0→M2**: ottieni un'app dimostrabile rapidamente; l'integrazione del modello on-device (M3) arriva dopo, quando l'esperienza è già validata.

---

## 14. Criteri di accettazione (Definition of Done)

- [ ] L'app compila e si avvia su Android (minSdk 26).
- [ ] La schermata appuntamenti mostra i dati mock.
- [ ] Dalla chat, l'utente può spostare un appuntamento in linguaggio naturale.
- [ ] L'agente chiede le info mancanti (es. orario) quando servono.
- [ ] I **passaggi simulati** sono visibili durante l'esecuzione.
- [ ] L'appuntamento risulta **aggiornato** nella lista al termine.
- [ ] Tutto il flusso funziona con `FakeLlmEngine` (senza modello).
- [ ] Con `useRealModel = true` e il modello caricato, lo stesso flusso è guidato dall'LLM on-device.

---

## 15. Rischi & note

- **Affidabilità output strutturato** dei modelli piccoli → mitigato da schema minimale, few-shot, parser tollerante, guardrail e FakeLlmEngine.
- **Dimensioni/RAM del modello** → usare Gemma 3 1B q4; device recente o emulatore con RAM adeguata.
- **API sperimentale** (MediaPipe LLM Inference) → seguire la guida ufficiale per le firme esatte; isolare tutto dietro `LlmEngine` così i cambi d'API toccano una sola classe.
- **Latenza on-device** → mostrare sempre uno stato "sto lavorando" (la timeline aiuta anche qui).
- **Azioni simulate**: chiarire nel codice/commenti che i tool sono mock, così l'evoluzione verso integrazioni reali è ovvia.

---

### Appendice A — Esempio di sequenza FakeLlmEngine
Per M2, `FakeLlmEngine` può restituire, in ordine, in base allo stato della conversazione:
1. `{"type":"say","text":"Quale appuntamento vuoi spostare e a quando?"}` (se l'utente non l'ha specificato)
2. `{"type":"action","tool":"list_appointments","args":{}}`
3. `{"type":"action","tool":"get_availability","args":{"appointmentId":"a1","dayPart":"friday_afternoon"}}`
4. `{"type":"say","text":"Trovo libero venerdì alle 15:30, confermo?"}`
5. `{"type":"action","tool":"reschedule_appointment","args":{"appointmentId":"a1","newDateTimeIso":"2026-06-05T15:30"}}`
6. `{"type":"action","tool":"notify_provider","args":{"appointmentId":"a1"}}`
7. `{"type":"final","text":"Fatto! Dentista spostato a venerdì 5 giugno alle 15:30."}`
