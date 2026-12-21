param(
    [string]$BaseUrl = "http://localhost:8080",
    [string]$WebhookSecret = "whsec_aiopen_r2_test"
)

$ErrorActionPreference = "Stop"

Write-Host "1. Creating evaluation actors..."
$actors = Invoke-RestMethod -Method Post -Uri "$BaseUrl/api/eval/actors" -ContentType "application/json" -Body '{
  "riders": 2,
  "restaurants": 1,
  "customers": 1,
  "near": {"lat": 12.9716, "lng": 77.5946},
  "rider_capacity": 2
}'

$riderId = $actors.riders[0].id
$riderToken = $actors.riders[0].token
$restId = $actors.restaurants[0].id
$restToken = $actors.restaurants[0].token
$custToken = $actors.customers[0].token

Write-Host "2. Posting rider location..."
$now = (Get-Date).ToUniversalTime().ToString("o")
Invoke-RestMethod -Method Post -Uri "$BaseUrl/api/riders/$riderId/location" `
  -Headers @{ Authorization = "Bearer $riderToken" } `
  -ContentType "application/json" `
  -Body "{`"latitude`":12.9718,`"longitude`":77.5948,`"accuracy_meters`":5,`"recorded_at`":`"$now`"}" | Out-Null

Write-Host "3. Creating order..."
$idemKey = [guid]::NewGuid().ToString()
$order = Invoke-RestMethod -Method Post -Uri "$BaseUrl/api/orders" `
  -Headers @{ Authorization = "Bearer $custToken"; "Idempotency-Key" = $idemKey } `
  -ContentType "application/json" `
  -Body "{`"restaurant_id`":`"$restId`",`"items`":[{`"name`":`"Tomato Burger`",`"quantity`":2,`"unit_price`":8.50}],`"delivery_address`":{`"line1`":`"Main Street`",`"latitude`":12.98,`"longitude`":77.60}}"

$orderId = $order.id
Write-Host "   Order created: $orderId (total=$($order.total))"

Write-Host "4. Signing and sending payment webhook..."
$evtId = "smoke_" + [guid]::NewGuid().ToString()
$rawBody = "{`"id`":`"$evtId`",`"type`":`"payment.succeeded`",`"data`":{`"order_id`":`"$orderId`",`"amount`":$($order.total)}}"
$ts = [DateTimeOffset]::UtcNow.ToUnixTimeSeconds()
$hmac = New-Object System.Security.Cryptography.HMACSHA256
$hmac.Key = [Text.Encoding]::UTF8.GetBytes($WebhookSecret)
$hashBytes = $hmac.ComputeHash([Text.Encoding]::UTF8.GetBytes("$ts.$rawBody"))
$v1 = -join ($hashBytes | ForEach-Object { $_.ToString("x2") })
Invoke-RestMethod -Method Post -Uri "$BaseUrl/api/payments/webhook" `
  -Headers @{ "X-Signature" = "t=$ts,v1=$v1" } `
  -ContentType "application/json" `
  -Body $rawBody | Out-Null

Write-Host "5. Marking order ACCEPTED and READY..."
Invoke-RestMethod -Method Post -Uri "$BaseUrl/api/orders/$orderId/status" `
  -Headers @{ Authorization = "Bearer $restToken" } -ContentType "application/json" -Body '{"status":"ACCEPTED"}' | Out-Null
Invoke-RestMethod -Method Post -Uri "$BaseUrl/api/orders/$orderId/status" `
  -Headers @{ Authorization = "Bearer $restToken" } -ContentType "application/json" -Body '{"status":"READY"}' | Out-Null

Start-Sleep -Seconds 2

Write-Host "6. Checking rider offers and accepting..."
$offers = Invoke-RestMethod -Method Get -Uri "$BaseUrl/api/riders/$riderId/offers" -Headers @{ Authorization = "Bearer $riderToken" }
if ($offers.offers.Count -gt 0) {
    $offerId = $offers.offers[0].offer_id
    Invoke-RestMethod -Method Post -Uri "$BaseUrl/api/riders/$riderId/offers/$offerId/accept" `
      -Headers @{ Authorization = "Bearer $riderToken" } | Out-Null
    Write-Host "   Offer $offerId accepted!"
}

Write-Host "7. Updating rider location and verifying order ETA..."
$now2 = (Get-Date).ToUniversalTime().ToString("o")
Invoke-RestMethod -Method Post -Uri "$BaseUrl/api/riders/$riderId/location" `
  -Headers @{ Authorization = "Bearer $riderToken" } `
  -ContentType "application/json" `
  -Body "{`"latitude`":12.9750,`"longitude`":77.5960,`"accuracy_meters`":5,`"recorded_at`":`"$now2`"}" | Out-Null

$detail = Invoke-RestMethod -Method Get -Uri "$BaseUrl/api/orders/$orderId" -Headers @{ Authorization = "Bearer $custToken" }
Write-Host "   Order status=$($detail.status), rider=$($detail.assigned_rider_id), eta=$($detail.eta_minutes) min"
Write-Host "Smoke test completed successfully!"
