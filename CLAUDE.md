# CLAUDE.md — Sbriga POC (Sposta appuntamento)

Guida operativa per **Claude Code**. Il design completo è in **`POC-sposta-appuntamento-SPEC.md`**: leggilo per architettura, modelli dati, design dell'agente e milestone. Questo file copre **come si costruisce e si esegue**, le convenzioni, e i dettagli dell'AI on-device (il punto più delicato, M3).

> Identificatori (classi/funzioni/variabili) in **inglese**. Stringhe rivolte all'utente in **italiano**.

---

## Cos'è
POC Android (Kotlin + Jetpack Compose) di un assistente che **sposta un appuntamento** su richiesta in linguaggio naturale. L'AI gira **on-device**; le azioni sono **simulate** (tool finti). Caso d'uso unico.

---

## Build & run
```bash
./gradlew assembleDebug        # build
./gradlew installDebug         # installa su device/emulatore collegato
./gradlew lint                 # lint
```
In alternativa: aprire in Android Studio e premere Run. minSdk 26.

---

## ⚠️ REQUISITI DEVICE — leggere PRIMA di M3
Questo è il punto che fa perdere più tempo se ignorato:

- **`FakeLlmEngine`** (default): gira **ovunque**, emulatore incluso. Usalo per **M0–M2** e per tutto il lavoro su UI/flusso.
- **`MediaPipeLlmEngine`** (modello reale): richiede un **device FISICO di fascia alta** (es. **Pixel 8 / Galaxy S23 o successivi**). **Non** gira in modo affidabile sugli emulatori. Servono ~2–4 GB di RAM liberi.
- Tieni `useRealModel = false` di default. Passa a `true` **solo** quando esegui su un device fisico adeguato.

Quindi: sviluppa e dimostra tutto con il Fake; accendi il modello reale solo come ultimo passo, su hardware vero.

---

## Regola d'oro per il codice AI
Tutto l'accesso al modello passa **solo** dall'interfaccia `LlmEngine` (package `ai/`). Due implementazioni:
- `FakeLlmEngine` — risposte JSON scriptate (vedi SPEC §6 e Appendice A). **Costruiscila per prima.**
- `MediaPipeLlmEngine` — modello reale on-device.

**Nessun tipo di MediaPipe deve uscire da `MediaPipeLlmEngine`.** Così, se l'API cambia (è sperimentale), si modifica un solo file.

---

## Setup del modello (solo per M3, su device fisico)
1. Scaricare **Gemma3-1B-IT q4** (`.task`) da Hugging Face: `litert-community/Gemma3-1B-IT`
   (accettare prima la licenza Gemma sulla pagina del modello — **passaggio manuale**).
2. Caricarlo sul device:
   ```bash
   adb shell rm -r /data/local/tmp/llm/
   adb shell mkdir -p /data/local/tmp/llm/
   adb push Gemma3-1B-IT_multi-prefill-seq_q4_ekv2048.task /data/local/tmp/llm/model.task
   ```
3. `MediaPipeLlmEngine` legge da `/data/local/tmp/llm/model.task`.

> Il modello è troppo grande per stare nell'APK. In sviluppo si usa `adb push`; in produzione si scaricherebbe a runtime.

---

## MediaPipe LLM Inference API — uso corrente

**Dipendenza** (versione corrente verificata):
```kotlin
implementation("com.google.mediapipe:tasks-genai:0.10.27")
```

**Nota:** Google indica questa API come deprecata a favore di **LiteRT-LM**, ma resta disponibile e adeguata al POC. Se in futuro si migra, isolare il cambio in `MediaPipeLlmEngine`.

**Pattern single-turn** (sufficiente: l'`AgentOrchestrator` ricompone l'intero prompt a ogni giro, vedi SPEC §6):
```kotlin
import com.google.mediapipe.tasks.genai.llminference.LlmInference
import com.google.mediapipe.tasks.genai.llminference.LlmInference.LlmInferenceOptions

val options = LlmInferenceOptions.builder()
    .setModelPath("/data/local/tmp/llm/model.task")
    .setMaxTokens(1024)
    .setMaxTopK(64)
    .build()

val llm = LlmInference.createFromOptions(context, options)
val raw: String = llm.generateResponse(prompt)   // risposta completa
// streaming opzionale: generateResponseAsync(prompt) + setResultListener { partial, done -> }
llm.close()
```

**Opzioni di configurazione** (con default): `modelPath` (obbligatorio), `maxTokens` (512), `topK` (40), `temperature` (0.8), `randomSeed` (0). Per output più stabile usare una `temperature` bassa (~0.4–0.6).

> Attenzione: tra versioni può cambiare dove si impostano `topK`/`temperature` (su `LlmInferenceOptions` o su `LlmInferenceSession.LlmInferenceSessionOptions`). Se un setter non esiste nella versione risolta, consulta la guida ufficiale (sotto) e tieni la modifica **dentro `MediaPipeLlmEngine`**.

**Scheletro consigliato:**
```kotlin
class MediaPipeLlmEngine(
    private val appContext: Context,
    private val modelPath: String = "/data/local/tmp/llm/model.task",
) : LlmEngine {

    private var llm: LlmInference? = null

    override suspend fun warmUp() = withContext(Dispatchers.Default) {
        val options = LlmInferenceOptions.builder()
            .setModelPath(modelPath)
            .setMaxTokens(1024)
            .setMaxTopK(64)
            .build()
        llm = LlmInference.createFromOptions(appContext, options)
    }

    override suspend fun generate(prompt: String): String =
        withContext(Dispatchers.Default) {
            checkNotNull(llm) { "Call warmUp() first" }.generateResponse(prompt)
        }

    override fun close() { llm?.close(); llm = null }
}
```
- `warmUp()` è lento (carica il modello): chiamalo una volta, in background, mostrando uno stato di caricamento.
- Se serve memoria di conversazione nativa, valutare `LlmInferenceSession` (`createFromOptions`, `addQueryChunk`, `generateResponse`) — ma per questo POC il prompt completo ricomposto a ogni turno è più semplice e prevedibile.

> Esiste anche una guida ufficiale "Function Calling" per Android. La ignoriamo di proposito: con un modello da 1B il **protocollo JSON dello SPEC** (più parser tollerante) è più robusto e controllabile.

---

## Convenzioni
- **Architettura**: MVVM, `ViewModel` + `StateFlow`. La UI osserva lo stato, non chiama mai direttamente `LlmEngine`.
- **Inferenza e tool** girano su `Dispatchers.Default`; la UI resta reattiva.
- **DI manuale** via `AppContainer` (niente Hilt). Il flag `useRealModel` vive qui.
- **Tool simulati**: ogni tool emette uno `AgentStep` (RUNNING→DONE) ed esegue un `delay()` (0.8–1.5s) per rendere visibile il "lavoro".
- **Parsing**: usa `Json { ignoreUnknownKeys = true; isLenient = true }`; estrai sempre il primo blocco `{...}` dalla risposta del modello.
- **Guardrail**: max 8 iterazioni nel loop dell'agente; dopo 2 parse falliti, fallback a messaggio testuale.

---

## Ordine di lavoro (vedi SPEC §13)
1. **M0–M2 con `FakeLlmEngine`** → app completamente dimostrabile, su emulatore. *Fermati qui e verifica il flusso end-to-end.*
2. **M3** → `MediaPipeLlmEngine`, **solo su device fisico**.
3. **M4–M5** → robustezza e rifinitura.

Non tentare M3 finché M2 non funziona e non hai un device fisico adeguato collegato.

---

## Riferimenti
- Guida ufficiale: https://ai.google.dev/edge/mediapipe/solutions/genai/llm_inference/android
- App di esempio (open source): **Google AI Edge Gallery** → https://github.com/google-ai-edge/gallery
- Modello: https://huggingface.co/litert-community/Gemma3-1B-IT
