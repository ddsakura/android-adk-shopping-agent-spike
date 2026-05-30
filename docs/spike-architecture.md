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
| `Remote Model` | Run the Android ADK agent/tool loop with a fake model boundary. | Yes | Fake only |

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
-> FakeRemoteModel
-> function call: searchProductsForAgent
-> generated SearchProducts tool
-> function call: compareProductsForAgent
-> generated CompareProducts tool
-> final model response
-> AdkEventMapper
-> UI trace + product cards
```

`FakeRemoteModel` stands in for a future remote model boundary. It does not call the network, but it behaves like a model from ADK's point of view by returning `FunctionCall` responses and final text responses.

This keeps the architecture aligned with the spike goal:

- Android owns the ADK agent.
- Android owns the tool workflow.
- Android receives and maps ADK events.
- A future remote boundary should provide model inference/credential handling only.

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
- The whole flow runs without a Gemini API key, without network calls, and without server-side ADK.

## Important Findings

- ADK for Android can host an in-app agent/tool workflow.
- KSP generation is useful because tool generation failures become build failures.
- ADK events are rich enough to build a visible execution trace.
- Tool API shape matters. In this spike, simple `String` and scalar contracts worked better than returning `List<Product>` from ADK-facing tools.
- ADK generated wrapper names are derived from function names, so function names can collide with hand-written class names.
- A remote model boundary can preserve the value of Android ADK if Android still owns the agent and tools.
- Moving the whole shopping agent to a backend would stop validating ADK for Android.

## Security Decision

Do not place a real Gemini/API key in the Android APK.

The preferred future direction is:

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

The next phase should focus on a secure real `ModelProvider`, not on moving the entire agent to a backend.
