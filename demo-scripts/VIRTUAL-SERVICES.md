# Virtual services for the Digital Bank demos

The demos depend on four outside services. By default each one runs inside the server as a built-in simulator. You can replace any of them with a **virtual service** (for example one made in BlazeMeter Service Virtualization) so a test controls exactly how the dependency behaves.

| Service | Key | Operation | Used by |
|---|---|---|---|
| Payment gateway | `payments` | `POST /payments/authorize`, `POST /payments/refund` | DigiShop, DigiEvents, DigiDelivery, DigiWallet, DigiHealth (statements and instalments), DigiHomes (lease signing, rent, deposit refund) |
| Identity verification | `identity` | `POST /identity/verify` | DigiWallet, DigiHomes (rental applications) |
| Insurance eligibility | `eligibility` | `POST /eligibility/check` | DigiHealth (booking and cost estimates) |
| Courier dispatch | `dispatch` | `POST /dispatch/assign` | DigiDelivery |

The demo adds the operation path to the address you give. If your virtual service lives at `https://sv.example.com/pay-sv`, the demo calls `https://sv.example.com/pay-sv/payments/authorize`.

## 1. Requests and responses

All calls are `POST` with `Content-Type: application/json`. Answers are always HTTP 200 with a JSON body. Any other status, a timeout or an unreachable address counts as "service unavailable" and the demo shows a friendly error.

**Payment authorise** request: `{"reference":"RT-1001","amount":199.00,"currency":"USD","customer":"jane@demo.io","source":"retail"}`
- Approved: `{"id":"pay_8f3a21bc","reference":"RT-1001","amount":199.00,"status":"APPROVED","authCode":"A482113"}`
- Declined: `{"id":"pay_1c9d77aa","reference":"RT-1001","amount":199.13,"status":"DECLINED","reason":"insufficient funds"}`

The demo only needs `status` (`APPROVED` or anything else is a decline) and, for approvals, `authCode`.

**Payment refund** request: same fields. Answer: `{"id":"ref_5b2e90de","reference":"RT-1001","amount":199.00,"status":"REFUNDED"}`. A failed refund never blocks a cancellation.

**Identity verify** request: `{"fullName":"Alex Sample","customer":"jane@demo.io","source":"wallet"}`
- `{"id":"kyc_a1b2c3d4","status":"VERIFIED","score":91}` opens the wallet.
- `{"status":"REJECTED","reason":"document did not match","score":12}` rejects the application.
- `{"status":"MANUAL_REVIEW","reason":"needs a second look","score":58}` waits for an administrator.

**Eligibility check** request: `{"customer":"jane@demo.io","reference":"APT-77","source":"health"}`
- `{"id":"elig_1a2b3c4d","status":"ELIGIBLE","plan":"Standard cover","copay":20.00}` books the visit.
- `{"status":"NOT_ELIGIBLE","reason":"no active cover found"}` refuses it.

**Dispatch assign** request: `{"reference":"DL-2001","address":"1 Test Street","customer":"jane@demo.io","source":"delivery"}`
Answer: `{"id":"dsp_9a8b7c6d","status":"ASSIGNED","courier":"Maya","etaMinutes":24}`. The demo shows the courier name and ETA and moves the courier along the route.

The file `virtual-services/openapi.yaml` describes all of this and can be imported.

## 2. Create the virtual services in BlazeMeter (two ways)

Menu names change between BlazeMeter versions; follow the idea if a label differs.

**A. Import the OpenAPI file**
1. In BlazeMeter open **Service Virtualization** and create a new virtual service (choose to create it from an OpenAPI or Swagger file).
2. Upload `virtual-services/openapi.yaml`. Each path becomes a transaction with the example responses as answers.
3. Create one virtual service per outside service (payments, identity, eligibility, dispatch), or one for all four.
4. Edit the transactions so they return what your test needs (section 3).
5. Deploy the service and copy its public address.

**B. Record the built-in simulator**
1. Create a virtual service from a recording and use the built-in simulator as the real service: `https://<your server>/bank/ext`.
2. Make a few calls from a script or from the demo with an outside service pointed at your recording proxy.
3. Stop recording, review the transactions and deploy.

## 3. Make it behave

Useful variants to add to each virtual service (BlazeMeter lets you choose the answer by request data, by order, or at random):
- Payments: approve normally; decline when `amount` ends in `.13`; decline above 5000; answer slowly (add 3 seconds of delay); answer with HTTP 500.
- Identity: `VERIFIED` by default, `REJECTED` when `fullName` contains FAIL, `MANUAL_REVIEW` when it contains REVIEW.
- Eligibility: `NOT_ELIGIBLE` when `customer` contains "uninsured".
- Dispatch: vary `courier` and `etaMinutes`; return an HTTP error to show how DigiDelivery copes.

## 4. Use it in the demos

**For everybody (administrators):** sign in as an administrator, open the user menu, choose **Demo controls**, find the service under **External services**, set **Mode** to **External**, paste the virtual service address (it must start with `http://` or `https://`), choose a timeout, and press **Save**. The **Recent calls** table then shows `EXTERNAL` for each call. Set the service back to **Built-in** to undo it.

**For one login (users with My demo access):** open **My demo** in the user menu, scroll to **My outside services**, choose **My virtual service**, paste your address (the base address only, for example `https://my-virtual-service.example.com`; the demo adds the path such as `/payments/authorize` itself), set how many minutes it should last and press **Save**. Only your own purchases, bookings and orders use it, and it ends by itself. Under **My calls to outside services** you can see each call and its result.

Rules for personal addresses: they must start with `https://`, have no user name or password in them, be reachable from the internet, and not point at a private or local network. A server administrator can allow private addresses by setting `io.digisic.platform.user-services.allow-private=true` (for lab networks only).

**From a script**
```
# administrators, whole platform
curl -X PUT https://app.dbankdemo.com/bank/api/v1/demo-controls/services/payments \
  -H "Authorization: Bearer $TOKEN" -H "Content-Type: application/json" \
  -d '{"mode":"EXTERNAL","baseUrl":"https://sv.example.com/pay-sv","timeoutMs":3000}'

# any signed-in user, only for me, for 30 minutes
curl -X PUT https://app.dbankdemo.com/bank/api/v1/my-demo/services/payments \
  -H "Authorization: Bearer $TOKEN" -H "Content-Type: application/json" \
  -d '{"mode":"EXTERNAL","baseUrl":"https://sv.example.com/pay-sv","minutes":30}'

# put it back
curl -X PUT .../api/v1/my-demo/services/payments -d '{"mode":"BUILTIN"}'
curl -X DELETE .../api/v1/my-demo      # clears all of my own settings
```
Get a token with `POST /bank/api/v1/auth` and `{"username":"...","password":"..."}` (the answer has `authToken`).

## 5. Check it works

1. Point the payment service at your virtual service.
2. In DigiShop add a product, check out and press **Pay now**.
3. Open Demo controls (or My demo) and look at the call: mode `EXTERNAL`, target your address plus `/payments/authorize`, result `APPROVED` and the time it took.
4. In BlazeMeter check the virtual service saw the request.
5. Change the virtual service to decline, repeat, and the demo shows "Payment declined".

If a call shows `Unreachable`, the address cannot be reached from the server; `Timed out` means the service is slower than the timeout; `Blocked address` means the address is private or local.
