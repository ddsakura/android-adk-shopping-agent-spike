#!/usr/bin/env bash
set -euo pipefail

BASE_URL="${LMSTUDIO_BASE_URL:-http://localhost:1234}"
MODEL="${LMSTUDIO_MODEL:-gemma-4-e4b}"

WORK_DIR="$(mktemp -d)"
trap 'rm -rf "$WORK_DIR"' EXIT

MESSAGES_FILE="$WORK_DIR/messages.json"
REQUEST_FILE="$WORK_DIR/request.json"
RESPONSE_FILE="$WORK_DIR/response.json"

SYSTEM_PROMPT="You are a shopping assistant. Use the available tools when product search or product comparison is needed. Preserve the user's shopping context across turns. If the user says phrases like 便宜一點, 不要入耳式, or 最推薦哪個, treat them as refinements to the prior shopping request. Use category=earphone for 耳機 or 藍牙耳機. Use category=any when the category is unclear. Use maxPrice=3000 for 3000 元以下 or 三千以內. Use preferredTag=commute when the user mentions 通勤 or when commute is part of the prior context. Reply in Traditional Chinese after tool results are provided."

SEARCH_RESULT_DEFAULT="earphone-001: MetroBuds Lite, price=1890, tags=bluetooth|commute|lightweight, description=Light earbuds for daily commute.
earphone-002: QuietGo ANC, price=2990, tags=bluetooth|commute|anc, description=Noise-cancelling earbuds for train and bus rides.
earphone-004: DailyPods Mini, price=2490, tags=bluetooth|commute|compact, description=Compact earbuds with stable connection."

SEARCH_RESULT_CHEAPER="earphone-001: MetroBuds Lite, price=1890, tags=bluetooth|commute|lightweight, description=Light earbuds for daily commute.
earphone-004: DailyPods Mini, price=2490, tags=bluetooth|commute|compact, description=Compact earbuds with stable connection."

SEARCH_RESULT_NO_IN_EAR="earphone-005: CityRide OpenFit, price=2790, tags=bluetooth|commute|open_fit, description=Open-fit earbuds for commuting without an in-ear seal.
earphone-004: DailyPods Mini, price=2490, tags=bluetooth|commute|compact, description=Compact earbuds with stable connection."

COMPARE_RESULT_DEFAULT="earphone-002: QuietGo ANC -- recommended because it has ANC and matches commute under 3000.
earphone-004: DailyPods Mini -- recommended because it is compact and commute-friendly.
earphone-001: MetroBuds Lite -- budget pick for lightweight commuting."

COMPARE_RESULT_CHEAPER="earphone-001: MetroBuds Lite -- cheapest commute-friendly option.
earphone-004: DailyPods Mini -- still cheaper than QuietGo ANC and compact for commuting."

COMPARE_RESULT_NO_IN_EAR="earphone-005: CityRide OpenFit -- best fit because it avoids in-ear sealing and still matches commute.
earphone-004: DailyPods Mini -- backup option if compact design matters more."

write_request() {
  cat > "$REQUEST_FILE" <<JSON
{
  "model": "$MODEL",
  "messages": $(cat "$MESSAGES_FILE"),
  "tools": [
    {
      "type": "function",
      "function": {
        "name": "searchProductsForAgent",
        "description": "Search hardcoded shopping products by category and optional maximum price.",
        "parameters": {
          "type": "object",
          "properties": {
            "category": {
              "type": "string",
              "description": "Product category to search. Use earphone for Bluetooth earbuds, or any for all categories.",
              "enum": ["earphone", "any"]
            },
            "maxPrice": {
              "type": "integer",
              "description": "Maximum product price in local currency. Use 0 if there is no budget."
            }
          },
          "required": ["category", "maxPrice"]
        }
      }
    },
    {
      "type": "function",
      "function": {
        "name": "compareProductsForAgent",
        "description": "Compare search results and explain which products best match a preferred tag.",
        "parameters": {
          "type": "object",
          "properties": {
            "searchResults": {
              "type": "string",
              "description": "Search result text returned by searchProductsForAgent."
            },
            "preferredTag": {
              "type": "string",
              "description": "Preferred product tag, such as commute. Use none if there is no preference.",
              "enum": ["commute", "none"]
            }
          },
          "required": ["searchResults", "preferredTag"]
        }
      }
    }
  ],
  "tool_choice": "auto",
  "temperature": 0
}
JSON
}

post_request() {
  write_request
  curl --silent --show-error \
    "$BASE_URL/v1/chat/completions" \
    -H "Content-Type: application/json" \
    -d @"$REQUEST_FILE" \
    -o "$RESPONSE_FILE"
}

node_update_messages() {
  node - "$MESSAGES_FILE" "$@" <<'NODE'
const fs = require('node:fs');
const messagesFile = process.argv[2];
const mode = process.argv[3];

if (mode === 'init') {
  const systemPrompt = process.argv[4];
  fs.writeFileSync(messagesFile, JSON.stringify([{ role: 'system', content: systemPrompt }], null, 2));
  process.exit(0);
}

const messages = JSON.parse(fs.readFileSync(messagesFile, 'utf8'));

if (mode === 'append-user') {
  const content = process.argv[4];
  messages.push({ role: 'user', content });
  fs.writeFileSync(messagesFile, JSON.stringify(messages, null, 2));
  process.exit(0);
}

if (mode === 'append-assistant') {
  const responseFile = process.argv[4];
  const response = JSON.parse(fs.readFileSync(responseFile, 'utf8'));
  const message = response.choices?.[0]?.message;
  if (!message) throw new Error('Response has no assistant message');

  const assistant = {
    role: 'assistant',
    content: message.content ?? '',
  };
  if (message.tool_calls?.length) {
    assistant.tool_calls = message.tool_calls;
  }
  messages.push(assistant);
  fs.writeFileSync(messagesFile, JSON.stringify(messages, null, 2));
  process.exit(0);
}

if (mode === 'append-tool') {
  const toolCallId = process.argv[4];
  const name = process.argv[5];
  const content = process.argv[6];
  messages.push({
    role: 'tool',
    tool_call_id: toolCallId,
    name,
    content,
  });
  fs.writeFileSync(messagesFile, JSON.stringify(messages, null, 2));
  process.exit(0);
}

throw new Error(`Unknown mode: ${mode}`);
NODE
}

json_value() {
  local file="$1"
  local expression="$2"
  node - "$file" "$expression" <<'NODE'
const fs = require('node:fs');
const file = process.argv[2];
const expression = process.argv[3];
const json = JSON.parse(fs.readFileSync(file, 'utf8'));
const value = Function('json', `return ${expression}`)(json);
if (typeof value === 'object') {
  console.log(JSON.stringify(value));
} else if (value !== undefined && value !== null) {
  console.log(String(value));
}
NODE
}

assert_response_content() {
  local turn="$1"
  shift
  node - "$RESPONSE_FILE" "$turn" "$@" <<'NODE'
const fs = require('node:fs');
const responseFile = process.argv[2];
const turn = process.argv[3];
const requiredTerms = process.argv.slice(4);
const json = JSON.parse(fs.readFileSync(responseFile, 'utf8'));
const content = json.choices?.[0]?.message?.content ?? '';

if (!content.trim()) {
  console.error(`FAIL: ${turn} produced no final assistant content.`);
  console.error(JSON.stringify(json, null, 2));
  process.exit(1);
}

const missing = requiredTerms.filter(term => !content.includes(term));
if (missing.length) {
  console.error(`FAIL: ${turn} final answer missed expected context terms: ${missing.join(', ')}`);
  console.error(`Content: ${content}`);
  process.exit(1);
}

console.log(`${turn} final answer:`);
console.log(content);
NODE
}

assert_no_provider_error() {
  local context="$1"
  node - "$RESPONSE_FILE" "$context" <<'NODE'
const fs = require('node:fs');
const responseFile = process.argv[2];
const context = process.argv[3];
const json = JSON.parse(fs.readFileSync(responseFile, 'utf8'));

if (json.error) {
  console.error(`FAIL: ${context} provider returned an error.`);
  console.error(JSON.stringify(json.error, null, 2));
  process.exit(1);
}

if (!json.choices?.[0]?.message) {
  console.error(`FAIL: ${context} response has no assistant message.`);
  console.error(JSON.stringify(json, null, 2));
  process.exit(1);
}
NODE
}

tool_result_for_call() {
  local tool_name="$1"
  local turn_key="$2"

  if [[ "$tool_name" == "searchProductsForAgent" ]]; then
    case "$turn_key" in
      cheaper) printf "%s" "$SEARCH_RESULT_CHEAPER" ;;
      no_in_ear|recommend) printf "%s" "$SEARCH_RESULT_NO_IN_EAR" ;;
      *) printf "%s" "$SEARCH_RESULT_DEFAULT" ;;
    esac
    return
  fi

  if [[ "$tool_name" == "compareProductsForAgent" ]]; then
    case "$turn_key" in
      cheaper) printf "%s" "$COMPARE_RESULT_CHEAPER" ;;
      no_in_ear|recommend) printf "%s" "$COMPARE_RESULT_NO_IN_EAR" ;;
      *) printf "%s" "$COMPARE_RESULT_DEFAULT" ;;
    esac
    return
  fi

  printf "Unknown tool: %s" "$tool_name"
}

run_turn() {
  local turn_label="$1"
  local turn_key="$2"
  local user_message="$3"

  echo "==== $turn_label ===="
  echo "User: $user_message"
  node_update_messages append-user "$user_message"

  for step in 1 2 3 4; do
    post_request
    echo
    echo "$turn_label step $step raw response:"
    cat "$RESPONSE_FILE"
    echo
    echo

    assert_no_provider_error "$turn_label step $step"
    node_update_messages append-assistant "$RESPONSE_FILE"

    local tool_count
    tool_count="$(json_value "$RESPONSE_FILE" "json.choices?.[0]?.message?.tool_calls?.length ?? 0")"

    if [[ "$tool_count" == "0" ]]; then
      return
    fi

    for ((index = 0; index < tool_count; index++)); do
      local tool_id
      local tool_name
      local tool_result
      tool_id="$(json_value "$RESPONSE_FILE" "json.choices[0].message.tool_calls[$index].id || 'call_${turn_key}_${step}_${index}'")"
      tool_name="$(json_value "$RESPONSE_FILE" "json.choices[0].message.tool_calls[$index].function.name")"
      tool_result="$(tool_result_for_call "$tool_name" "$turn_key")"

      echo "$turn_label tool result -> $tool_name"
      node_update_messages append-tool "$tool_id" "$tool_name" "$tool_result"
    done
  done

  echo "FAIL: $turn_label did not reach a final answer after tool loop limit."
  exit 1
}

echo "LM Studio endpoint: $BASE_URL/v1/chat/completions"
echo "Model: $MODEL"
echo

node_update_messages init "$SYSTEM_PROMPT"

run_turn "Turn 1" "initial" "我想找 3000 元以下適合通勤的藍牙耳機"
assert_response_content "Turn 1" "通勤" "耳機"
echo

run_turn "Turn 2" "cheaper" "那有沒有便宜一點的？"
assert_response_content "Turn 2" "便宜" "耳機"
echo

run_turn "Turn 3" "no_in_ear" "不要入耳式"
assert_response_content "Turn 3" "入耳" "通勤"
echo

run_turn "Turn 4" "recommend" "那最推薦哪個？"
assert_response_content "Turn 4" "推薦"
echo

echo "PASS: LM Studio + model completed the multi-turn smoke flow."
