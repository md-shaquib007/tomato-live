#!/usr/bin/env bash
set -euo pipefail

BASE_URL="${1:-http://localhost:8080}"
WEBHOOK_SECRET="${PAYMENT_WEBHOOK_SECRET:-whsec_aiopen_r2_test}"

echo "1. Creating evaluation actors..."
ACTORS=$(curl -sf -X POST "$BASE_URL/api/eval/actors" \
  -H "Content-Type: application/json" \
  -d '{"riders":2,"restaurants":1,"customers":1,"near":{"lat":12.9716,"lng":77.5946},"rider_capacity":2}')

RIDER_ID=$(echo "$ACTORS" | jq -r '.riders[0].id')
RIDER_TOKEN=$(echo "$ACTORS" | jq -r '.riders[0].token')
REST_ID=$(echo "$ACTORS" | jq -r '.restaurants[0].id')
REST_TOKEN=$(echo "$ACTORS" | jq -r '.restaurants[0].token')
CUST_TOKEN=$(echo "$ACTORS" | jq -r '.customers[0].token')

echo "2. Posting rider location..."
NOW=$(date -u +"%Y-%m-%dT%H:%M:%SZ")
curl -sf -X POST "$BASE_URL/api/riders/$RIDER_ID/location" \
  -H "Authorization: Bearer $RIDER_TOKEN" \
  -H "Content-Type: application/json" \
  -d "{\"latitude\":12.9718,\"longitude\":77.5948,\"accuracy_meters\":5,\"recorded_at\":\"$NOW\"}" > /dev/null

echo "3. Creating order..."
IDEM_KEY=$(uuidgen 2>/dev/null || cat /proc/sys/kernel/random/uuid)
ORDER=$(curl -sf -X POST "$BASE_URL/api/orders" \
  -H "Authorization: Bearer $CUST_TOKEN" \
  -H "Idempotency-Key: $IDEM_KEY" \
  -H "Content-Type: application/json" \
  -d "{\"restaurant_id\":\"$REST_ID\",\"items\":[{\"name\":\"Tomato Burger\",\"quantity\":2,\"unit_price\":8.50}],\"delivery_address\":{\"line1\":\"Main Street\",\"latitude\":12.98,\"longitude\":77.60}}")

ORDER_ID=$(echo "$ORDER" | jq -r '.id')
TOTAL=$(echo "$ORDER" | jq -r '.total')

echo "4. Signing and sending payment webhook..."
EVT_ID="smoke_$(date +%s)"
BODY="{\"id\":\"$EVT_ID\",\"type\":\"payment.succeeded\",\"data\":{\"order_id\":\"$ORDER_ID\",\"amount\":$TOTAL}}"
TS=$(date +%s)
V1=$(printf "%s.%s" "$TS" "$BODY" | openssl dgst -sha256 -hmac "$WEBHOOK_SECRET" | awk '{print $2}')
curl -sf -X POST "$BASE_URL/api/payments/webhook" \
  -H "X-Signature: t=$TS,v1=$V1" \
  -H "Content-Type: application/json" \
  -d "$BODY" > /dev/null

echo "5. Marking order ACCEPTED and READY..."
curl -sf -X POST "$BASE_URL/api/orders/$ORDER_ID/status" -H "Authorization: Bearer $REST_TOKEN" -H "Content-Type: application/json" -d '{"status":"ACCEPTED"}' > /dev/null
curl -sf -X POST "$BASE_URL/api/orders/$ORDER_ID/status" -H "Authorization: Bearer $REST_TOKEN" -H "Content-Type: application/json" -d '{"status":"READY"}' > /dev/null
sleep 2

echo "6. Checking rider offers and accepting..."
OFFERS=$(curl -sf -H "Authorization: Bearer $RIDER_TOKEN" "$BASE_URL/api/riders/$RIDER_ID/offers")
OFFER_ID=$(echo "$OFFERS" | jq -r '.offers[0].offer_id // empty')
if [ -n "$OFFER_ID" ]; then
  curl -sf -X POST "$BASE_URL/api/riders/$RIDER_ID/offers/$OFFER_ID/accept" -H "Authorization: Bearer $RIDER_TOKEN" > /dev/null
fi

echo "7. Checking order details & ETA..."
curl -sf -H "Authorization: Bearer $CUST_TOKEN" "$BASE_URL/api/orders/$ORDER_ID" | jq .
echo "Smoke test completed successfully!"
