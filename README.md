# ISTAD e-commerce · payment gateway assignment

## Payment Gateway Integration

[Part 2 checkout, four modes, Stripe CLI and test scenarios](microservices/payment-service/README.md#part-2---stripe-ui-modes-comparison) covers the active storefront. New Elements checkouts use PaymentIntents. Hosted, embedded and form use Checkout Sessions. Run the signed webhook listener and the sandbox event relay to verify the full order flow.


Start with the [setup and example requests](microservices/payment-service/README.md). The [environment template](microservices/payment-service/.env.example) and [Docker Compose](microservices/payment-service/docker-compose.yml) live beside FastAPI. Compose starts the payment database only. Run the following from the repository root in PowerShell on a fresh installation.

```powershell
Push-Location microservices/payment-service
if (!(Test-Path .env)) { Copy-Item .env.example .env }
# Replace the database password placeholder in .env before continuing.
docker compose config --quiet
docker compose up -d --wait postgres
uv sync --frozen
uv run python -m database.init_db
uv run fastapi dev main.py
# After Ctrl+C
Pop-Location
```

In a second terminal run `curl.exe -i http://127.0.0.1:8000/` and open [Swagger](http://127.0.0.1:8000/docs). A successful startup checks the local API and database. Provider credentials, IAM and Kafka are separate integration requirements.

For curated product imagery put licensed files in frontend-demo/public/catalog. Product Service accepts Spring properties market.products.<product-uuid>.gallery with comma-separated /catalog/file.webp paths and market.products.<product-uuid>.related with comma-separated product UUIDs. Unconfigured lists are empty. Only active related items render.




## Storefront handoff

Checkout uses /checkout/[orderId]. The storefront offers Stripe Sandbox only when configured. Bakong verification requires an independently configured provider account. The /classroom page explains the different Stripe layouts.

See the [desktop view](microservices/payment-service/frontend-demo/e2e/screenshots/storefront-desktop.png), [mobile navigation](microservices/payment-service/frontend-demo/e2e/screenshots/storefront-mobile.png) and [change list](ASSIGNMENT-COMPLETION-REPORT.md#storefront-change-list). The screenshots use the two-product Playwright catalogue.

| Website | What to do |
| --- | --- |
| `/`, `/products`, `/products/[id]` | Browse, sort, filter and load 12 more products at a time. Choose quantity on the detail page. |
| `/categories`, `/search?q=lamp` | Explore SKU groups or search by name and SKU. |
| `/wishlist`, `/cart` | Review browser-local selections. Use a private window on shared computers. |
| `/profile`, `/settings`, `/api/auth/account` | Create a customer, edit names, review security activity or open the configured IAM account portal. |
| `/orders`, `/orders/[id]`, `/orders/[id]/result` | Review the signed-in buyer's persisted orders and payment status. |

For the assignment use [independent service verification](#independent-service-verification) with `--serve`. For manually managed isolated environments start PostgreSQL, MongoDB, Kafka and Consul first. Start IAM, Customer, Product and Business before Order, then Notification, Gateway, FastAPI and Next. The runner starts seven Spring processes and a disposable Consul agent. Use only synthetic orders in either setup.


```powershell
Set-Location microservices/payment-service
uv run python -m database.init_db
uv run fastapi dev main.py
```

## Primary storefront and Gateway

Use [the independent service launcher](#independent-service-verification) with `--serve` for the disposable website. It starts IAM, Customer, Product, Order, Gateway, FastAPI and the primary Next.js app. The browser uses the printed URL and **Sign in**. The launcher creates an IAM account called `alpha` with the password you choose, and delivers verification messages to a private temporary file on your machine. Enter the six digits in the IAM page, approve the four requested scopes and complete your customer profile. Use only synthetic data. The local mailbox is a test adapter. Keep codes, URLs with query strings, private files, and browser storage out of recordings.

```mermaid
flowchart LR
    Browser --> Next[Next.js]
    Browser -->|Sign in and consent| IAM
    Next -->|PKCE and JWKS| IAM
    Next -->|Authenticated API requests| Gateway
    Gateway --> Customer
    Gateway --> Product
    Gateway --> Order
    Order -->|HTTP ownership| Customer
    Order -->|gRPC pricing| Product
    Order -->|order.created| Kafka
    Payment -->|Customer and order queries| Gateway
    Payment -->|Isolated HTTP result| Order
```

### Existing local development servers

For a separately prepared, isolated development stack the default addresses are IAM `localhost:9000`, Customer `9091`, Order `9092`, Product `9093`, Gateway `9999`, FastAPI `8000` and Next.js `3000`. The normal Spring profiles require working service discovery and their own database configuration. Use the composite build from the repository root in separate terminals with those prerequisites in place.

```powershell
.\gradlew.bat :microservices:iam-service:iam-main:bootRun
.\gradlew.bat :microservices:customer-service:customer-service-main:bootRun
.\gradlew.bat :microservices:product-service:product-service-main:bootRun --args="--spring.profiles.active=dev"
.\gradlew.bat :microservices:order-service:order-service-main:bootRun
.\gradlew.bat :microservices:gateway-server:bootRun
```

Check the existing IAM registration before starting. The source contains an initializer for `ecommerce-storefront` that skips an existing client. Its callback is `http://localhost:3000/api/auth/callback` and its post-logout URL is `http://localhost:3000/`. Do not change client registrations or grants to troubleshoot a login. The dedicated `local-market` client exists only in the isolated runner's temporary IAM database.

Review [the frontend template](microservices/payment-service/frontend-demo/.env.example) and merge only the settings you need into your existing `.env.local`. Restart Next.js after changing environment settings. Keep Next.js fixture mode off. To run against the default addresses from the repository root use

```powershell
Set-Location microservices\payment-service\frontend-demo
$env:STOREFRONT_ORIGIN = 'http://localhost:3000'
$env:IAM_ISSUER_URI = 'http://localhost:9000'
$env:IAM_CLIENT_ID = 'ecommerce-storefront'
$env:IAM_SCOPES = 'openid profile customer.read orders.read'
$env:GATEWAY_URL = 'http://localhost:9999'
$env:DIRECT_ORDER_API = '0'
npm.cmd run dev
```

Open **http://localhost:3000** and sign in from that origin. Use the same hostname throughout. The storefront owns its HTTP-only session. IAM serves the login, verification and consent screens. Next exchanges the code with IAM directly using PKCE and verifies the signed JWTs. Port 9999 is the API entry point. Opening it as the website can start Gateway's separate browser login for a different OAuth client.

| Browser path | Server request |
| --- | --- |
| `/api/auth/login`, `/api/auth/callback` | IAM `/oauth2/authorize`, `/oauth2/token`, `/oauth2/jwks` |
| `/api/store/customers/me` | Gateway `/customer-service/api/customers/me` |
| `/api/store/products` | Gateway `/product-service/api/products` after login. Anonymous browsing reads Product directly. |
| `/api/store/orders` | Gateway `/order-service/api/orders`. Order resolves Customer over HTTP and checks Product over gRPC. |

Restart rebuilt IAM and Gateway processes to pick up Java and route changes. Sign in again after restarting Next.js or IAM. In-memory PKCE handles and sessions are per Next process. A JSON `authenticated: true` response from `/api/auth/session` verifies the storefront session. A missing customer can indicate a new account or an unavailable service. Inspect the HTTP status of `/api/store/customers/me` before creating a new profile. A 401 requires authentication, 403 indicates denied access, 404 can mean no profile, and 503 indicates a service or discovery problem. Never paste a token into frontend configuration. Use the disposable launcher for checkout. It supplies dedicated database URLs, IAM mode, the temporary internal notification key and test signing material without relying on a developer's provider configuration.

Website routes are `/`, `/products`, `/products/[id]`, `/categories`, `/search`, `/wishlist`, `/cart`, `/checkout/[orderId]`, `/orders`, `/orders/[id]`, `/orders/[id]/result`, `/profile`, `/settings` and `/classroom`. Product and order pages consume service responses; the category grouping currently derives from live SKU prefixes because Product Service does not expose a category endpoint. Wishlist/cart state is browser-local. IAM account management is linked through the existing IAM endpoints and remains separate from storefront administration.

The production build and browser harness use the existing Node installation. Playwright browser tests use synthetic API fixtures and do **not** verify running-service integration, IAM login, persistent orders, provider rendering or payment acceptance. From the frontend directory, run `npm.cmd run build`, `npm.cmd exec tsc -- --noEmit` and `npm.cmd run test:e2e`. The tests start a separate Next production server on port `3010`; desktop/mobile screenshots are in `e2e/screenshots/`.

## Gateway Swagger UI and Postman

Restart Customer and Gateway after rebuilding. Open [Swagger UI](http://localhost:9999/swagger-ui.html). The old /scalar link redirects there. Select Product, Order, Customer or Business. Business requires a permitted session for its schema. API access remains subject to each service's security rules.

### Sign into Swagger through IAM

For an isolated development database, add `--iam.swagger-local.enabled=true` to IAM's IntelliJ **Program arguments** and restart IAM, then start Gateway. The switch defaults to false. Enabling it seeds the public `swagger-local` client only if absent and allows cross-origin token POSTs from `http://localhost:9999`. Turning the switch off does not delete an already registered client. No client secret is needed.

Open **http://localhost:9999/swagger-ui.html** using localhost. Select Product, then **Authorize ? iamLogin**. Keep client ID `swagger-local`, leave the secret empty and select `openid`, `profile`, `customer.read` and `orders.read`. Click **Authorize**, sign in through IAM and consent. The PKCE popup returns to `http://localhost:9999/webjars/swagger-ui/oauth2-redirect.html`. Close the dialog and try GET products. Keep Swagger responses, curl headers and tokens private. Use Logout in the dialog when done.

Import [the collection](microservices/postman/istad-microservices.postman_collection.json) and [local environment](microservices/postman/istad-local.postman_environment.json). Use folder 4 for Gateway reads. Use a local, short-lived IAM shopper access token in the private shopper_token value with customer.read and orders.read. Never export populated secrets. Client credentials do not identify a shopper. For browser session access use the Next routes above.


## Independent service verification

From the repository root use JDK 25 (`JAVA_HOME`), Node 24, Python 3.15 with uv, the project's frontend packages, Chrome or Playwright Chromium, and Docker Desktop running Linux containers. Cache `postgres:16-alpine`, `mongo:7.0` and `apache/kafka:4.4.0` locally. The runner uses `--pull=never`. The commands below assume an existing Gradle cache. On a new machine prepare dependencies first.

```powershell
Push-Location microservices\payment-service
uv sync --frozen
Set-Location frontend-demo
npm.cmd ci
$env:NEXT_PUBLIC_STRIPE_PUBLISHABLE_KEY = ''
npm.cmd run build -- --webpack
if ($LASTEXITCODE -ne 0) { throw 'Frontend build failed' }
Pop-Location

.\gradlew.bat --offline --max-workers=2 --console=plain -I verification/classpaths.gradle `
  :microservices:iam-service:iam-main:verificationClasspath `
  :microservices:customer-service:customer-service-main:verificationClasspath `
  :microservices:product-service:product-service-main:verificationClasspath `
  :microservices:order-service:order-service-main:verificationClasspath `
  :microservices:business-service:verificationClasspath `
  :microservices:notification-service:verificationClasspath `
  :microservices:gateway-server:verificationClasspath
if ($LASTEXITCODE -ne 0) { throw 'Classpath preparation failed' }
$python = '.\microservices\payment-service\.venv\Scripts\python.exe'
& $python verification/verify_services.py
```

For an interactive website run `& $python verification/verify_services.py --serve` instead of the last command. Use a fresh, synthetic IAM password. Open the printed storefront origin, keep the terminal open, and press Enter to stop. The port changes for each launch. Rerun the classpath export after backend edits, and rebuild Next after frontend edits. Reuse installed dependencies when already prepared.

- The launcher starts three loopback-published containers, with distinct IAM, Product, Order and payment databases in PostgreSQL, a Customer database in MongoDB with the unique `iamUserId` index and a single Kafka broker. The processes use a temporary working directory for IAM and a static Spring Cloud service list instead of Consul. Only the new containers are stopped on exit.
- `LocalIam.java` boots the existing IAM application, creates two synthetic accounts and the approved four-scope, consent-required PKCE client in the disposable database. A local mail sender accepts only the two test recipients. Browser automation submits the actual credentials form, one-time code and consent. The application issues and validates its own JWTs.
- The launcher excludes shared databases, external providers, real mail delivery, deployed discovery and TLS. It does not prove Kafka payment-result delivery or deployment readiness. See [observed results](ASSIGNMENT-COMPLETION-REPORT.md#independent-service-verification).

## Four Stripe UI modes

| Mode | Host and integration | Customization and customer experience | Best fit |
| --- | --- | --- | --- |
| `hosted_page` | Stripe page via session URL | Limited styling, customer leaves the site and returns | A simple redirected checkout |
| `embedded_page` | Stripe checkout embedded in the site with `EmbeddedCheckout` | Site surrounds a managed checkout, no full-page redirect | A full checkout inside an existing site |
| `form` | Stripe `CheckoutForm` inside merchant layout | Merchant controls surrounding content and placement | A branded page with a managed form |
| `elements` | Merchant-designed page with `PaymentElement` | Most layout control, order summary and method selector can share the page | Custom unified checkout |

The page at `/classroom` presents four static, selectable illustrations only. It does not load Stripe SDK components, call a provider, collect financial information or make network requests. Hosted redirect, `EmbeddedCheckout`, `CheckoutForm` and `PaymentElement` describe the provider integration patterns, not working UI in this application. Any provider-rendered demonstrations require separate approval and verification.

## Verification

Use the independent runner above with fresh disposable infrastructure. For browser checks run npm.cmd run build and npm.cmd run test:e2e in frontend-demo. For checkout boundary tests run python -m unittest tests.test_hosted_checkout tests.test_store from payment-service with an isolated DATABASE_URL.
