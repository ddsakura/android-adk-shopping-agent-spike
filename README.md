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

## Run With A Real Gemini Model

The `Remote Model` tab now keeps the Android ADK agent/tool loop in the app and sends only model inference to a local development proxy. The Gemini API key stays on your computer, not in the APK.

Start the proxy:

```sh
GEMINI_API_KEY=your_key_here node tools/local-model-proxy/server.mjs
```

Then run the app on an emulator and select `Remote Model`.

The Android app calls:

```text
http://10.0.2.2:8787/model/generate
```

`10.0.2.2` is the emulator alias for the host machine. For a physical device, change `RemoteModelProvider` to a reachable development host.

## Current Scope

- No shopping backend
- Real model calls are optional and go through the local development proxy
- Hardcoded product data
- The API key is not stored in the Android project or APK
- UI can switch between `Mock`, `ADK`, and `Remote Model` backends
- Single Jetpack Compose screen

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
    HttpModel --> Proxy["Local Gemini proxy"]
    Proxy --> Gemini["Gemini API"]
    Gemini --> HttpModel
    HttpModel --> Runner
    Runner --> Generated
    Runner --> Events["ADK Events"]
    Events --> Mapper["AdkEventMapper"]
    Mapper --> VM
```

## ADK Replacement Points

- Replace `MockShoppingAgent` with an ADK-backed agent runner using `google-adk-kotlin-core-android`.
- Keep `SearchProductsTool` and `CompareProductsTool` as the first tool contract shape.
- Convert tool classes to ADK tools with `@Tool`, `@Param`, and generated KSP tool bindings.
- Move `FakeProductRepository` behind a repository interface when a real backend exists.
- Map ADK execution events to `AgentStep` so the UI can keep rendering tool-calling progress.

## ADK Tool Spike Notes

- `AdkToolRegistry` references KSP-generated `generatedTools()` extensions so builds fail if tool generation breaks.
- `AdkShoppingAgent` builds an ADK `LlmAgent` and `InMemoryRunner` when a `ModelProvider` supplies a model.
- `NoModelProvider` is the default to avoid placing Gemini API keys in the Android app.
- The `ADK` UI mode currently verifies generated tools are loadable and intentionally skips model calls.
- The `Remote Model` UI mode keeps Android ADK as the agent/tool runtime and uses `HttpRemoteModel` plus `tools/local-model-proxy/server.mjs` for real Gemini inference.
- The mock app still uses typed `Product` objects internally.
- The ADK-facing tool methods currently use simple `String` inputs/outputs because ADK 0.2.0 KSP generation did not accept `List<Product>` tool returns in this spike.
- ADK 0.2.0 generates wrapper class names from Kotlin function names, so ADK-facing methods use a `ForAgent` suffix to avoid colliding with hand-written tool class names.

## Decision Record

- Keep the agent and tool workflow in Android for this spike; otherwise it stops validating ADK for Android.
- Do not put real Gemini/API keys in the APK.
- Treat remote infrastructure as a model/credential boundary, not as a replacement for the Android ADK agent.
- Use the local Gemini proxy for development-only real model calls.
- Keep product data hardcoded until the ADK/tool architecture is worth carrying forward.

## Spike Conclusion

- ADK for Android can host an in-app `LlmAgent`, generated tools, and an event-driven tool loop.
- KSP generation is useful because broken tool generation becomes a compile/build failure.
- The event stream is rich enough to build a visible execution trace in Compose.
- Tool API design matters: simple scalar/string contracts worked better than returning nested `List<Product>` in ADK 0.2.0.
- A remote model boundary still preserves the value of Android ADK as long as Android owns the agent/tool workflow.
- The current real-model integration uses a local development proxy. A production version still needs a proper authenticated model gateway.
