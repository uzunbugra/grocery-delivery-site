# Customer sessions

The project uses two synthetic accounts for its course demo. Sign in with username `demo-ada` or `demo-bora` and append `-only` to the username to get its demo password. Use the **Customer account** form on the homepage. The server's account seed contains only salted PBKDF2-HMAC-SHA256 password digests.

| Request | Response |
| --- | --- |
| `POST /api/session` with JSON `username` and `password` | `200` with the username and a session cookie, or `401 INVALID_CREDENTIALS` |
| `GET /api/session` | `200` with the signed-in username, or `401 AUTH_REQUIRED` |
| `DELETE /api/session` | `204`, revokes the session and expires the cookie |

Successful sign-in replaces the browser's existing session. The cookie is opaque, HTTP-only and SameSite Strict, scoped to `/api`. Sessions expire after two hours and are held in the server process, so an application restart requires signing in again. Local HTTP is for the course demo. The cookie also carries `Secure` when the application serves the request over HTTPS.

Order routes must call `SessionApi.verifiedCustomerId(exchange)` with the same session service configured by `App`. This is the only customer identity to pass to placement, listing or cancellation. Keep the catalogue and cart validation public. The order list, detail and cancellation routes use the shared resolver and verify ownership against stored orders. Placement binds the same verified session ID to each new order. The live delivery-slot schedule still needs to populate the reservation store before the checkout can offer and reserve slots on a normal deployment.
