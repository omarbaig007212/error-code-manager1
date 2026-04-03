#!/bin/bash
set -uo pipefail

# ---- Config (override via env vars) -----------------------------------------
BASE_URL="${BASE_URL:-http://localhost:8080/api}"
PRODUCT_NAME="${PRODUCT_NAME:-MetroNode}"

echo "=============================================="
echo " Error Code Management — Data Population"
echo " Target : $BASE_URL"
echo " Product: $PRODUCT_NAME"
echo "=============================================="

# ---- Step 1: Create Product, capture real ID from response ------------------
echo ""
echo "[1/3] Creating product '$PRODUCT_NAME'..."

PRODUCT_RESPONSE=$(curl -s -X POST "$BASE_URL/products" \
  -H "Content-Type: application/json" \
  -d "{\"name\":\"$PRODUCT_NAME\"}")

# FIX: original hardcoded PRODUCT_ID=1 — now read from API response
PRODUCT_ID=$(echo "$PRODUCT_RESPONSE" | jq -r '.productId // empty')

if [[ -z "$PRODUCT_ID" ]]; then
  echo "ERROR: Could not create/find product. Response was:"
  echo "$PRODUCT_RESPONSE"
  exit 1
fi

echo "  Product ID: $PRODUCT_ID"

# ---- Step 2: Version → JSON file mapping ------------------------------------
echo ""
echo "[2/3] Registering versions and importing error codes..."

declare -A versions
versions["8.0EventsAndAlerts"]="8.0Events&Alerts.json"
versions["9.0EventsAndAlerts"]="9.0Events&Alerts.json"
versions["7.1EventsAndAlerts"]="7.1EventsandAlerts.json"
versions["7.0EventsAndAlerts"]="7.0EventsandAlerts.json"

GRAND_TOTAL_CREATED=0
GRAND_TOTAL_FAILED=0
GRAND_TOTAL_SKIPPED=0

# ---- Step 3: Loop through all versions --------------------------------------
for version_number in "${!versions[@]}"; do
  JSON_FILE="${versions[$version_number]}"

  echo ""
  echo "-----------------------------------------"
  echo "  Version : $version_number"
  echo "  File    : $JSON_FILE"

  # Check file exists before doing anything
  if [[ ! -f "$JSON_FILE" ]]; then
    echo "  WARNING: '$JSON_FILE' not found — skipping this version."
    continue
  fi

  # Create version, capture real version ID from response
  # FIX: original incremented version_id manually which breaks if DB has data
  VERSION_RESPONSE=$(curl -s -X POST "$BASE_URL/versions" \
    -H "Content-Type: application/json" \
    -d "{\"versionNumber\":\"$version_number\",\"productId\":$PRODUCT_ID}")

  VERSION_ID=$(echo "$VERSION_RESPONSE" | jq -r '.versionId // empty')

  if [[ -z "$VERSION_ID" ]]; then
    echo "  ERROR: Could not create version '$version_number'. Response:"
    echo "  $VERSION_RESPONSE"
    continue
  fi

  echo "  Version ID: $VERSION_ID"
  echo "  Parsing and importing error codes..."

  count_created=0
  count_failed=0
  count_skipped=0

  # FIX: use process substitution `< <(...)` instead of pipe `| while read`
  # With a pipe, the while loop runs in a subshell — any variables set inside
  # (like count) are lost when the subshell exits. Process substitution keeps
  # the while loop in the current shell so count increments correctly.
  while IFS= read -r errorCode; do

    errorCodeId=$(echo "$errorCode"      | jq -r '.["ID"] // empty')
    conditionId=$(echo "$errorCode"      | jq -r '.["Condition ID"] // empty')
    component=$(echo "$errorCode"        | jq -r '.["Component"] // empty')
    severity=$(echo "$errorCode"         | jq -r '.["Severity"] // empty')
    callhome=$(echo "$errorCode"         | jq -r '.["Call home"] | if . == "True" or . == true then "YES" else "NO" end')
    alertName=$(echo "$errorCode"        | jq -r '.["Alert name"] // empty')
    description=$(echo "$errorCode"      | jq -r '.["Description"] // empty')
    rca=$(echo "$errorCode"              | jq -r '.["RCA"] // empty')
    correctiveAction=$(echo "$errorCode" | jq -r '.["Corrective action"] // empty')
    eventSource=$(echo "$errorCode"      | jq -r '.["Event source"] // empty')
    alertType=$(echo "$errorCode"        | jq -r '.["Alert type"] // empty')

    if [[ -z "$errorCodeId" ]]; then
      echo "    SKIP: entry has no ID field"
      count_skipped=$((count_skipped + 1))
      continue
    fi

    # Build payload safely via jq --arg (handles quotes, newlines, special chars)
    # Removed the manual sed 's/"/\\"/g' — jq --arg does this correctly already
    payload=$(jq -n \
      --arg errorCodeId      "$errorCodeId" \
      --arg conditionId      "$conditionId" \
      --arg component        "$component" \
      --arg severity         "$severity" \
      --arg callhome         "$callhome" \
      --arg alertName        "$alertName" \
      --arg description      "$description" \
      --arg rca              "$rca" \
      --arg correctiveAction "$correctiveAction" \
      --arg eventSource      "$eventSource" \
      --arg alertType        "$alertType" \
      '{
        errorCodeId:      $errorCodeId,
        conditionId:      $conditionId,
        component:        $component,
        severity:         $severity,
        callhome:         $callhome,
        alertName:        $alertName,
        description:      $description,
        rca:              $rca,
        correctiveAction: $correctiveAction,
        eventSource:      $eventSource,
        alertType:        $alertType
      }')

    EC_RESPONSE=$(curl -s -w "\n%{http_code}" \
      -X POST "$BASE_URL/errorCodes" \
      -H "Content-Type: application/json" \
      -d "$payload")

    EC_HTTP=$(echo "$EC_RESPONSE" | tail -n1)
    EC_BODY=$(echo "$EC_RESPONSE" | head -n -1)

    if [[ "$EC_HTTP" == "200" || "$EC_HTTP" == "201" ]]; then
      count_created=$((count_created + 1))

      # FIX: use the internal numeric `id` from the response for the association
      # URL — errorCodeId can contain slashes or special chars that break the URL
      INTERNAL_ID=$(echo "$EC_BODY" | jq -r '.id // empty')

      if [[ -n "$INTERNAL_ID" ]]; then
        ASSOC_HTTP=$(curl -s -o /dev/null -w "%{http_code}" \
          -X POST "$BASE_URL/versions/$VERSION_ID/errorCodes/$INTERNAL_ID")

        if [[ "$ASSOC_HTTP" != "200" && "$ASSOC_HTTP" != "201" ]]; then
          echo "    WARN: Created $errorCodeId but association failed (HTTP $ASSOC_HTTP)"
        else
          echo "    OK: $errorCodeId → version $VERSION_ID"
        fi
      else
        echo "    WARN: Created $errorCodeId but could not extract internal ID for association"
      fi

    else
      count_failed=$((count_failed + 1))
      ERROR_MSG=$(echo "$EC_BODY" | jq -r '.message // .' 2>/dev/null || echo "$EC_BODY")
      echo "    FAIL: $errorCodeId (HTTP $EC_HTTP) — $ERROR_MSG"
    fi

  done < <(jq -c '.[] | select(. != null)' "$JSON_FILE")
  # ^^^ Process substitution: loop runs in current shell, count vars are preserved

  GRAND_TOTAL_CREATED=$((GRAND_TOTAL_CREATED + count_created))
  GRAND_TOTAL_FAILED=$((GRAND_TOTAL_FAILED   + count_failed))
  GRAND_TOTAL_SKIPPED=$((GRAND_TOTAL_SKIPPED + count_skipped))

  echo ""
  echo "  Version '$version_number' complete:"
  echo "    Created : $count_created"
  echo "    Failed  : $count_failed"
  echo "    Skipped : $count_skipped"
done

echo ""
echo "=============================================="
echo " Import complete."
echo " Total created : $GRAND_TOTAL_CREATED"
echo " Total failed  : $GRAND_TOTAL_FAILED"
echo " Total skipped : $GRAND_TOTAL_SKIPPED"
echo "=============================================="