# Shopping Agent Demo

Android spike project for validating an in-app shopping agent architecture with fake tool calling.

## Run

```sh
./gradlew :app:assembleDebug
```

Or open this folder in Android Studio and run the `app` configuration.

The debug APK is generated at:

```text
app/build/outputs/apk/debug/app-debug.apk
```

## Current Scope

- No real backend
- No paid API
- Hardcoded product data
- ADK Android dependencies are included, but runtime still uses a mock keyword parser
- UI can switch between `Mock`, `ADK`, and `Server Proxy` skeleton backends
- Single Jetpack Compose screen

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
- The mock app still uses typed `Product` objects internally.
- The ADK-facing tool methods currently use simple `String` inputs/outputs because ADK 0.2.0 KSP generation did not accept `List<Product>` tool returns in this spike.
- ADK 0.2.0 generates wrapper class names from Kotlin function names, so ADK-facing methods use a `ForAgent` suffix to avoid colliding with hand-written tool class names.

## Server Proxy Spike Notes

- `ShoppingAgentService` defines the future Android-to-backend contract.
- `FakeShoppingAgentService` returns static data and does not make network calls.
- The intended production direction is to keep Gemini/API credentials on a backend proxy, not in the APK.
