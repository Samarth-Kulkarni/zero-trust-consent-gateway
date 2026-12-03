#!/usr/bin/env bash
set -e

OPENFGA_URL="${OPENFGA_URL:-http://localhost:8082}"
STORE_NAME="${STORE_NAME:-consent-gateway}"

echo "Connecting to OpenFGA at $OPENFGA_URL..."

# 1. Create or Find Store
EXISTING_STORE_ID=$(curl -s "$OPENFGA_URL/stores" | grep -o '"id":"[^"]*' | head -1 | cut -d'"' -f4 || true)

if [ -z "$EXISTING_STORE_ID" ]; then
  STORE_ID=$(curl -s -X POST "$OPENFGA_URL/stores" -H "Content-Type: application/json" -d "{\"name\":\"$STORE_NAME\"}" | grep -o '"id":"[^"]*' | head -1 | cut -d'"' -f4)
  echo "Created store with ID: $STORE_ID"
else
  STORE_ID="$EXISTING_STORE_ID"
  echo "Using existing store ID: $STORE_ID"
fi

# 2. Upload Model
SCRIPT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
MODEL_ID=$(curl -s -X POST "$OPENFGA_URL/stores/$STORE_ID/authorization-models" \
  -H "Content-Type: application/json" \
  -d @"$SCRIPT_DIR/model.json" | grep -o '"authorization_model_id":"[^"]*' | head -1 | cut -d'"' -f4)

echo "Created authorization model ID: $MODEL_ID"

# 3. Write sample tuples
curl -s -X POST "$OPENFGA_URL/stores/$STORE_ID/write" \
  -H "Content-Type: application/json" \
  -d '{
    "writes": {
      "tuple_keys": [
        {"user": "user:alice", "relation": "can_access", "object": "financial_resource:account_123"},
        {"user": "app:budgetly", "relation": "can_access", "object": "financial_resource:account_123"}
      ]
    }
  }'

echo "Sample tuples written successfully."
echo "OPENFGA_STORE_ID=$STORE_ID" > "$SCRIPT_DIR/openfga-ids.env"
echo "OPENFGA_MODEL_ID=$MODEL_ID" >> "$SCRIPT_DIR/openfga-ids.env"
