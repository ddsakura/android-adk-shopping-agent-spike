# Shopping Agent Demo Spike Architecture

This spike validates whether Google ADK for Android can run an in-app agent, generated tools, and a tool-calling workflow inside an Android app.

It is not a full shopping app, and it is not a server-side ADK prototype. The main question is:

> Can Android own the ADK agent/tool workflow while a future remote boundary only handles model inference and credentials?

## Modes

The app has three selectable backend modes in the Compose UI.

| Mode | Purpose | ADK used? | Model call? |
| --- | --- | --- | --- |
| `Mock` | Validate UI and local recommendation flow quickly. | No | No |
| `ADK` | Validate ADK dependencies, KSP tool generation, and tool registry wiring. | Yes | No |
| `Remote Model` | Run the Android ADK agent/tool loop with a local proxy to a real Gemini model. | Yes | Real, optional |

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
    Generated --> LocalTools
    Runner --> Events["ADK Events"]
    Events --> Mapper["AdkEventMapper"]
    Mapper --> VM
```

## Main Components

Data:

- `Product`
- `FakeProductRepository`

Tools:

- `SearchProductsTool`
- `CompareProductsTool`

Agent layer:

- `MockShoppingAgent`
- `AdkShoppingAgent`
- `AdkToolRegistry`
- `ModelProvider`
- `NoModelProvider`
- `RemoteModelProvider`
- `HttpRemoteModel`
- `GeminiJsonMapper`
- `FakeRemoteModelProvider`
- `FakeRemoteModel`
- `AdkEventMapper`

UI layer:

- `ShoppingAgentScreen`
- `ShoppingAgentViewModel`
- `AgentBackend`

## Mode Details

### Mock

`Mock` does not use ADK. It keeps the UI and recommendation flow simple:

```text
Compose UI
-> ShoppingAgentViewModel
-> MockShoppingAgent
-> SearchProductsTool / CompareProductsTool
-> AgentResult
-> UI steps + product cards
```

This mode is useful for quick iteration on UI state and hardcoded product behavior.

### ADK

`ADK` loads the Android ADK tool layer but intentionally has no model:

```text
Compose UI
-> ShoppingAgentViewModel
-> AdkShoppingAgent
-> AdkToolRegistry
-> KSP generated FunctionTool wrappers
```

This mode validates:

- ADK Android dependency wiring
- KSP processor wiring
- `@Tool` / `@Param` generated wrappers
- compile-time failure if generated tools break

It does not call Gemini, does not need an API key, and does not produce recommendations.

### Remote Model

`Remote Model` is the most important mode for the original spike goal. Android still owns the ADK runtime:

```text
User input
-> ADK InMemoryRunner
-> LlmAgent
-> HttpRemoteModel
-> local Gemini proxy
-> Gemini API
-> function call response
-> function call: searchProductsForAgent
-> generated SearchProducts tool
-> function call: compareProductsForAgent
-> generated CompareProducts tool
-> final model response
-> AdkEventMapper
-> UI trace + product cards
```

`HttpRemoteModel` converts ADK `LlmRequest` values into Gemini REST requests and converts Gemini responses back into ADK `LlmResponse` values. A tiny local proxy holds `GEMINI_API_KEY` and forwards requests to Gemini. The proxy does not execute shopping tools and does not own the shopping agent.

This keeps the architecture aligned with the spike goal:

- Android owns the ADK agent.
- Android owns the tool workflow.
- Android receives and maps ADK events.
- The remote boundary provides model inference/credential handling only.

Run the local proxy:

```sh
GEMINI_API_KEY=your_key_here node tools/local-model-proxy/server.mjs
```

Then run the app on an emulator and choose `Remote Model`. The app calls `http://10.0.2.2:8787/model/generate`, where `10.0.2.2` is the emulator alias for the host machine.

## What Was Validated

This phase validates:

- Android project setup can use ADK for Android `0.2.0`.
- KSP can generate ADK `FunctionTool` wrappers from `@Tool` methods.
- Android can build an ADK `LlmAgent`.
- Android can run an ADK `InMemoryRunner`.
- ADK can execute generated tool wrappers inside the app.
- Tool responses return through the ADK event stream.
- ADK events can be mapped into Compose-friendly execution steps.
- Tool results can be mapped back into app state and product cards.
- The whole flow can run without server-side ADK.
- The `Remote Model` path can call a real Gemini model without placing the API key in the APK.

## Important Findings

- ADK for Android can host an in-app agent/tool workflow.
- KSP generation is useful because tool generation failures become build failures.
- ADK events are rich enough to build a visible execution trace.
- Tool API shape matters. In this spike, simple `String` and scalar contracts worked better than returning `List<Product>` from ADK-facing tools.
- ADK generated wrapper names are derived from function names, so function names can collide with hand-written class names.
- A remote model boundary can preserve the value of Android ADK if Android still owns the agent and tools.
- Moving the whole shopping agent to a backend would stop validating ADK for Android.
- Gemini function calling maps closely to the ADK loop: model returns `functionCall`, ADK executes the tool, then the tool result goes back to the model.

## Security Decision

Do not place a real Gemini/API key in the Android APK.

The development path is:

```text
Android ADK agent/tool workflow
-> local model proxy
-> Gemini API
```

The production direction is the same boundary with a real authenticated gateway:

```text
Android ADK agent/tool workflow
-> secure remote model provider
-> Gemini or another model backend
```

The remote side should hold credentials and perform model inference. It should not replace the Android ADK agent unless the project goal changes.

## Tests

Current unit tests cover:

- `SearchProductsTool`
- `CompareProductsTool`
- `FakeRemoteModel`
- `AdkEventMapper`

Run:

```sh
./gradlew :app:testDebugUnitTest
```

Build:

```sh
./gradlew :app:assembleDebug
```

## Phase 1 Conclusion

Phase 1 is complete:

> Android ADK can run an in-app shopping agent/tool workflow and expose enough events to render a useful execution trace and recommendation UI.

## Phase 2 Direction

Phase 2 has started by replacing the fake remote boundary with `HttpRemoteModel` and a local Gemini proxy. This now validates the real model segment while keeping the agent/tool workflow in Android.

Remaining production gaps:

- Replace the local proxy with an authenticated model gateway.
- Add UI-visible handling for invalid model tool args.
- Add multi-intent and multi-turn scenarios to test whether ADK provides value beyond feasibility.
