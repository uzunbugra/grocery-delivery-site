# Order API proposal

Draft for [Q-02 and Q-04 (#43)](https://github.com/uzunbugra/grocery-delivery-site/issues/43). Alper, Yusuf and Uğur review the routes, fields and error mapping before integration. The session implementation is tracked in [#42](https://github.com/uzunbugra/grocery-delivery-site/issues/42). Requirements are in [the SRS](SRS.md), including SR-06–SR-15, RF-01, RF-02, FB-01 and FB-02.

## Routes and identity

| Method and path | Input | Success |
| --- | --- | --- |
| `POST /api/orders` | JSON cart, slot and delivery contact | `201` with the committed order and a `Location: /api/orders/{reference}` header |
| `GET /api/orders` | Server session | `200` with `{"orders":[]}` for an empty list, or the caller's orders in newest-first order, including cancelled orders (FB-02) |
| `GET /api/orders/{reference}` | Server session and order reference | `200` with the order |
| `POST /api/orders/{reference}/cancel` | Server session and order reference, empty body | `200` with the cancelled order, including on an authorized repeat |

The server resolves the customer from its authenticated session and checks order ownership before exposing details, status or a repeat cancellation result. The request cannot supply the owner or caller ID. Catalogue, cart validation and slot listing remain public. Order JSON responses use `Content-Type: application/json; charset=utf-8` and `Cache-Control: no-store`.

## Placement

Send `Content-Type: application/json`. The request uses the same `items` shape as [cart validation](CART_VALIDATION.md). The slot ID comes from `GET /api/slots`. The delivery address and phone are required non-blank strings and examples and tests use synthetic data.

```json
{
  "items": [{"productId": "P01", "quantity": 2}],
  "slotId": "S-20261209-18",
  "deliveryAddress": "Demo Mahallesi, Örnek Sokak 10, İstanbul",
  "deliveryPhone": "0000000000"
}
```

The server checks the current stock and slot in the placement transaction. It checks the booking horizon, the inclusive one-hour lead time and the configured capacity. On success it binds the owner, reserves resources and saves the order and price snapshots in one commit. Each product appears once in the saved order and its quantity is the aggregated quantity. The server computes all prices and totals in integer minor units.

Placement, detail and cancellation return the same order shape. The list wraps these order objects in an `orders` array.

```json
{
  "reference": "ORD-000001",
  "status": "PLACED",
  "createdAt": "2026-12-09T16:30:00+03:00",
  "items": [
    {
      "productId": "P01",
      "name": "Example product",
      "quantity": 2,
      "unitPriceMinor": 4250,
      "lineTotalMinor": 8500
    }
  ],
  "totalMinor": 8500,
  "currency": "TRY",
  "slot": {
    "slotId": "S-20261209-18",
    "start": "2026-12-09T18:00:00+03:00",
    "end": "2026-12-09T19:00:00+03:00"
  },
  "deliveryWindowEnded": false,
  "cancellableUntil": "2026-12-09T17:00:00+03:00",
  "canCancel": true
}
```

Timestamps carry the Europe/Istanbul offset. Order status is `PLACED` or `CANCELLED`. The server derives `deliveryWindowEnded` from its current time at or after `slot.end`. The UI displays cancellation status first, then the delivery-window-ended label for a placed order whose window has ended. Order responses omit the server's owner ID, delivery address and phone. The course MVP shows the delivery contact on the checkout confirmation before submission. Order history and detail keep the order, items and slot visible without displaying the contact again.

The server returns `cancellableUntil` as the slot start minus one hour. It sets `canCancel` for an owned `PLACED` order when the server clock is at or before that cutoff. The UI can use this flag when rendering the cancel button and the timestamp to display the deadline. The flag reflects the response time. The cancellation endpoint checks eligibility again before committing.

## Errors and cart recovery

Each error response has top-level `code` and `message` fields. For placement, `details` adds a structured list of every affected product or selected slot the server can validate. Every detail has its own `code` and actionable `message`. A product detail includes `productId` and uses the catalogue name in its message when available. A detail for a missing product ID uses zero-based `itemIndex` so the UI can identify the invalid line. Slot errors include `slotId` when supplied. A missing delivery field can use a `field` detail. Shape and transport errors may omit `details`.

```json
{
  "code": "INSUFFICIENT_STOCK",
  "message": "Review the order details and try again.",
  "details": [
    {"code": "INSUFFICIENT_STOCK", "message": "Reduce or remove the apples.", "productId": "P01"},
    {"code": "INSUFFICIENT_STOCK", "message": "Reduce or remove the milk.", "productId": "P02"},
    {"code": "SLOT_UNAVAILABLE", "message": "The 18:00–19:00 slot is full.", "slotId": "S-20261209-18"}
  ]
}
```

An empty `items` array returns `422 INVALID_CART` by itself. Skip slot and delivery checks for that request. For a non-empty cart, evaluate the slot even if a product ID or quantity fails validation. A missing, null or blank `slotId` yields a `422 SLOT_UNAVAILABLE` detail asking the customer to select a slot. A non-string, non-null `slotId` is a shape error (`400 INVALID_CART`).

Order details by unknown product, invalid quantity, insufficient stock, slot and then delivery contact. For product errors of the same code, use cart order and report each identified product once. Validate stock only for products that pass the product and quantity checks. For missing delivery details, list `deliveryAddress` before `deliveryPhone`.

Use the first detail's code as the top-level code. Use the generic top-level message `Review the order details and try again.` whenever the placement response contains business validation details. The UI can show it as a summary and use detail messages for the specific corrections.

| HTTP | Code | When |
| --- | --- | --- |
| `400` | `INVALID_CART` | Malformed JSON or malformed placement document/line shape |
| `401` | `AUTH_REQUIRED` | Missing or expired session on placement, list or detail |
| `404` | `ORDER_NOT_FOUND` | Unknown or other customer's reference for a signed-in caller. Cancellation also returns this response for a missing or unverified session, following the proposed public mapping in SR-11. |
| `405` | `METHOD_NOT_ALLOWED` | Unsupported method on a known route. Include `Allow`. |
| `409` | `CANCELLATION_NOT_ALLOWED` | Owner's initial cancellation after the cutoff |
| `413` | `PAYLOAD_TOO_LARGE` | Placement JSON exceeds 16,384 bytes |
| `415` | `UNSUPPORTED_MEDIA_TYPE` | Placement content type is missing or unsupported |
| `422` | `INVALID_CART`, `UNKNOWN_PRODUCT`, `INVALID_QUANTITY`, `INSUFFICIENT_STOCK`, `SLOT_UNAVAILABLE`, `INVALID_DELIVERY_DETAILS` | Placement validation failure, such as an empty cart, invalid product or quantity, unavailable stock or slot, or missing or blank delivery contact |

Use the same generic `ORDER_NOT_FOUND` body for every case mapped to it. On cancellation `404`, the UI keeps the order status unchanged and checks the current session using the sign-in flow from #42. If sign-in has expired, prompt the customer to sign in and refresh their orders. If the session is valid, show the generic not-found message. If the session check itself fails, offer a retry and leave the outcome unconfirmed. The proposed public mapping stays subject to the SR-11 decision. Placement reports business errors as `422` to keep cart correction consistent with cart validation. The UI retains the submitted cart and uses `details` to highlight affected lines or refresh slot options, then asks the customer to validate the updated cart, see the recalculated total and confirm again. A rejected placement leaves stock, slot usage and orders unchanged.

## Cancellation and lost responses

An owner's first cancellation is accepted at or before the slot start minus one hour. For an 18:00 Istanbul slot, 17:00:00 is accepted and 17:00:01 returns `CANCELLATION_NOT_ALLOWED` with a message to call the store. On success, the transaction changes status, restores the ordered quantities and frees one slot place. After ownership is verified, repeating an already committed cancellation returns `200` with `CANCELLED` and releases nothing further, including after the cutoff.

For Q-04, disable repeated placement submits while a request is pending. If the response is lost or times out, keep the cart and show that the outcome is unknown. Refresh “My orders” so the customer can look for the reference using the items, slot and creation time. An empty refresh can race with the first request and cannot prove failure. Keep automatic retries off. Server-side deduplication and a safe placement retry protocol remain open in Q-04.

## Integration sign-off

After agreement, link the accepted contract from [GDS-09](https://github.com/uzunbugra/grocery-delivery-site/issues/9), [GDS-10](https://github.com/uzunbugra/grocery-delivery-site/issues/10), [GDS-11](https://github.com/uzunbugra/grocery-delivery-site/issues/11) and [GDS-12](https://github.com/uzunbugra/grocery-delivery-site/issues/12). Verify a successful placement and readback, a multi-product stock and slot rejection, owner-only access, cancelled orders retained in the list, the cutoff flag at and just after the boundary, cutoff and repeat cancellation, and readback of a committed order after replacing the container on the same volume.
