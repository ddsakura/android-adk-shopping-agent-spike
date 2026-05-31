#!/usr/bin/env bash
set -euo pipefail

BASE_URL="${LMSTUDIO_BASE_URL:-http://localhost:1234}"
MODEL="${LMSTUDIO_MODEL:-gemma-4-e4b}"
PROMPT="${1:-我想找 3000 元以下適合通勤的藍牙耳機}"

WORK_DIR="$(mktemp -d)"
trap 'rm -rf "$WORK_DIR"' EXIT

SYSTEM_PROMPT="You are a shopping assistant. Use the available tools when product search or product comparison is needed. Use category=earphone for 耳機 or 藍牙耳機. Use category=any when the category is unclear. Use maxPrice=3000 for 3000 元以下 or 三千以內. Use preferredTag=commute when the user mentions 通勤. Reply in Traditional Chinese after tool results are provided."

SEARCH_RESULT="earphone-001: MetroBuds Lite, price=1890, tags=bluetooth|commute|lightweight, description=Light earbuds for daily commute.
earphone-002: QuietGo ANC, price=2990, tags=bluetooth|commute|anc, description=Noise-cancelling earbuds for train and bus rides.
earphone-004: DailyPods Mini, price=2490, tags=bluetooth|commute|compact, description=Compact earbuds with stable connection."

COMPARE_RESULT="earphone-002: QuietGo ANC -- recommended because it has ANC and matches commute under 3000.
earphone-004: DailyPods Mini -- recommended because it is compact and commute-friendly.
earphone-001: MetroBuds Lite -- budget pick for lightweight commuting."

write_request() {
  local path="$1"
  local messages_json="$2"
  cat > "$path" <<JSON
{
  "model": "$MODEL",
  "messages": $messages_json,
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
  local request_file="$1"
  local response_file="$2"

  curl --silent --show-error \
    "$BASE_URL/v1/chat/completions" \
    -H "Content-Type: application/json" \
    -d @"$request_file" \
    -o "$response_file"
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

assert_json() {
  local file="$1"
  local expression="$2"
  local message="$3"
  node - "$file" "$expression" "$message" <<'NODE'
const fs = require('node:fs');
const file = process.argv[2];
const expression = process.argv[3];
const message = process.argv[4];
const json = JSON.parse(fs.readFileSync(file, 'utf8'));
const ok = Boolean(Function('json', `return ${expression}`)(json));
if (!ok) {
  console.error(`FAIL: ${message}`);
  console.error(JSON.stringify(json, null, 2));
  process.exit(1);
}
NODE
}

messages_initial() {
  node - "$SYSTEM_PROMPT" "$PROMPT" <<'NODE'
const system = process.argv[2];
const prompt = process.argv[3];
console.log(JSON.stringify([
  { role: 'system', content: system },
  { role: 'user', content: prompt },
]));
NODE
}

messages_after_search() {
  local first_response="$1"
  local tool_call_id="$2"
  node - "$SYSTEM_PROMPT" "$PROMPT" "$first_response" "$tool_call_id" "$SEARCH_RESULT" <<'NODE'
const fs = require('node:fs');
const system = process.argv[2];
const prompt = process.argv[3];
const firstResponse = JSON.parse(fs.readFileSync(process.argv[4], 'utf8'));
const toolCallId = process.argv[5];
const searchResult = process.argv[6];
const assistantMessage = firstResponse.choices[0].message;
console.log(JSON.stringify([
  { role: 'system', content: system },
  { role: 'user', content: prompt },
  {
    role: 'assistant',
    content: assistantMessage.content ?? '',
    tool_calls: assistantMessage.tool_calls,
  },
  {
    role: 'tool',
    tool_call_id: toolCallId,
    name: 'searchProductsForAgent',
    content: searchResult,
  },
]));
NODE
}

messages_after_compare() {
  local first_response="$1"
  local search_tool_call_id="$2"
  local second_response="$3"
  local compare_tool_call_id="$4"
  node - "$SYSTEM_PROMPT" "$PROMPT" "$first_response" "$search_tool_call_id" "$SEARCH_RESULT" "$second_response" "$compare_tool_call_id" "$COMPARE_RESULT" <<'NODE'
const fs = require('node:fs');
const system = process.argv[2];
const prompt = process.argv[3];
const firstResponse = JSON.parse(fs.readFileSync(process.argv[4], 'utf8'));
const searchToolCallId = process.argv[5];
const searchResult = process.argv[6];
const secondResponse = JSON.parse(fs.readFileSync(process.argv[7], 'utf8'));
const compareToolCallId = process.argv[8];
const compareResult = process.argv[9];
const searchAssistantMessage = firstResponse.choices[0].message;
const compareAssistantMessage = secondResponse.choices[0].message;
console.log(JSON.stringify([
  { role: 'system', content: system },
  { role: 'user', content: prompt },
  {
    role: 'assistant',
    content: searchAssistantMessage.content ?? '',
    tool_calls: searchAssistantMessage.tool_calls,
  },
  {
    role: 'tool',
    tool_call_id: searchToolCallId,
    name: 'searchProductsForAgent',
    content: searchResult,
  },
  {
    role: 'assistant',
    content: compareAssistantMessage.content ?? '',
    tool_calls: compareAssistantMessage.tool_calls,
  },
  {
    role: 'tool',
    tool_call_id: compareToolCallId,
    name: 'compareProductsForAgent',
    content: compareResult,
  },
]));
NODE
}

echo "LM Studio endpoint: $BASE_URL/v1/chat/completions"
echo "Model: $MODEL"
echo "Prompt: $PROMPT"
echo

FIRST_REQUEST="$WORK_DIR/first-request.json"
FIRST_RESPONSE="$WORK_DIR/first-response.json"
write_request "$FIRST_REQUEST" "$(messages_initial)"
post_request "$FIRST_REQUEST" "$FIRST_RESPONSE"

echo "Step 1 raw response:"
cat "$FIRST_RESPONSE"
echo
echo

assert_json "$FIRST_RESPONSE" "json.choices?.[0]?.message?.tool_calls?.[0]?.function?.name === 'searchProductsForAgent'" "expected first response to call searchProductsForAgent"
assert_json "$FIRST_RESPONSE" "JSON.parse(json.choices[0].message.tool_calls[0].function.arguments).category === 'earphone'" "expected category=earphone"
assert_json "$FIRST_RESPONSE" "Number(JSON.parse(json.choices[0].message.tool_calls[0].function.arguments).maxPrice) === 3000" "expected maxPrice=3000"

SEARCH_CALL_ID="$(json_value "$FIRST_RESPONSE" "json.choices[0].message.tool_calls[0].id || 'call_search_1'")"
echo "Step 1 PASS: model requested searchProductsForAgent."
echo

SECOND_REQUEST="$WORK_DIR/second-request.json"
SECOND_RESPONSE="$WORK_DIR/second-response.json"
write_request "$SECOND_REQUEST" "$(messages_after_search "$FIRST_RESPONSE" "$SEARCH_CALL_ID")"
post_request "$SECOND_REQUEST" "$SECOND_RESPONSE"

echo "Step 2 raw response:"
cat "$SECOND_RESPONSE"
echo
echo

SECOND_TOOL_NAME="$(json_value "$SECOND_RESPONSE" "json.choices?.[0]?.message?.tool_calls?.[0]?.function?.name")"
SECOND_CONTENT="$(json_value "$SECOND_RESPONSE" "json.choices?.[0]?.message?.content")"

if [[ "$SECOND_TOOL_NAME" == "compareProductsForAgent" ]]; then
  assert_json "$SECOND_RESPONSE" "JSON.parse(json.choices[0].message.tool_calls[0].function.arguments).searchResults.includes('earphone-002')" "expected compare searchResults to include earphone-002"
  assert_json "$SECOND_RESPONSE" "JSON.parse(json.choices[0].message.tool_calls[0].function.arguments).preferredTag === 'commute'" "expected preferredTag=commute"
  echo "Step 2 PASS: model requested compareProductsForAgent."
  echo

  COMPARE_CALL_ID="$(json_value "$SECOND_RESPONSE" "json.choices[0].message.tool_calls[0].id || 'call_compare_1'")"
  THIRD_REQUEST="$WORK_DIR/third-request.json"
  THIRD_RESPONSE="$WORK_DIR/third-response.json"
  write_request "$THIRD_REQUEST" "$(messages_after_compare "$FIRST_RESPONSE" "$SEARCH_CALL_ID" "$SECOND_RESPONSE" "$COMPARE_CALL_ID")"
  post_request "$THIRD_REQUEST" "$THIRD_RESPONSE"

  echo "Step 3 raw response:"
  cat "$THIRD_RESPONSE"
  echo
  echo

  assert_json "$THIRD_RESPONSE" "Boolean(json.choices?.[0]?.message?.content?.trim())" "expected final answer content after compare result"
  echo "Step 3 PASS: model produced final answer after compare result."
elif [[ -n "$SECOND_CONTENT" ]]; then
  echo "Step 2 PASS: model produced final answer directly after search result."
else
  echo "FAIL: second response did not produce compareProductsForAgent or final content."
  exit 1
fi

echo
echo "PASS: LM Studio + model completed the tool-calling smoke flow."
