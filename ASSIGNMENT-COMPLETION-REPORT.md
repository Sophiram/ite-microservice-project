# ISTAD payment integration · December 2026

## Current checkout verification

This run supersedes payment results and counts in the historical notes below. The storefront has no local payment outcome controls. The only mounted order payment routes are history, Stripe Sandbox creation and provider verification. The old fixed-price API is no longer mounted. Existing database rows and tables were left intact.

Next production build and TypeScript passed. Five Chromium checks passed in 53.1 seconds. Six targeted Python tests passed across test_store and test_hosted_checkout. The isolated runner passed two IAM logins, ownership denial, price rejection, unavailable checkout, a persistent pending order, Consul, Business HTTP, Notification consumption and order.created. Provider access was disabled during that run. No Bakong settlement or Stripe Sandbox provider response was verified. Reimport the updated Postman collection to replace historical requests.


## Final integrated run (31 December 2026)

This run supersedes the earlier PENDING-only result. Selected Java suites passed 106 tests (IAM 47, Customer 12, Product 12, Order 34, Business 1) with zero failures, errors or skips. FastAPI passed 49 offline tests. TypeScript, Next.js production and IAM UI builds passed. All six Playwright tests with intercepted responses passed in 48.1 seconds.


During verification we fixed a TypeScript declaration order error, Stripe retry selection and a check that assumed Kafka partition order. The final check matches events by order ID. No provider settlement, live email, social sign-in, Consul discovery or independent Business and Notification runtime was tested.


## Independent service verification

### Storefront login and Gateway fix

The Next.js developer log recorded three `200 text/html` token responses. A fresh local browser run reproduced a redirect after successful password, OTP and consent. The IAM exception came from Spring Security's `JwtGenerator.getAuthenticationTime`. The custom verification handler had stored a username and application authorities, leaving the ID token generator without an authentication factor timestamp. Following that redirect automatically hid the error behind an HTML response.

| Changed file or group | Purpose |
| --- | --- |
| `TwoFactorSession.java` | Store the same Spring User principal type as form login, erase credentials, rotate an existing session ID and record the successful one-time factor. The existing IAM token customizer resolves the principal to its UUID. The factor is authentication metadata and does not add a business role, scope or client grant. |
| `TwoFactorAuthControllerTest.java` | Preserve rejected-code, redirect and exact role checks. Assert erased credentials and the issued timestamp on the single additional factor. |
| `EmailVerificationService.java` | Use secure randomness for codes and remove code, token, link and recipient logging. Configure mail delivery for ordinary development. The test process replaces delivery only. |
| `lib/iam-auth.ts`, `app/api/auth/login/route.ts`, `app/api/auth/callback/route.ts`, `app/api/auth/logout/route.ts` | Use one configured origin, single-use server-side PKCE state and nonce, direct IAM token requests with JSON accept and manual redirect handling, and signature, issuer, client, subject, expiry and nonce checks. Keep access tokens server-side. |
| `components/StoreShell.tsx`, `app/api/auth/session/route.ts`, `app/api/store/[...path]/route.ts`, `app/cart/page.tsx`, `.env.example` | Explain sign-in failures, route the authenticated catalogue, Customer and Order through Gateway and omit customer IDs from cart submissions. Keep anonymous browsing and IAM endpoints separate. |
| Gateway `application.yaml`, `GatewayRouteConfig.java` | Add explicit Customer and catalogue routes and keep their prefixes out of the Next catch-all. Retain the existing JWT filter and Order route. |
| `OrderDetailResult.java` | Import the existing nested address record to unblock compilation. |
| FastAPI `services/store_client.py` | Separate isolated IAM identity verification from the legacy test harness identity, and separate Gateway order reads from the local internal notification address. |
| `verification/classpaths.gradle`, `verification/LocalIam.java`, `verification/verify_services.py`, `frontend-demo/verify-login.mjs` | Export real application classpaths, isolate IAM test settings, start disposable stores and independent processes, deliver local verification mail and drive Chrome without logging request queries. |
| `README.md`, this report, `DEMONSTRATION-GUIDE.md`, `VIDEO-SCRIPT.md`, `SUBMISSION-CHECKLIST.md` | Document the independent launcher, default port mapping, service routes, test evidence and limits. |

### Final regression evidence

| Run | Result |
| --- | --- |
| Selected Gradle tests | 106 passed, 0 failures, errors or skips in fresh XML. IAM 47, Business 1, Product 12, Customer 12 and Order 34. Includes the IAM login and Swagger preflight checks. Only ownership and persistence suites were selected in Order main to exclude the development-database-dependent `BusinessTest`. |
| Next.js | Production webpack build and `tsc --noEmit` passed. |
| UI tests | 6 Chromium tests passed using intercepted API calls. The live local service run is separate. |
| Identity and access | Password, local email OTP, consent and PKCE returned to `/profile` for both accounts. The session held an IAM UUID, exactly `openid profile customer.read orders.read` and an HTTP-only session cookie. Missing session returned 401. Gateway denied missing and malformed credentials. Logout followed IAM back to the storefront and protected access returned 401. |
| Customer, Product and Order | Created two profiles (201), duplicate creations gave 409, and `/me` matched the session. The authenticated catalogue returned the seeded product. Order rejected a tampered total (400), persisted a USD 17 order, rejected a conflicting owner (403), hid another buyer's summary and details (404) and filtered order history. |

**Limits.** The exercise used temporary ports, PostgreSQL and MongoDB, an isolated broker, a static service list, a local mail adapter and the approved `local-market` public client. Chrome exercised IAM, consent, product selection, cart, checkout, result and history. Profile creation, tampering, cross-customer checks and duplicate submission used the session request client. Separate UI tests used mocked responses. The interactive `--serve` prompt, delivery to external email, the user's existing `ecommerce-storefront` registration, already-running default-port processes, Consul, TLS and deployed behavior were not tested by this run. Restart rebuilt services before testing that environment. In-memory sessions require one Next process. The provider demonstration remains for an authorized operator or instructor.

## Earlier independent service verification

Historical results from before the storefront fix follow. The earlier December 30 check exercised the existing applications in separate JVMs. This run uses the production main classpaths, fresh PostgreSQL databases, a separate MongoDB instance and an isolated Apache Kafka 4.4.0 broker. It makes no payment request. The [startup commands](README.md#independent-service-verification), [submission checklist](SUBMISSION-CHECKLIST.md) and [recording sequence](DEMONSTRATION-GUIDE.md) distinguish this evidence from the website demonstration.

| Check | Observed result |
| --- | --- |
| Startup | All five JVMs started independently on temporary local ports. IAM, Product and Order used distinct PostgreSQL databases. Customer used a fresh MongoDB database and a test-created unique index. Spring Cloud's static service list supplied local addresses. |
| IAM | The actual authorization server published OpenID discovery metadata and a JWKS. The test driver used the running instance's ephemeral key for synthetic signed JWTs. The signed fixtures carry only test scopes and never change client registrations or permissions. |
| IAM login and PKCE | An HTTP client fetched `/login?lang=km`, confirmed the HTML language and loaded the referenced JavaScript bundle. Local form sign-in with a randomly generated password for the disposable database's seeded identity completed an authorization-code exchange with PKCE for `iam-browser`. The callback was checked without navigating to it. The IAM-issued `openid`-only token received 403 from both Customer and the protected Gateway order route. |
| Gateway | Both configured rewrites, `/order-service/api/orders/{id}` and `/my-order/api/orders/{id}`, returned the same owner-scoped result as direct Order HTTP. An anonymous Gateway request redirected to the configured login entry point with 302. Direct Customer and Order calls without authentication returned 401. |
| Invalid credentials | Malformed, wrong-issuer, expired and incorrect-signature JWTs returned 401 at both Customer and Gateway. The run never printed bearer values. |
| Customer and scopes | Two separate synthetic profiles were created over HTTP. Each `/me` resolved the correct owner. Duplicate creation returned 409. The two colon forms and the ordinary login scopes alone returned 403. Both dotted scopes were necessary for order reads. |
| Product and pricing | A synthetic product was created and read via the Product HTTP controller. Order validated the price through the Product gRPC adapter. A changed total returned 400. The valid order for two items at USD 8.50 persisted with a USD 17.00 total. This is not a test of Product authorization policy. |
| Order ownership | A conflicting customer ID returned 403. With no client customer ID, Order obtained the authenticated profile over HTTP. Gateway creation returned 201. The owner read the saved pending order through both aliases and directly. A second signed-in customer received 404 on all three paths. |
| Kafka | The actual Order publisher sent `order.created`. A console consumer read the keyed record from the isolated broker and matched the order ID, customer ID, business ID and numeric total. Currency was checked on the HTTP receipt. The event does not include currency. |

**Initial failure and resolution.** The first broker comparison failed when the verifier parsed the entire console output as one record. The check now selects the keyed JSON line, requires exactly one matching line in the single-record sample and compares every expected field. The rerun passed. This validates delivery of an order-created message, without claiming exactly-once delivery or a broker-backed payment consumer.

**Historical driver.** The previous HTTP-only run used a standalone test driver. The current verification command uses LocalIam and the browser flow documented above.


### Earlier regression evidence

- On 30 December the root composite reran the original 102 selected tests. Fresh XML confirmed IAM 43, Business 1, Customer 12, Product 12 and Order 34, with zero failures, errors or skips. Both Customer and Order persistence integration classes ran three tests each.
- An earlier isolated IAM run reported `IamEndToEndTest` failing at its `/login` body assertion. A later focused rerun on 30 December with JDK 25 executed the unchanged test and passed (1 test, 0 failures, 0 skips); its registration validation, authorization/consent, PKCE exchange, claims and protected-resource assertions all completed. The earlier failure and total remain historical, not the latest focused result.
- Across the earlier two broad Gradle commands the recorded total was **103 distinct passing tests and 1 failing test**. The environment-dependent Order main `BusinessTest` was excluded. This selection does not represent every task in the repository.
- These totals do not count the five-service command as a JUnit test. Its HTTP, gRPC and broker assertions run separately. The earlier results below are historical and must not be added to these counts.

## Initial inspection and gap analysis

Source reviewed was the four-page **VIII. Assignment - Payment Gateway Integration.docx.pdf** in Downloads. Its name omits the requested (2) suffix. The deadline is 31 December 2026 at 11:59 PM, with a 25% late penalty. This report does not assign a grade.

| Area | Initial evidence | Work needed |
| --- | --- | --- |
| General | One Python FastAPI payment project, SQLAlchemy payments, PostgreSQL Compose, client modules, Pydantic schemas. Legacy versioned routes use TEST-001. | Exercise PostgreSQL in isolation, protect access, add assignment URLs and examples. |
| Bakong · 25 | Handwritten KHQR, ten routes, verification helper and process-local limiter. | Check timeout, renewal ceiling, polling, fields, expiry, transaction reuse and mismatch cases offline. Bank demonstration reserved for instructor. |
| Stripe and page · 25 | Existing Next classroom UI, four SDK modes and signature check. Webhook acknowledges events without applying payment state. | Correlate signed fixtures, handle replays and failures, show both methods on one page and document differences. |
| Video · 20 | No submitted recording verified. | Provide sequence, exact logo positions, evidence and explicit external demonstration boundaries. |

## Boundary check

Customer WebFlux requires `customer.read`, including profile creation and `GET /api/customers/me`. Neither `customer:read` nor `customer:self` satisfies it. Order reads require `orders.read`. Both order creation and reads need `customer.read` for the downstream profile lookup. IAM MVC login scopes do not guarantee those resource scopes. Only synthetic identities carry the explicit test scope set. No registration, real token, or permission change is part of this work.

## Verification scope · 30 December 2026

**Implemented and verified** below refers to the stated local evidence. A mocked request proves neither provider acceptance nor settlement. The project was already a dirty working tree when this work began. No commit or push was made. The [root README](README.md) contains the setup, architecture, state model, API examples and test commands.

### General requirements

| PDF requirement | Status | Evidence or remaining gap |
| --- | --- | --- |
| One FastAPI payment service with separate provider clients | Implemented and verified | `main.py` mounts one set of routers at a time. Existing Bakong and Stripe services remain separate. The old Java reference is inactive. |
| Pydantic requests, responses and appropriate HTTP errors | Partially implemented | Typed creation, scenarios, order quotes, payment results and webhook envelope. The image is binary. Nested provider event fields are still checked explicitly and some legacy envelopes remain dictionaries. |
| Persist order, amount, currency, method, status and transaction reference | Implemented and verified | Existing SQLAlchemy repository and actual disposable PostgreSQL. Concurrent attempts, replay and duplicate references tested. |
| Secrets kept server-side, placeholder examples and Git ignores | Implemented and verified | Checked ignore rules for local env files, virtual environment and Next build. No tracked `.env` or `.env.local` found. Browser received an opaque HttpOnly session. Git history and deployment secrets were outside this check. |
| README with installation and examples, Docker Compose and env template | Implemented and verified | Root and service guides, placeholder template, four Compose configuration checks. Existing dependency installations were reused. A clean-machine install remains untested. |
| Submit to GitHub | Missing | Explicitly excluded from this workspace task. Existing staged, unstaged and untracked files need owner review before submission. |

### Part 1 · Bakong · 25 points

| Requirement | Status | Evidence or remaining gap |
| --- | --- | --- |
| KHQR without a specialized library | Implemented and verified | Project TLV assembly and parser, standard-library `crc_hqx` and `hashlib.md5`. CRC known-answer, duplicate tag, checksum corruption and digest tests. No new cryptographic implementation. |
| Dynamic account, currency, amount, bill, expiry and QR image | Implemented and verified | Non-payable USD and KHR fixtures, decoding, five-minute expiry, image response and browser display. The storefront image encodes a test label and digest only. |
| Payable QR and real-bank demonstration | Requires instructor or authorized operator verification | No account setup, real QR, bank app or funds used. |
| All ten asynchronous POST operations in Section A | Implemented and verified | `test_bakong_endpoints.py` exercises the ten router operations through HTTPX MockTransport. They share a generic client method and the renewal method. |
| Bearer header, timeout and renewal on 401 with one retry | Implemented and verified | Successful renewal and repeated 401, 30-second timeout configuration, timeout to 504, malformed response to 502, provider 429 and 503. |
| Check payment using MD5 and exact receiver, currency and amount | Implemented and verified | Mock MD5 endpoint and separate synthetic receipt checks. Wrong digest, receiver, amount, currency and reused reference rejected. There is no production reconciliation worker. |
| 100 requests per day and combined lookups | Partially implemented | Outbound call 101 rejected, rolling 24-hour expiry tested. Both list endpoints exercised. Bounds checked on MD5 batches. The limiter is per process, resets at restart and does not schedule or coordinate distributed polling. Local status polls make zero provider requests. |

Section A coverage includes `renew_token`, `generate_deeplink_by_qr`, `check_transaction_by_md5`, `check_transaction_by_hash`, `check_transaction_by_short_hash`, `check_bakong_account`, `check_transaction_by_instruction_ref`, `check_transaction_by_external_ref`, `check_transaction_by_md5_list` and `check_transaction_by_hash_list`.

### Part 2 · Stripe and custom checkout · 25 points

| Requirement | Status | Evidence or remaining gap |
| --- | --- | --- |
| API version and four session parameter sets | Implemented and verified | Installed Python SDK reported `2026-12-16.endive`. The PDF specifies `2026-03-25.dahlia` or later. All four builders and stubbed SDK session creation ran. |
| `hosted_page` with a hosted redirect | Implemented but not verified | Existing session URL handoff retained. No hosted navigation executed. |
| `embedded_page` with `EmbeddedCheckout` | Implemented but not verified | React component builds. No external widget loaded. |
| `form` with `CheckoutForm` | Implemented but not verified | React component builds. No provider form rendered. |
| `elements` with styled `PaymentElement` | Not implemented as provider UI | `/classroom` shows an offline illustrative preview only; it does not load `PaymentElement` or collect payment data. |
| Bakong image, amount, countdown and new preview | Implemented and verified | Browser loaded the inert PNG, expired a test attempt and retried. Backend tests move the expiry time to exercise timeout. |
| Signed webhook and replay-safe confirmation independent of redirect | Implemented and verified | Local Stripe SDK signature checks, rejected invalid, live, unpaid and mismatched fixtures. Replayed event acknowledged without a second transition. |
| Successful, declined and additional authentication scenarios | Implemented and verified | Local state transitions and browser flows. No real card data entered. |
| Actual provider test cards, rendered Stripe modes and demonstrations | Requires instructor or authorized operator verification | No hosted service, payment method or test account used. |
| README comparison of hosting, customization, experience and use cases | Implemented and verified | [Four-mode comparison](README.md#four-stripe-ui-modes). |

### Part 3 · E-commerce website · 30 points

| Requirement | Status | Evidence or remaining gap |
| --- | --- | --- |
| Use existing IAM, Customer, Product and Order services | Implemented and verified | Primary Next routes reached the independent Spring services through Gateway, including Customer HTTP and Product gRPC validation. |
| Website sign-in and JWT verification | Implemented and verified | Two isolated accounts completed the primary storefront login and received server-held sessions backed by IAM-issued JWTs. |
| Local IAM issuer and resource scopes | Implemented and verified | The temporary public PKCE client received exactly openid, profile, customer.read and orders.read. The earlier openid-only check failed authorization as expected. |
| Deployed client scope compatibility | Implemented but not verified | No existing registrations changed. Only the disposable public client was exercised in this storefront test. |
| Product catalogue, product details, availability and quantity | Implemented and verified | The independent run served one seeded Product over Gateway. Additional synthetic fixtures exercised stock, quantities, repeated lines and sold-out UI. Inventory decrement was not verified. |
| Customer profile and ownership | Implemented and verified | Synthetic profile lookup, `/me`, isolated Mongo unique `iamUserId` index, duplicate creation 409 and cross-user checks. |
| Create and query orders and never trust the browser total | Implemented and verified | Test cart accepts identifiers and quantities. Java validates price and subtotal, scopes the order to its customer and supplies USD total. The payment service rejects submitted amounts. Separate R2DBC integration tests verify real persistence. |
| Section C `POST /api/payments` | Implemented and verified | 201 on creation. Only the server quote supplies minor units. Extra input rejected. |
| Section C `GET /api/payments/{id}` | Implemented and verified | Owner-scoped state, versioned alias, expiry and retry of undelivered results. |
| Section C `GET /api/payments/{id}/qr` | Implemented and verified | Pending Bakong attempt only. Inert PNG returned. Other customer 404, closed attempt 409. |
| Section C `POST /api/payments/webhooks/stripe` | Implemented and verified | Signed test payload without JWT, idempotent processing and correlation checks. |
| Failed, cancelled and expired outcomes, retry and no double payment | Implemented and verified | Unique partial index, locked transitions, concurrent attempts, duplicate references, failed delivery retry and idempotent order consumer. |

### Part 4 · Video · 20 points

| Requirement | Status | Evidence or remaining gap |
| --- | --- | --- |
| Introduction, architecture and backend explanation | Implemented but not verified | [Narration and recording sequence](DEMONSTRATION-GUIDE.md) prepared. |
| Explain KHQR and the ten HTTPX calls | Implemented but not verified | Algorithm and operation notes prepared for recording. |
| Demonstrate three Stripe modes and custom payment page | Requires instructor or authorized operator verification | Classroom SDK source and mocked sessions are available. External UI demonstration is separate. |
| Record both full payment journeys and error cases | Missing | Local flows and tests were run. Recording is still required. |
| Official logo layout, clear picture and narration | Implemented but not verified | Guide lists the PDF's exact ISTAD, MTPC and CBRD transforms. No rendered video or audio reviewed. |
| Submit one finished video | Missing | No video generated, uploaded or submitted. |

## Implementation and files changed

These are the changes for this assignment relative to the existing workspace. Earlier staged changes and untracked code are not counted as new assignment work.

### Java

| File | Change |
| --- | --- |
| `customer-service/.../InitiateCustomerUseCase.java` | Removed profile fields from the initiation log. No behavior or mapping change. |
| `order-service/order-service-restapi/build.gradle` | Added test-only service dependencies from the version catalog and managed Kafka clients. Added `storeClasspath` to write an ignored Java argument file for the existing test source set. |
| `order-service-restapi/src/test/.../store/StoreFixture.java` | Wires IAM, customer, product and order application services to synthetic data and test repositories. Calculates the quote from the product catalogue. |
| `StoreEvents.java` | Uses Kafka MockProducer and JSON records to validate and deduplicate test results before calling the aggregate. |
| `StoreEventsTest.java` | Tests failure, cancellation, expiry, repeated success, mismatched data and reference reuse. |

Reused `LoadUserForAuthenticationUseCase`, `InitiateCustomerUseCase`, `QueryCustomerUseCase`, `QueryProductService`, `InitialOrderUseCase`, `ValidateOrderPriceUseCase`, `QueryOrderUseCase`, the existing repositories as ports and the Order aggregate. No new modules, production dependency edges, controller moves or active Kafka subscriptions were added. The composite built without a task cycle. No changes to `payment-service-old`, `spring-auth-server` or `order-service-messaging` were required.

### FastAPI under microservices/payment-service

| File | Change |
| --- | --- |
| `services/store_client.py` | Checks the local JWT and obtains verified customer and order data. Publishes only to the loopback test receiver. |
| `services/bakong.py` | Removed raw upstream debug prints. Provider authentication, renewal and retry logic stay intact. |
| `pyproject.toml` and `uv.lock` | Added PyJWT with uv for independent token validation. |
| `tests/test_bakong_endpoints.py` | Added checks for missing internal key and out-of-range list lengths. |
| `tests/test_offline_boundaries.py` | Added KHQR field and checksum tests, request quota, timeout, malformed responses and retry ceiling. |
| `tests/test_store.py` | Cross-process identities, PostgreSQL, order totals, ownership, receipt reuse, event signatures, interrupted dispatch and race tests. |
| `.env.example` and `env.additions.example` | Empty placeholders for local and original configuration, including database keys. |


### Existing Next app under frontend-demo

| File | Change |
| --- | --- |
| `components/`, `app/*` pages and `app/storefront.css` | Service-backed Next storefront routes, responsive blue/navy design, product imagery with fallback, cart/wishlist and account/order pages. |
| `app/classroom.tsx` | Offline-only explanatory previews for hosted, embedded, form and Elements patterns; no provider SDK UI or requests. |
| `app/api/auth/*`, `lib/iam-auth.ts`, `app/api/store/[...path]/route.ts` | PKCE/JWT validation and server-held session ID, plus allowlisted service proxy. The approved local-market client is created only in the disposable IAM database. |
| `e2e/storefront.spec.ts`, `playwright.config.ts` | Playwright runs four UI/payment scenarios with intercepted synthetic APIs; screenshots are saved under `e2e/screenshots/`. |
| `.env.example` | Local OAuth/service URL template with no credentials. |

### Earlier storefront verification results

| Run | Actual result |
| --- | --- |
| Gradle root composite, JDK 25, offline, forced test execution | **102 passed, 0 failed, 0 errors, 0 skipped**. Fresh XML totals were IAM 43, Business 1, Customer 12, Product 12 and Order 34. Includes three isolated MongoDB and three isolated PostgreSQL integration tests. |
| Next build with webpack | Compiled and passed TypeScript checks. |
| Docker Compose | `config --quiet` returned 0 for `microservices/payment-service/docker-compose.yml`, `deployment/postgres/docker-compose.yaml`, `deployment/mongodb/docker-compose.yaml` and `deployment/kafka/docker-compose.yml`. Persistent stacks were not started. |

The first browser check encountered an early page-load race. After synchronizing the test, it detected four attempted Stripe SDK script loads. External resolution was blocked. Switching to the pure SDK import and initializing it only in the classroom handler eliminated those attempts. The build and both browser journeys passed again after the receipt refresh correction.

The original Gradle selection intentionally avoided the environment-dependent `BusinessTest` in Order main, IAM full-environment and IAM database suites. See [the exact tasks](README.md#verification). Results count executed tests only. These totals cannot establish production readiness.

### Documentation, security and demonstration handoff

- [Root README](README.md) and [payment README](microservices/payment-service/README.md) document setup, architecture, API examples, modes and test boundaries. [Controller notes](CONTROLLER-REFACTORING.md) distinguish the baseline checks from this run.
- [Recording guide](DEMONSTRATION-GUIDE.md) covers title and logos, architecture, algorithms, modes, both checkout journeys, errors, evidence and conclusion. Record and review the final export separately.
- The synthetic issuer and session store are local test tools. Do not deploy this runner or share its credentials. No OAuth2 registration was changed. Customer's existing read scope also covers creation. Previous IAM security review items remain in the controller report.
- The four-second status check reads the local database only. There is no provider polling, shared quota store, background delivery worker, deployed payment-result consumer or real fulfillment. Dynamic discovery, real TLS and independent service-to-service credentials remain unverified.
- The instructor or authorized operator must assess official provider demonstrations, the real-bank requirement and the finished video. The repository owner controls any GitHub submission. No payments, real database updates, provider provisioning or external submission were performed.

## Current storefront redesign and validation


The source already contains an initializer for ecommerce-storefront. It does not update an existing database entry. The isolated run creates a dedicated local-market client with the approved loopback callback and four scopes. No existing registration or credential was edited. The five UI tests in this section use fixtures. See the independent service evidence above for separate running-service checks.

| Check | Result |
| --- | --- |
| Next.js production build | Passed after the redesign |
| TypeScript (`tsc --noEmit`) | Passed |
| Playwright E2E | 6 passed: narrow account navigation, catalogue/detail and wishlist, mobile navigation/no horizontal overflow, search/categories, profile/settings/order detail/payment mode guide, Bakong expiry/retry/success, and Stripe decline/cancel/retry. All application API responses are synthetic fixtures; no IAM or microservice API nor payment provider is contacted. |
| Screenshots | `microservices/payment-service/frontend-demo/e2e/screenshots/storefront-desktop.png` and `storefront-mobile.png`; display the test catalogue identity `e2e-customer`, not a real customer or proof of live services. Remote Unsplash product imagery may load; local fallback placeholders are shown when an image fails. |
| FastAPI isolated suite | 49 passed after adding PyJWT's `crypto` extra (`pyjwt[crypto]`), which supplies the cryptography dependency required to verify RS256 IAM keys. |
| IAM `IamEndToEndTest` | 1 passed, 0 failed, 0 skipped on focused rerun; assertions were unchanged. |
| Product Service main test task | Gradle build successful; task reported `NO-SOURCE` (no main-module test classes). Earlier Product module test evidence is listed above. |
| Isolated multi-service test | See the separate independent service verification at the top of the report. |

### IAM feature inventory

This is a source-and-test-surface inventory, not a claim that every IAM feature has passed a live test. Customer account capabilities remain in IAM; administrative capabilities remain separate from storefront routes.

| Feature | Implementation status | Test evidence for this change |
| --- | --- | --- |
| Registration | Implemented (IAM registration use case and REST endpoint) | Registration validation ran in the passing `IamEndToEndTest`; actual creation via the storefront was not exercised. |
| Login and OIDC | Implemented (Authorization Code + PKCE, OIDC metadata/JWKS, JWT claims) | The existing iam-browser test passed. Chrome also completed sign-in and consent through the dedicated temporary storefront client. |
| Email verification | Partially implemented (send/verify use cases exist; local mail delivery is configuration-dependent) | The login challenge used a local test mail adapter. External email and account activation were not tested. |
| Forgot/reset password | Partially implemented (admin reset and authenticated password change exist; no complete self-service forgotten-password flow was verified) | Not tested here. |
| Social login | Partially implemented (Google, GitHub, Facebook and Telegram registrations/configuration exist) | External provider credentials and callback flows were not configured or tested. |
| Two-factor authentication | Implemented (REST endpoints and application use case) | TwoFactorAuthControllerTest and TwoFactorAuthUseCaseTest passed. The controller test now also verifies the server principal type and erased credentials. |
| Account settings | Partially implemented (IAM profile, password and linked-identity APIs; customer profile is separate) | Storefront page renders but its IAM operations were not exercised against IAM. |
| Session management | Implemented (list/revoke own sessions and administrative session controls) | Existing session service test exists; no live session-management browser test here. |
| Login history | Implemented (self and administrative query endpoints) | Not tested here. |
| Connected applications | Implemented (list and revoke endpoints) | Not tested here. |
| User management | Implemented (administrative user lifecycle, profile and password endpoints) | Not tested here. |
| Roles and permissions | Implemented (CRUD, assignment, revocation and authority calculation use cases) | Existing domain/security test sources exist; not rerun here. |
| OAuth2 client management | Implemented (administrative client metadata API and OIDC registration endpoint) | Local startup seeded the approved temporary client only in a disposable database. No deployed administrative operation was tested. |
| Audit logs | Implemented (audit-log query and append endpoints/use case) | Not tested here. |

Remaining local limitations: storefront login needs an approved OAuth client and matching scope grants; Next server sessions are held in process memory; product categories are currently derived from SKU prefixes; wishlist/cart are browser-local; remote product imagery uses Unsplash and can fall back to an identity/SKU placeholder; IAM mail/social provider configuration and several account/admin flows need independent tests. No real payment UI, card handling, bank QR acceptance or settlement is implemented or claimed.

## IAM inventory

| Area | Existing implementation and evidence |
| --- | --- |
| Sign-in, OTP and consent | IAM login page, TwoFactorAuthController, authorization code and PKCE. Exercised with two temporary users and a local mailbox. |
| Registration and email verification | IamPageController handles registration and verification. External delivery was not exercised. |
| Recovery | Administrative reset UI exists. A complete public forgot-password and reset-by-email flow was not identified. Signed-in password changes use UsersController. |
| Social identity | Existing OAuth and Telegram handlers and linked identities remain in IAM. External logins were not exercised. |
| Self-service | Account portal, password change, login history, connected apps and stored sessions use existing IAM controllers. The storefront edits customer names separately. Revocation and password updates were not tested against live accounts. |
| Administration | Users, roles, permissions, registered clients, audit logs and configuration remain behind IAM controls. No storefront admin entry was added. |

## Storefront change list

Paths below are relative to `microservices/payment-service/frontend-demo` unless specified. The list describes this redesign, excluding unrelated pre-existing work.

- `app/layout.tsx`, `app/icon.svg`, `app/market.css`, `components/{StoreShell,StoreContext,HomeStorefront,ProductImage,Feedback}.tsx` and `public/catalog/0.jpg` through `6.jpg`.
- `e2e/storefront.spec.ts`, desktop and mobile PNGs in `e2e/screenshots`, `verify-login.mjs` and root `verification/verify_services.py`.
- IAM web source `src/pages/LoginPage.jsx` and `src/index.css`. The existing npm build publishes index.html and hashed JS/CSS into iam-main and iam-web static resources.
- Root README, completion report, demonstration guide, video script and submission checklist. Controller delegation did not change.

ProductResponse has no creation date, gallery, ratings, discount or recommendation fields. Featured items follow catalogue order. New arrivals show IDs absent on the previous home visit in that browser. Images are illustrative local copies of the existing Unsplash links matched by product name or SKU. Categories are derived from SKU. There is no personalized recommendation service. The cart and wishlist use local storage. Production inventory, mail, OAuth providers, real settlement and cross-device synchronization remain outside this evidence.
