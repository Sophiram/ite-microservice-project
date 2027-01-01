# Payment Service

FastAPI Payment Service supporting **Bakong KHQR** (custom TLV/CRC-16/MD5 generator + 10 Bakong Open API endpoints) and **Stripe Sandbox** (4 UI modes: `hosted_page`, `embedded_page`, `form`, `elements`), with PostgreSQL persistence (`payments`, `payment_outbox`, `bakong_qr_sessions`) and Kafka outbox relay (`payment.completed.sandbox`).

## Setup

Use Docker Compose v2, uv and Python 3.15 or newer. Run these PowerShell commands from the repository root. [Compose](docker-compose.yml) runs PostgreSQL 18 on loopback. FastAPI runs on the host. Check the existing data volume's PostgreSQL major version before reusing it. Preserve the existing Compose project name and database credentials for an initialized volume.

```powershell
Set-Location microservices/payment-service
if (!(Test-Path .env)) { Copy-Item .env.example .env }
notepad .env
```

For a new installation replace the password placeholder in [.env.example](.env.example)'s local copy with a random alphanumeric value. Keep the variable order for python-dotenv expansion. If 5433 is occupied, change PAYMENT_DB_PORT. For an existing .env merge missing entries manually and check DATABASE_URL points to the intended local payment database. Never commit .env or paste secrets into the browser.

```powershell
docker compose config --quiet
docker compose up -d --wait postgres
docker compose ps
uv sync --frozen
uv run python -m database.init_db
docker compose exec postgres psql -U payment_user -d payment_db -c "\dt"
uv run fastapi dev main.py
```

Look for payments, payment_outbox and bakong_qr_sessions. Initialization creates missing tables and does not migrate existing columns. Stop FastAPI with Ctrl+C and use `docker compose stop postgres` to retain data.

## Example requests

In a second PowerShell window check [Swagger UI](http://127.0.0.1:8000/docs) and the public API. The second request should return 401 without IAM credentials.

```powershell
$api = 'http://127.0.0.1:8000'
Invoke-RestMethod "$api/"  # message = Bakong Payment API
curl.exe -i "$api/api/payments/orders/00000000-0000-0000-0000-000000000001"
```

For authenticated requests start IAM, Customer and Order services using the [project guide](../../README.md). Match their URLs in .env. Use an IAM access token in the current shell's IAM_ACCESS_TOKEN and an order UUID belonging to that customer in ORDER_ID. The first call lists existing attempts.

```powershell
$headers = @{ Authorization = "Bearer $env:IAM_ACCESS_TOKEN" }
$order = $env:ORDER_ID
Invoke-RestMethod "$api/api/payments/orders/$order" -Headers $headers
```

Optional Stripe Sandbox example for a pending test order. Set STRIPE_STORE_SANDBOX=1 in FastAPI and Next.js, supply test-only keys in FastAPI and restart both. Keep the webhook signing secret on the server. For elements this POST creates or resumes a Stripe test PaymentIntent. The server obtains the amount from Order Service.

```powershell
$body = @{ order_id = $order; provider = 'STRIPE'; ui_mode = 'elements' } | ConvertTo-Json
$session = Invoke-RestMethod "$api/api/payments" -Method Post -Headers $headers -ContentType 'application/json' -Body $body
# After completing the test checkout in the storefront
Invoke-RestMethod "$api/api/payments/$order/verify?provider=STRIPE" -Method Post -Headers $headers
Invoke-RestMethod "$api/api/payments/orders/$order" -Headers $headers
```

Bakong requires separate provider verification. Leave its credentials blank for this setup. For sandbox event delivery start Kafka and the Order consumer, configure KAFKA_BOOTSTRAP_SERVERS and a shared PAYMENT_EVENT_KEY of at least 32 characters, then enable PAYMENT_SANDBOX_EVENTS=1 and restart FastAPI. With the relay off, queued events remain in PostgreSQL. Check the order separately after verification.

## Section C · Order Checkout Endpoints

- `POST /api/payments` — Create a payment for an order (`BAKONG` or `STRIPE`) using server-verified order total from Order Service
- `GET /api/payments/{id}` — Return payment status and auto-expire timed-out Bakong QR sessions
- `GET /api/payments/{id}/qr` — Return the generated KHQR PNG image for a pending Bakong payment
- `POST /api/payments/{order_id}/verify` — Verify payment status (Bakong `check_transaction_by_md5` or Stripe PaymentIntent or Checkout Session) and enqueue `PaymentOutbox`
- `POST /api/payments/webhooks/stripe` (and `POST /api/v1/stripe/webhook`) — Verify Stripe webhook signature (no JWT) and update `payments` + `payment_outbox`
- `GET /api/payments/orders/{order_id}` — List payment attempts for an owned order

## Part 2 - Stripe UI Modes Comparison

Use the actual storefront at /checkout/{orderId}. The /classroom previews are illustrations.
The installed stripe-python 17.2.0 uses 2026-12-16.endive. Its Checkout Session enum
includes all four assignment names. New storefront Elements payments deliberately
use the PaymentIntents API instead of setting a Checkout Session ui_mode.
Existing Session-based Elements attempts can still resume.

| Store mode | Page host and Stripe API | React integration | Customization | Complexity | Use case |
| --- | --- | --- | --- | --- | --- |
| hosted_page | Stripe, Checkout Session hosted_page | Redirect to session.url | Branding | Low | Get started quickly |
| embedded_page | Merchant shell, Stripe-hosted checkout iframe, Session embedded_page | EmbeddedCheckout | Surrounding page | Low to medium | Stay on the store domain |
| form | Merchant layout, Stripe-managed Session form | CheckoutForm | Form appearance and page layout | Medium | Managed form with custom layout |
| elements | Merchant page, Stripe-hosted fields, PaymentIntent with automatic payment methods | Elements and PaymentElement | Layout, appearance and confirmation controls | High | Final checkout beside Bakong and order summary |

### Local configuration

Use three terminals. First follow Setup above in this directory. Keep existing environment
files. Configure the following values before launching FastAPI.

- STRIPE_STORE_SANDBOX=1 in both payment-service/.env and frontend-demo/.env.local.
- STRIPE_SECRET_KEY (sk_test_ only), STRIPE_PUBLISHABLE_KEY (pk_test_ only) and
  STRIPE_WEBHOOK_SECRET (current listener signing secret) in payment-service/.env.
  Only the publishable key and the scoped client secret go to the authenticated browser.
  Never paste the server key or signing secret into Next.js or a request. Avoid sharing
  redirect URLs, response bodies, CLI output or screenshots containing secrets.
- FRONTEND_URL and STOREFRONT_ORIGIN must match the browser origin, normally
  http://localhost:3000. Configure IAM_CLIENT_ID and its registered callback as
  described in the [root guide](../../README.md). PAYMENT_API_URL defaults to
  http://127.0.0.1:8000. Use the existing local IAM, Customer, Product and Order services.
- For order updates start Kafka, enable the Order sandbox listener and configure
  PAYMENT_SANDBOX_EVENTS=1, PAYMENT_EVENT_KEY and KAFKA_BOOTSTRAP_SERVERS as above.
  The signing key must match Order. For internal /api/v1 Bakong routes supply the
  configured X-Internal-API-Key. Store checkout uses IAM. Do not scan a real QR for Stripe tests.

Terminal 1, with the Stripe CLI authenticated to the same test environment, run

```powershell
stripe listen --events payment_intent.succeeded,payment_intent.payment_failed,payment_intent.canceled,checkout.session.completed,checkout.session.async_payment_succeeded,checkout.session.async_payment_failed,checkout.session.expired --forward-to http://127.0.0.1:8000/api/payments/webhooks/stripe
```

Copy the listener signing secret privately into the backend environment and keep the
listener running. In terminal 2 from payment-service run

```powershell
uv sync --frozen
uv run python -m database.init_db
uv run fastapi dev main.py
```

Initialization creates the additive stripe_events table with event_id as primary key.
Existing payment rows are retained. Run terminal 3 from payment-service after preparing
the frontend environment. Restart both processes after editing environment values.

```powershell
Set-Location frontend-demo
if (!(Test-Path .env.local)) { Copy-Item .env.example .env.local }
# Configure .env.local as above before starting Next.js
npm ci
npm run dev
```

### Checkout and verification

1. Sign in at http://localhost:3000, add an item, place a pending USD order and open
   checkout. Use a different pending test order per mode. Order Service owns the total.
   Product names are fetched separately. If unavailable the item reference remains visible.
2. Select Stripe and choose a mode. Hosted redirects. Load payment methods mounts
   the other modes. Enter details only in Stripe fields. Payment Element handles eligible
   methods and authentication through stripe.confirmPayment. Do not use real card details.
3. On return the browser asks FastAPI to verify. It never sets PAID from a query string.
   The signed webhook verifies raw bytes and checks the test object, reference, order,
   amount and currency. Both paths use the same status and outbox transaction. An intent
   requiring authentication or processing stays PENDING. A decline can retry the same
   intent. A still-active attempt blocks creating a competing provider or incompatible mode.
   Resume it or wait for a terminal state. Abandoning the page does not cancel an intent.
4. For Bakong use Generate Bakong KHQR to request the existing QR workflow. The store
   displays the amount, countdown and a status check. An expired QR can be regenerated.
   Bakong requires separate provider authorization and is outside Stripe Test Mode.
5. Verify the webhook delivery in the CLI and inspect the payment database below.
   Substitute an owned test order UUID. The Order database must also show PAID
   before describing the full flow as complete. If the listener missed an event,
   use Check payment status before retrying. A generic stripe trigger event has
   no matching store reference and cannot prove order reconciliation.

```sql
SELECT p.id, p.order_id, p.provider, p.status, p.amount_minor, p.currency,
       p.provider_reference, p.created_at, p.updated_at, o.sent_at,
       (SELECT count(*) FROM stripe_events e WHERE e.payment_id = p.id) AS event_count
FROM payments p LEFT JOIN payment_outbox o ON o.payment_id = p.id
WHERE p.order_id = '<order-uuid>';
```

### Stripe test scenarios

Use [Stripe test cards](https://docs.stripe.com/testing) with a future expiration
and test CVC in the browser only. The automated check uses official PaymentMethod IDs.

| Scenario | Stripe test card | Expected evidence |
| --- | --- | --- |
| Success | 4242 4242 4242 4242 | succeeded, PAID and one outbox record |
| Decline | 4000 0000 0000 0002 | card_declined, FAILED, no completion event in outbox |
| 3DS | 4000 0000 0000 3220 | requires_action, still pending until authenticated. Complete the challenge to verify success or fail it to inspect recovery |

### Explicit test runner

From payment-service with the virtual environment installed, Stripe CLI on PATH,
a test-only Stripe environment and a local PostgreSQL user allowed to create schemas

```powershell
uv run python -m tests.stripe_sandbox_check --test-only
```

This opt-in command creates Stripe test objects. It starts its own CLI listener on a
temporary loopback target. Stop other forwarding processes for the test account first.
It uses synthetic order quotes, real Stripe test API responses, a disposable PostgreSQL
schema and no Kafka relay. It expires the three trial Sessions, checks webhook-backed
success and decline, and stops the 3DS scenario at requires_action before cancelling
the test intent. It does not complete a browser challenge, authenticate a store user
or fulfill orders. The schema is removed at exit. Stripe test history remains.

For offline tests use a fresh PowerShell terminal in payment-service.

```powershell
$env:PYTHON_DOTENV_DISABLED="1"
$env:DATABASE_URL="sqlite+pysqlite:///:memory:"
$env:PAYMENT_SANDBOX_EVENTS="0"
.\.venv\Scripts\python.exe -B -m unittest discover -s tests
Set-Location frontend-demo
npm run build -- --webpack
npm run test:e2e -- --workers=1
```

For a separate rendering check build Next.js first, then from payment-service
in a fresh terminal run `uv run python -m tests.stripe_sandbox_check --test-only --render`.
It starts a temporary Next.js server and Chrome, supplies isolated session and order
fixtures and passes real Stripe test checkout responses to the page. It checks the
hosted destination and visible Stripe iframe dimensions, then cancels or expires
the test objects. It does not submit card data or verify the challenge UI.

The included Playwright suite uses storefront fixtures and a local Chrome installation.
It does not verify Stripe-hosted frames. See [Checkout Sessions](https://docs.stripe.com/api/checkout/sessions/create),
[Payment Element with PaymentIntents](https://docs.stripe.com/payments/accept-a-payment-intent-first?api-integration=paymentintents&payment-ui=elements)
and [webhook verification](https://docs.stripe.com/webhooks).


### Verification scope for Part 2

- FastAPI offline discovery passed 52 tests including the Bakong regression tests,
  Stripe signature validation, decline replay, mismatched intent data and provider locking.
- TypeScript, the Next.js webpack production build and six Chromium fixture tests passed.
- The opt-in Chrome check followed the hosted Stripe redirect and detected visible
  Stripe frames in embedded_page, form and elements using actual test objects.
- With Stripe CLI forwarding to the test receiver, success recorded PAID with one
  event and one outbox row. Decline recorded FAILED with one event and no outbox row.
  The 3DS test returned requires_action and was cancelled before challenge completion.
- These checks did not verify a full IAM to Kafka to paid Order run, a browser card
  submission, or settlement through a bank. The temporary database is discarded.
