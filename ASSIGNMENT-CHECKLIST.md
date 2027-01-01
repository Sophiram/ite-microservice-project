# VIII. Assignment – Payment Gateway Integration · បញ្ជីផ្ទៀងផ្ទាត់

**Sorn Sopiram · istad-ite-project** · ផ្អែកលើ PDF ទំព័រ ១–៤ និង source នៅពេលពិនិត្យ។ Implementation ៨០ ពិន្ទុ និង Video ២០ ពិន្ទុ។ មិនទាន់មានភស្តុតាងគ្រប់គ្រាន់សម្រាប់ ១០០%។

## របៀបអានភស្តុតាង

- **Implemented and verified** បានពិនិត្យត្រឹមវិសាលភាពជួរនោះ តាមឯកសារ ឬតេស្តដែលបានបញ្ចប់។
- **Implemented but unverified** មាន code តែខ្វះលទ្ធផលបញ្ជាក់ក្នុងបរិស្ថានដែលត្រូវការ។
- **Partially implemented** នៅសល់ផ្នែកខ្លះ។
- **Missing** មិនរកឃើញការអនុវត្ត ឬភស្តុតាងដែលជួរនោះស្នើនៅក្នុងឯកសារដែលពិនិត្យ។

**លទ្ធផលដែលរត់ផ្ទាល់** នៅចុង [ស្គ្រីប](DEMO-VIDEO-KH.md) មាន commands A និង B។ A ជាប់ 18/18 (0.641s)។ B ជាប់ 8/8 (0.919s) ក្រោយរត់ឡើងវិញក្រៅ sandbox ដែលជាប់ socketpair។ សរុប 26/26 តេស្តជ្រើសរើស។ test_all_endpoints ជា test មួយមាន ១០ subcases។ មិនបូក ១០ ម្ដងទៀតទេ។ SQLite ក្នុង memory, test doubles និង signed fixtures មានដែនកំណត់ខុសពី provider។ គ្មានប្រតិបត្តិការប្រាក់។

**ភស្តុតាងចាស់ R** [ASSIGNMENT-COMPLETION-REPORT.md](ASSIGNMENT-COMPLETION-REPORT.md) រាយការណ៍ Java 106, Python 49 និង browser 6 ក្នុងការរត់មុន។ របាយការណ៍មានច្រើនជំនាន់។ កុំបូកចំនួននេះទៅ ២៦ ឬយកជាលទ្ធផលនៃ commit បច្ចុប្បន្ន។ [verification/verify_services.py](verification/verify_services.py) ជាវិធីពិនិត្យបន្ថែម មិនបានរត់ជាថ្មី។ ផ្លូវខ្លីខាងក្រោមគិតពី microservices/payment-service លើកលែង Java និងឯកសារ root។


## ទំព័រ ១ · General Requirements

| លក្ខខណ្ឌ | Status | ភស្តុតាង និងអ្វីនៅសល់ |
|---|---|---|
| FastAPI មួយ និង clients ដាច់គ្នា | Implemented and verified | main.py, services/bakong.py, services/stripe_service.py និងក្រុម A/B |
| Pydantic គ្រប់ request/response និង status/error | Partially implemented | schemas/payment.py, StoreRequest និង history មាន models។ start និង verify មួយចំនួនប្រើ dict។ QR ឆ្លើយ PNG និង webhook ប្រើ raw bytes |
| រក្សាទុក payment ទាំងអស់ក្នុង PostgreSQL | Implemented but unverified | models/payment.py មាន order_id, amount_minor, currency, provider, status, provider_reference។ B ប្រើ SQLite។ Bakong កត់ MD5 ជា reference។ ត្រូវផ្ទៀងផ្ទាត់ transaction reference ចុងក្រោយ |
| គន្លឹះតែក្នុង server environment និង Git ស្អាត | Partially implemented | .env.example គ្មានតម្លៃ provider ពិត។ clients អាន environment។ មិនបាន audit Git history ឬ traffic ទាំងអស់ |
| README setup និង example requests, .env.example, Docker Compose | Implemented and verified | ឯកសារទាំងបីនៅក្នុង payment-service។ Compose មាន PostgreSQL តែមួយ។ មិនបានបើក stack ថ្មី |
| ភស្តុតាង GitHub submission | Missing | ឯកសារក្នុង workspace មិនបញ្ជាក់ remote commit។ មិនបាន push |

## ទំព័រ ១ និង ៣ · Part 1 Bakong ២៥ ពិន្ទុ

| លក្ខខណ្ឌ | Status | ភស្តុតាង និងអ្វីនៅសល់ |
|---|---|---|
| TLV និងរៀប KHQR ដោយគ្មាន KHQR SDK | Implemented and verified | khqr/tlv.py, khqr/generate.py និង A test_khqr |
| សរសេរ CRC-16 និង MD5 ដោយខ្លួនឯង | Partially implemented | crc_hqx និង hashlib.md5 អនុវត្តការគណនា។ នៅខ្វះ implementation ផ្ទាល់ |
| Dynamic QR និង PNG ក្នុង local test | Implemented and verified | generate_payload, BakongCheckout.open មាន account, currency, amount, bill និង expiry។ B ពិនិត្យ PENDING, MD5, PNG និង expiry |
| ភស្តុតាង scan និងបង់ប្រាក់តិចតួចតាម bank app | Missing | គ្មាន receipt ពីធនាគារដែលបានផ្ទៀងផ្ទាត់ក្នុងការពិនិត្យនេះ |
| A1–A10 POST តាម httpx ក្នុង offline test | Implemented and verified | B test_all_endpoints ប្រើ MockTransport និងពិនិត្យ /v1/… ទាំង ១០។ តារាង A នៅ PROJECT-EXPLANATION-KH.md រៀបតាម PDF |
| Async HTTP, Bearer, timeout, 401 និង retry ម្ដង | Implemented and verified | BakongService.post កំណត់ 30s និង retry_on_401=False។ B test_automatic_token_renewal |
| MD5 និងអ្នកទទួល, amount, currency ក្នុងតេស្ត | Implemented and verified | B verify ជាមួយ AsyncMock។ A test_payment_verifier មានត្រូវ និងខុសទាំងបី |
| ១០០ ក្នុងមួយថ្ងៃ ចន្លោះពេល និង batch ដល់ ៥០ | Partially implemented | RequestLimiter រាប់ក្នុង instance។ verify បង្កើត BakongService ថ្មី។ UI 4s។ list មាន ប៉ុន្តែខ្វះ batch ស្វ័យប្រវត្តិ និង quota រួម |
| ចម្លើយពិតរបស់ provider ទាំង ១០ | Implemented but unverified | មិនមានការហៅ NBC ក្នុងការពិនិត្យនេះ |

## ទំព័រ ២ និង ៤ · Part 2 Stripe ២៥ ពិន្ទុ

| លក្ខខណ្ឌ | Status | ភស្តុតាង និងអ្វីនៅសល់ |
|---|---|---|
| B · បង្កើត parameters សម្រាប់ modes ទាំង ៤ | Implemented and verified | A test_storefront_modes និង test_stripe_params ពិនិត្យ redirect និង return_url តាម mode |
| API version 2026-03-25.dahlia ឬក្រោយ | Implemented but unverified | មិនមានភស្តុតាងពី request របស់ provider អំពី effective version |
| hosted_page ជាគំរូក្នុងថ្នាក់ | Implemented but unverified | session.url និង redirect។ ខ្វះការតាមដាន hosted page ផ្ទាល់ក្នុងការត្រួតពិនិត្យនេះ |
| embedded_page | Implemented but unverified | StripeModes.tsx មាន EmbeddedCheckout។ ត្រូវបញ្ជាក់ rendering ពី Stripe |
| form | Implemented but unverified | CheckoutFormProvider និង CheckoutForm។ ខ្វះភស្តុតាងពេល submit ផ្ទាល់ |
| elements | Implemented but unverified | CheckoutElementsProvider និង PaymentElement។ ក្រុម A បញ្ជាក់ default mode។ ទម្រង់ពិតនៅមិនទាន់បញ្ជាក់ |
| Custom page និងសង្ខេប Order ជាមួយជម្រើសពីរ | Implemented but unverified | StripeCheckout.tsx មាន provider selector។ ជម្រើសអាស្រ័យលើ configuration និង Order។ មិនទាន់បញ្ជាក់ទាំងពីរក្នុងជុំតែមួយ |
| QR, amount, countdown, refresh PAID, regenerate | Implemented but unverified | StripeCheckout.tsx មាន verifyBakong, tick និង Generate New Bakong QR។ B គ្រប backend expiry ប៉ុណ្ណោះសម្រាប់ករណីផុតពេល |
| Webhook signature ក្នុង local tests | Implemented and verified | B test_stripe_webhook ជាប់ valid, invalid, missing និង reject live។ routers/stripe_api.py និង verify_webhook |
| Stripe ផ្ញើ Webhook ពិត ហើយកត់ PAID | Implemented but unverified | services/receipts.py ពិនិត្យ reference, amount, mode និង paid។ ត្រូវមាន provider delivery និង DB ដូចគ្នា |
| កាត success, decline និង authentication-required | Partially implemented | A test_verified_return ប្រើ client ជំនួស។ ខ្វះភស្តុតាងកាតទាំងបីពី Sandbox រួមទាំង 3DS |
| README ប្រៀបធៀប modes | Implemented and verified | README.md របស់ Payment Service មានតារាងទីតាំងបង់ កម្រិតរចនា និងករណីប្រើ |

## ទំព័រ ២ និង ៤ · Part 3 E-commerce ៣០ ពិន្ទុ

| លក្ខខណ្ឌ | Status | ភស្តុតាង និងអ្វីនៅសល់ |
|---|---|---|
| ប្រើ IAM, Product, Customer, Order ដែលមានស្រាប់ | Implemented and verified | Java controllers, Next callback, services/store_client.py និង R។ មើលតារាង file ក្នុង PROJECT-EXPLANATION-KH.md |
| D1 Login និង access token ពី IAM បច្ចុប្បន្ន | Implemented but unverified | frontend-demo/app/api/auth/callback/route.ts និង Shopper ពិនិត្យ JWT។ R មាន local IAM។ មិនបាន Login ជាថ្មី។ verify_aud=False |
| D2 Product list, price, detail, cart | Implemented but unverified | frontend-demo/app/products និង cart។ R មាន browser fixtures និងរូបថត។ មិនបានសាក catalog ដែលកំពុងរត់ |
| Profile និង ownership | Implemented but unverified | CustomerController.getCurrentCustomer និង Shopper.order។ R មានការបដិសេធឆ្លងគណនី។ មិនបានសាកជាមួយ IAM បច្ចុប្បន្ន |
| D3 បង្កើត Order និងរក្សាតម្លៃ | Implemented but unverified | OrderController.initiateOrder និង ValidateOrderPriceUseCase.execute។ R មានការបដិសេធតម្លៃក្លែង។ មិនបានសាក DB ពិតជាថ្មី |
| ប្រើតម្លៃពី server ក្នុង local test | Implemented and verified | A test_no_amount_from_request និង B _FakeShopper ផ្ដល់ USD 17.00 → 1700។ client មិនកំណត់ amount |
| D4 ទំព័របង់ និង order summary | Implemented but unverified | StripeCheckout.tsx។ ខ្វះការបង្ហាញផ្ទាល់គ្រប់ provider |
| D5 និង C1 POST /api/payments | Partially implemented | B សាក BAKONG តាម HTTP។ A សាក Stripe នៅ HostedCheckout ដោយជំនួស client។ ខ្វះការបង់ពេញលេញ |
| C2 GET /api/payments/{id} ក្នុង local test | Implemented and verified | B test_bakong_expired_session_transitions_to_expired ពិនិត្យ EXPIRED |
| C3 GET /api/payments/{id}/qr ក្នុង local test | Implemented and verified | B ពិនិត្យ image/png និង 409 ពេលផុត |
| C4 POST /api/payments/webhooks/stripe | Implemented but unverified | stripe_webhook_alias បញ្ជូនទៅ webhook។ B សាក router ដើម។ មិនទាន់បញ្ជាក់ alias តាម HTTP ដោយផ្ទាល់ |
| D6 ផ្ទៀងផ្ទាត់លទ្ធផល និង PENDING → PAID, FAILED, EXPIRED | Partially implemented | មាន transition និង receive។ B ពិនិត្យ Bakong ជោគជ័យ និង expiry។ ខ្វះការតាមដាន FAILED ពី provider ដល់ UI |
| D7 Order PAID និង Order History | Implemented but unverified | receipts.send_one → PaymentCompletedListener.receive → PayOrderUseCase.confirm → /orders។ B ប្រើ fake producer។ ត្រូវផ្ទៀងផ្ទាត់ពីរជុំជាមួយ DB |
| បរាជ័យ បោះបង់ ផុតពេល សាកវិញ និងទប់ការបង់ពីរដង | Partially implemented | A សួរ session ស្ទួន។ B QR ផុត។ មាន active_checkout, outbox និង PAID guard។ ខ្វះការផ្ទៀងផ្ទាត់ cancellation និងការបង់ដំណាលគ្នាឆ្លង provider |

## ទំព័រ ៣ · Video Explanation & Demonstration ២០ ពិន្ទុ

| លក្ខខណ្ឌ | Status | ភស្តុតាង និងអ្វីនៅសល់ |
|---|---|---|
| វីដេអូតែមួយចប់ពីដើមដល់ចប់ | Missing | មានស្គ្រីប DEMO-VIDEO-KH.md។ មិនមានវីដេអូចុងក្រោយសម្រាប់វាយតម្លៃ |
| Architecture → KHQR → ១០ APIs និង httpx | Partially implemented | ស្គ្រីប ១–៤ និងតារាង A រួច។ ត្រូវថតការពន្យល់ |
| បង្ហាញ modes ថ្មីទាំងបី និង custom page | Partially implemented | ស្គ្រីប ៥។ ការបង្ហាញ source ឬ dropdown មិនគ្រប់សម្រាប់វាយតម្លៃ rendering |
| Login → Paid Order ពីរជុំ Bakong និង Stripe | Partially implemented | ស្គ្រីប ៦–៧។ តេស្តដាច់ដោយឡែកមិនបញ្ជាក់លំហូរពេញលេញទាំងពីរ |
| បង្ហាញ decline, expired QR, invalid token 401 | Partially implemented | ស្គ្រីប ៨ និងកាត C។ QR ផុតជាប់។ នៅខ្វះវីដេអូ និងលទ្ធផល decline ពិត |
| ភស្តុតាងសំឡេង រូបភាព និង format ISTAD | Missing | ពិនិត្យក្រោយ export។ ឆ្វេង ISTAD 10% (−1681,958)។ ស្ដាំ MTPC 22% (1030,958) និង CBRD 11% (1673,958) |
| ភស្តុតាងប្រគល់ទាន់ពេល | Missing | PDF កំណត់ 31 December 2026 ម៉ោង 11:59 PM។ យឺតកាត់ 25%។ មិនបានពិនិត្យ submission |

## ភស្តុតាងខាងក្រៅសម្រាប់គ្រូ ឬអ្នកទទួលខុសត្រូវ

- Bakong ត្រូវមានភស្តុតាងពីធនាគារដែលលាក់ព័ត៌មានឯកជន និងលទ្ធផលផ្គូផ្គង Order ដូចគ្នា។
- Stripe ត្រូវមាន effective version, ការបង្ហាញ modes, លទ្ធផលកាតបីករណី និង Webhook delivery ដែលភ្ជាប់ទៅ Payment និង Order ដូចគ្នា។
- ត្រូវពិនិត្យ remote repository និងវីដេអូចុងក្រោយ។ បណ្ណាល័យដែល PDF ប្រើពាក្យ Recommended ជាជម្រើសណែនាំ។
