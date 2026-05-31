#!/usr/bin/env bash
set -euo pipefail

BASE_URL="${LMSTUDIO_BASE_URL:-http://localhost:1234}"
MODEL="${LMSTUDIO_MODEL:-gemma-4-e4b}"
PROMPT="${1:-我想找 3000 元以下適合通勤的藍牙耳機}"

REQUEST_FILE="$(mktemp)"
RESPONSE_FILE="$(mktemp)"
trap 'rm -f "$REQUEST_FILE" "$RESPONSE_FILE"' EXIT

cat > "$REQUEST_FILE" <<JSON
{
  "model": "$MODEL",
  "messages": [
    {
      "role": "system",
      "content": "You are a shopping assistant. If the user asks for products, call the available tool. Use category=earphone for 耳機 or 藍牙耳機. Use category=any when the category is unclear. Use maxPrice=3000 for 3000 元以下 or 三千以內. Reply in Traditional Chinese after tool results are provided."
    },
    {
      "role": "user",
      "content": "$PROMPT"
    }
  ],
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
    }
  ],
  "tool_choice": "auto",
  "temperature": 0
}
JSON

echo "LM Studio endpoint: $BASE_URL/v1/chat/completions"
echo "Model: $MODEL"
echo "Prompt: $PROMPT"
echo

curl --silent --show-error \
  "$BASE_URL/v1/chat/completions" \
  -H "Content-Type: application/json" \
  -d @"$REQUEST_FILE" \
  -o "$RESPONSE_FILE"

echo "Raw response:"
cat "$RESPONSE_FILE"
echo
echo

node - "$RESPONSE_FILE" <<'NODE'
const fs = require('node:fs');
const file = process.argv[2];
const raw = fs.readFileSync(file, 'utf8');

let json;
try {
  json = JSON.parse(raw);
} catch (error) {
  console.error('FAIL: response is not valid JSON.');
  process.exit(1);
}

if (json.error) {
  console.error(`FAIL: LM Studio returned an error: ${JSON.stringify(json.error)}`);
  process.exit(1);
}

const message = json.choices?.[0]?.message;
const toolCalls = message?.tool_calls ?? [];

if (!toolCalls.length) {
  console.error('FAIL: model did not return tool_calls.');
  if (message?.content) {
    console.error(`Assistant content: ${message.content}`);
  }
  process.exit(1);
}

const first = toolCalls[0];
const fn = first.function;
console.log('Detected tool call:');
console.log(`- name: ${fn?.name}`);
console.log(`- arguments: ${fn?.arguments}`);

let args;
try {
  args = typeof fn?.arguments === 'string' ? JSON.parse(fn.arguments) : fn?.arguments;
} catch (error) {
  console.error('FAIL: tool call arguments are not parseable JSON.');
  process.exit(1);
}

const expectedName = fn?.name === 'searchProductsForAgent';
const expectedCategory = args?.category === 'earphone';
const expectedPrice = Number(args?.maxPrice) === 3000;

if (expectedName && expectedCategory && expectedPrice) {
  console.log('PASS: LM Studio produced the expected searchProductsForAgent tool call.');
  process.exit(0);
}

console.error('FAIL: tool call exists, but arguments did not match the expected smoke-test values.');
console.error(`Parsed args: ${JSON.stringify(args)}`);
process.exit(1);
NODE
