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
| `Remote Model` | Run the Android ADK agent/tool loop with direct LM Studio local inference. | Yes | Real, optional |

This is a local spike configuration. The Android manifest enables cleartext HTTP so the emulator can call LM Studio on the host machine through `10.0.2.2`. A production app should replace this with HTTPS and a proper model gateway when needed.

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
- `RemoteModelJsonMapper`
- `OpenAiCompatibleJsonMapper`
- `LmStudioModelProvider`
- `GeminiModelProvider`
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
-> OpenAiCompatibleJsonMapper
-> LM Studio local server
-> function call response
-> function call: searchProductsForAgent
-> generated SearchProducts tool
-> function call: compareProductsForAgent
-> generated CompareProducts tool
-> final model response
-> AdkEventMapper
-> UI trace + product cards
```

`HttpRemoteModel` delegates provider JSON formatting to `RemoteModelJsonMapper`. The current default is `OpenAiCompatibleJsonMapper`, which converts ADK `LlmRequest` values into LM Studio/OpenAI-compatible chat completion requests and converts `tool_calls` back into ADK `FunctionCall` responses.

Gemini remains available through `GeminiModelProvider` and `GeminiJsonMapper`, but it requires a local proxy because the Gemini API key should not be placed in the APK.

This keeps the architecture aligned with the spike goal:

- Android owns the ADK agent.
- Android owns the tool workflow.
- Android receives and maps ADK events.
- The model boundary provides model inference only for LM Studio, or model inference plus credential handling for Gemini.

Run LM Studio with `google/gemma-4-e4b`, then run the app on an emulator and choose `Remote Model`. The app calls `http://10.0.2.2:1234/v1/chat/completions`, where `10.0.2.2` is the emulator alias for the host machine.

Smoke-test LM Studio and the selected model before running the app:

```sh
./tools/lmstudio-tool-smoke-test.sh
./tools/lmstudio-tool-flow-smoke-test.sh
./tools/lmstudio-multiturn-smoke-test.sh
```

For Gemini, start the local proxy and point `RemoteModelProvider` to `GeminiModelProvider`:

```sh
GEMINI_API_KEY=your_key_here node tools/local-model-proxy/server.mjs
```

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
- The `Remote Model` path can call a real local LM Studio model without a proxy.
- The Gemini path can call a real cloud model without placing the API key in the APK.
- The `Remote Model` path can preserve multi-turn conversation state through a single ADK in-memory session.

## Important Findings

- ADK for Android can host an in-app agent/tool workflow.
- KSP generation is useful because tool generation failures become build failures.
- ADK events are rich enough to build a visible execution trace.
- Tool API shape matters. In this spike, simple `String` and scalar contracts worked better than returning `List<Product>` from ADK-facing tools.
- ADK generated wrapper names are derived from function names, so function names can collide with hand-written class names.
- A remote model boundary can preserve the value of Android ADK if Android still owns the agent and tools.
- Moving the whole shopping agent to a backend would stop validating ADK for Android.
- Gemini function calling maps closely to the ADK loop: model returns `functionCall`, ADK executes the tool, then the tool result goes back to the model.
- LM Studio's OpenAI-compatible `tool_calls` format also maps cleanly to the ADK loop.
- Multi-turn behavior is not only a UI concern. The ViewModel retains the ADK runner for the current conversation, so the same `userId` and `sessionId` can accumulate ADK events and model history across turns.

## Security Decision

Do not place a real Gemini/API key in the Android APK.

The local development path is:

```text
Android ADK agent/tool workflow
-> LM Studio local endpoint
-> local model
```

The Gemini development path is:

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
- `OpenAiCompatibleJsonMapper`

Run:

```sh
./gradlew :app:testDebugUnitTest
```

Build:

```sh
./gradlew :app:assembleDebug
```

LM Studio provider smoke tests:

```sh
./tools/lmstudio-tool-smoke-test.sh
./tools/lmstudio-tool-flow-smoke-test.sh
./tools/lmstudio-multiturn-smoke-test.sh
```

## Phase 1 Conclusion

Phase 1 is complete:

> Android ADK can run an in-app shopping agent/tool workflow and expose enough events to render a useful execution trace and recommendation UI.

## Phase 2 Direction

Phase 2 completed the real local model path by replacing the fake remote boundary with `HttpRemoteModel`, provider-specific JSON mappers, and a direct LM Studio provider. This validates the real model segment while keeping the agent/tool workflow in Android.

Remaining production gaps:

- Replace any cloud-model local proxy with an authenticated model gateway.
- Add UI-visible handling for invalid model tool args.
- Add multi-intent scenarios to test whether ADK provides value beyond feasibility.

## Phase 3: Multi-Turn Conversation

Phase 3 adds a chat-style UI and keeps one ADK `InMemoryRunner` for the current `Remote Model` conversation. This preserves the same ADK session:

```text
userId = demo-user
sessionId = demo-session
```

The validated multi-turn flow is:

```text
User: 我想找 3000 元以下適合通勤的藍牙耳機
Agent: Calls searchProductsForAgent, calls compareProductsForAgent, then recommends products.

User: 那有沒有便宜一點的？
Agent: Reuses prior shopping context and refines the answer.

User: 不要入耳式
Agent: Treats this as a new constraint, calls tools again, and recommends open-fit options.

User: 那最推薦哪個？
Agent: Uses the accumulated constraints and recommends the best fit.
```

This phase validates that ADK can help carry conversation state across turns when Android keeps the session alive. The model may call tools again when the user adds a constraint, or answer directly when the existing session context is enough.

Verification used:

```sh
./tools/lmstudio-multiturn-smoke-test.sh
./gradlew :app:testDebugUnitTest
./gradlew :app:assembleDebug
```

The emulator was also checked with the Android CLI path:

```sh
android run --device=Pixel_10_Pro --apks=app/build/outputs/apk/debug/app-debug.apk
android layout --device=Pixel_10_Pro --pretty
android screen capture -o=/private/tmp/android-adk-multiturn.png
```

Manual emulator validation confirmed that a follow-up such as `cheaper` can be answered in the context of the previous shopping request. In that specific emulator run, the second turn returned `modelFunctionCalls = 0`, which means the model answered from the retained session context instead of calling a tool again.

## Final Spike Result

This spike is complete for the original goal:

> Verify that an Android app can host a Google ADK agent/tool workflow and connect it to a real model without moving the shopping agent to a backend.

The completed path is:

```text
Compose UI
-> ShoppingAgentViewModel
-> Android ADK InMemoryRunner / LlmAgent
-> HttpRemoteModel
-> OpenAiCompatibleJsonMapper
-> LM Studio + google/gemma-4-e4b
-> model tool_calls
-> ADK generated FunctionTool wrappers
-> SearchProductsTool / CompareProductsTool
-> tool responses back to model
-> final Traditional Chinese recommendation
-> UI trace, debug summary, recommendations, loading, and error states
```

Final classification:

```text
Feasibility: proven
Short multi-turn feasibility: proven
Value over hand-written orchestration: partially explored, not fully proven
Production readiness: not the goal of this spike
```

The most important learning is that ADK's value is not in making a single tool call possible. A small hand-written orchestrator could do that. ADK starts to matter when the app needs a standard way to declare tools, run model/tool/model loops, preserve event traces, retain session history, and swap model providers while keeping app-side tools in Android.

Recommended next spike:

- Add multiple user intents: search, compare two named products, ask whether one product fits a scenario, refine budget, and exclude a preference.
- Compare the ADK implementation against a small hand-written orchestrator.
- Decide whether ADK reduces complexity enough to become the default agent layer for future Android experiments.
