# Shopping Agent Demo

Android spike project for validating an in-app shopping agent architecture with fake tool calling.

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

## Current Scope

- No real backend
- No paid API
- Hardcoded product data
- ADK Android dependencies are included, but runtime still uses a mock keyword parser
- UI can switch between `Mock`, `ADK`, and `Remote Model` skeleton backends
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
    Runner --> FakeModel["FakeRemoteModel"]
    FakeModel --> Generated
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
- `AdkShoppingAgent` can build an ADK `LlmAgent` and `InMemoryRunner` when a `ModelProvider` supplies a model later.
- `NoModelProvider` is the default to avoid placing Gemini API keys in the Android app.
- The project does not instantiate `Gemini` or provide an API key yet, so this branch does not call any cloud model.
- The `ADK` UI mode currently verifies generated tools are loadable and intentionally skips model calls.
- The `Remote Model` UI mode keeps Android ADK as the agent/tool runtime and uses `FakeRemoteModel` to exercise the ADK runner/tool loop without network or API keys.
- The mock app still uses typed `Product` objects internally.
- The ADK-facing tool methods currently use simple `String` inputs/outputs because ADK 0.2.0 KSP generation did not accept `List<Product>` tool returns in this spike.
- ADK 0.2.0 generates wrapper class names from Kotlin function names, so ADK-facing methods use a `ForAgent` suffix to avoid colliding with hand-written tool class names.

## Decision Record

- Keep the agent and tool workflow in Android for this spike; otherwise it stops validating ADK for Android.
- Do not put real Gemini/API keys in the APK.
- Treat remote infrastructure as a model/credential boundary, not as a replacement for the Android ADK agent.
- Use `FakeRemoteModel` until there is an explicit secure remote model provider.
- Keep product data hardcoded until the ADK/tool architecture is worth carrying forward.

## Spike Conclusion

- ADK for Android can host an in-app `LlmAgent`, generated tools, and an event-driven tool loop.
- KSP generation is useful because broken tool generation becomes a compile/build failure.
- The event stream is rich enough to build a visible execution trace in Compose.
- Tool API design matters: simple scalar/string contracts worked better than returning nested `List<Product>` in ADK 0.2.0.
- A remote model boundary still preserves the value of Android ADK as long as Android owns the agent/tool workflow.
- The next real integration should implement a secure `ModelProvider`, not move the full agent to a backend.
