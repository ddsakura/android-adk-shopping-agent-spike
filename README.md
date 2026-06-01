# Shopping Agent Demo

Android spike project for validating an in-app shopping agent architecture with Google ADK for Android, generated tools, and a real-model boundary.

See [Spike Architecture](docs/spike-architecture.md) for the full architecture, validation notes,
limitations, and phase conclusion.

## Run

```sh
./gradlew :app:assembleDebug
```

Or open this folder in Android Studio and run the `app` configuration.

The debug APK is generated at:

```text
app/build/outputs/apk/debug/app-debug.apk
```

Run local unit tests:

```sh
./gradlew :app:testDebugUnitTest
```

## Run With LM Studio

The `Remote Model` tab now keeps the Android ADK agent/tool loop in the app and sends model inference directly to LM Studio's OpenAI-compatible endpoint.

Start the LM Studio local server with `google/gemma-4-e4b`, then run the app on an emulator and select `Remote Model`.

The Android app calls:

```text
http://10.0.2.2:1234/v1/chat/completions
```

`10.0.2.2` is the emulator alias for the host machine. For a physical device, change `LmStudioModelProvider` to a reachable development host.

Before running the Android app, you can smoke-test LM Studio and the selected model:

```sh
./tools/lmstudio-tool-smoke-test.sh
./tools/lmstudio-tool-flow-smoke-test.sh
./tools/lmstudio-multiturn-smoke-test.sh
```

The multi-turn smoke test runs this conversation against LM Studio:

```text
User: 我想找 3000 元以下適合通勤的藍牙耳機
User: 那有沒有便宜一點的？
User: 不要入耳式
User: 那最推薦哪個？
```

It validates that the model can keep shopping context across turns, request tools when it needs fresh product data, and produce a final recommendation from the accumulated conversation.

## Optional Gemini Proxy

Gemini still uses a local development proxy because the Gemini API key should not be placed in the APK.

Start the proxy:

```sh
GEMINI_API_KEY=your_key_here node tools/local-model-proxy/server.mjs
```

Then point `RemoteModelProvider` to `GeminiModelProvider`.

```text
http://10.0.2.2:8787/model/generate
```

## Current Scope

- No shopping backend
- Real model calls are optional and default to direct LM Studio local inference
- Hardcoded product data
- The API key is not stored in the Android project or APK
- UI can switch between `Mock`, `ADK`, and `Remote Model` backends
- `Remote Model` keeps a single ADK in-memory session for the current conversation
- Single Jetpack Compose screen
- Cleartext HTTP is enabled only for local emulator-to-host spike traffic

## Architecture

```mermaid
flowchart TD
    UI["Compose UI"] --> VM["ShoppingAgentViewModel"]
    VM --> Mock["MockShoppingAgent"]
    VM --> AdkNoModel["ADK skeleton"]
    VM --> Remote["Remote Model mode"]

    Mock --> LocalTools["SearchProductsTool + CompareProductsTool"]

    AdkNoModel --> Registry["AdkToolRegistry"]
    Registry --> Generated["KSP generated FunctionTool wrappers"]
    Generated --> LocalTools

    Remote --> Runner["ADK InMemoryRunner + LlmAgent"]
    Runner --> HttpModel["HttpRemoteModel"]
    HttpModel --> Mapper["OpenAiCompatibleJsonMapper"]
    Mapper --> LmStudio["LM Studio"]
    LmStudio --> Mapper
    Mapper --> HttpModel
    HttpModel --> Runner
    Runner --> Generated
    Runner --> Events["ADK Events"]
    Events --> Mapper["AdkEventMapper"]
    Mapper --> VM
```

## Extension Points

- Keep `SearchProductsTool` and `CompareProductsTool` as the current tool contract shape.
- Add more ADK-facing tool methods with `@Tool`, `@Param`, and generated KSP tool bindings.
- Add more `RemoteModelJsonMapper` implementations for additional model providers.
- Move `FakeProductRepository` behind a repository interface when a real shopping backend exists.
- Keep mapping ADK execution events to `AgentStep` so the UI can render tool-calling progress.

## ADK Tool Spike Notes

- `AdkToolRegistry` references KSP-generated `generatedTools()` extensions so builds fail if tool generation breaks.
- `AdkShoppingAgent` builds an ADK `LlmAgent` and `InMemoryRunner` when a `ModelProvider` supplies a model.
- `NoModelProvider` is used by the `ADK` tab to validate generated tools without calling a model.
- The `ADK` UI mode currently verifies generated tools are loadable and intentionally skips model calls.
- The `Remote Model` UI mode keeps Android ADK as the agent/tool runtime and uses `HttpRemoteModel` plus `OpenAiCompatibleJsonMapper` for direct LM Studio inference.
- `GeminiModelProvider` and `GeminiJsonMapper` remain available for the optional Gemini proxy path.
- The mock app still uses typed `Product` objects internally.
- The ADK-facing tool methods currently use simple `String` inputs/outputs because ADK 0.2.0 KSP generation did not accept `List<Product>` tool returns in this spike.
- ADK 0.2.0 generates wrapper class names from Kotlin function names, so ADK-facing methods use a `ForAgent` suffix to avoid colliding with hand-written tool class names.

## Decision Record

- Keep the agent and tool workflow in Android for this spike; otherwise it stops validating ADK for Android.
- Do not put real Gemini/API keys in the APK.
- Treat remote infrastructure as a model/credential boundary, not as a replacement for the Android ADK agent.
- Prefer direct LM Studio for local no-key testing.
- Use the local Gemini proxy only when testing Gemini cloud models.
- Keep product data hardcoded until the ADK/tool architecture is worth carrying forward.

## Spike Conclusion

- ADK for Android can host an in-app `LlmAgent`, generated tools, and an event-driven tool loop.
- KSP generation is useful because broken tool generation becomes a compile/build failure.
- The event stream is rich enough to build a visible execution trace in Compose.
- Tool API design matters: simple scalar/string contracts worked better than returning nested `List<Product>` in ADK 0.2.0.
- A remote model boundary still preserves the value of Android ADK as long as Android owns the agent/tool workflow.
- The current real-model integration can use LM Studio directly. A production cloud model version still needs a proper authenticated model gateway.
- Multi-turn context works through the ADK session path: follow-up questions can reuse prior shopping context and either call tools again or answer directly from conversation history.

## Final Notes

This spike is complete for feasibility:

```text
Compose UI
-> ViewModel
-> Android ADK InMemoryRunner / LlmAgent
-> LM Studio local model
-> model tool_calls
-> Android ADK generated tools
-> app-side SearchProductsTool / CompareProductsTool
-> tool results back to model
-> final recommendation
```

What this proved:

- Android ADK can run the agent/tool workflow inside the app.
- A real local LLM can drive ADK tool calls through an OpenAI-compatible adapter.
- The tool workflow can stay in Android while the model is replaceable.
- The UI can show useful trace/debug evidence for model calls, tool calls, and tool responses.
- The `Remote Model` mode can preserve a short multi-turn shopping conversation in one ADK session.

What this did not prove yet:

- ADK is clearly better than a hand-written orchestrator for this small two-tool flow.
- Broad multi-intent shopping conversations are easier with ADK.
- Cloud model production deployment is not proven; a Gemini production path still needs a secure authenticated gateway.

The next spike should focus on broader ADK value, not basic ADK feasibility.
