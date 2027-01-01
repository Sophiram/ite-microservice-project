from types import SimpleNamespace
from unittest import TestCase
from unittest.mock import MagicMock, patch
from uuid import uuid4
from decimal import Decimal
from fastapi import HTTPException
from services.hosted_checkout import HostedCheckout, validate


class HostedChecks(TestCase):
    def setUp(self):
        self.order = str(uuid4())
        self.owner = uuid4()
        self.session = SimpleNamespace(id="cs_test_example", mode="payment",
            client_reference_id=self.order, amount_total=850, currency="usd",
            metadata={"customer_id":str(self.owner)}, livemode=False,
            status="complete", payment_status="paid", url=None)

    def test_scope(self):
        validate(self.session, self.order, 850, self.owner)
        for key, value in dict(id="cs_live_example", livemode=True, mode="subscription",
                client_reference_id="other", amount_total=5, currency="eur", metadata={}).items():
            with self.subTest(key=key), patch.object(self.session,key,value), self.assertRaises(HTTPException):
                validate(self.session,self.order,850,self.owner)

    @patch.dict("os.environ", STRIPE_STORE_SANDBOX="1")
    @patch("services.hosted_checkout.StripeService.get_client")
    def test_verified_return(self, client):
        db, shopper = MagicMock(), MagicMock()
        shopper.owner = self.owner
        shopper.order.return_value = SimpleNamespace(orderId=self.order,orderStatus="PENDING",totalAmount=Decimal("8.50"))
        db.scalars.return_value.all.return_value = [SimpleNamespace(id=uuid4(),status="PENDING",provider_reference=self.session.id, amount_minor=850)]
        api = client.return_value.v1.checkout.sessions
        api.retrieve.return_value = self.session
        service = HostedCheckout(db,shopper)
        self.assertEqual(service.open(self.order,True)["status"],"PAID")
        self.session.payment_status = "unpaid"
        self.assertEqual(service.open(self.order,True)["status"],"PAID")
        api.create.assert_not_called()

    @patch.dict("os.environ", STRIPE_STORE_SANDBOX="1", STRIPE_PUBLISHABLE_KEY="pk_test_fixture")
    @patch("services.hosted_checkout.StripeService.get_client")
    def test_storefront_modes(self, client):
        import stripe
        from routers.store_checkout import StoreRequest
        self.assertEqual(StoreRequest(order_id=self.order, provider="STRIPE").ui_mode, "elements")
        shopper = MagicMock()
        shopper.owner = self.owner
        shopper.order.return_value = SimpleNamespace(orderId=self.order,orderStatus="PENDING",totalAmount=Decimal("8.50"))
        api = client.return_value.v1.checkout.sessions
        for mode in ("elements","form","embedded_page","hosted_page"):
            with self.subTest(mode=mode):
                db = MagicMock()
                db.scalars.return_value.all.return_value = []
                hosted = mode == "hosted_page"
                session = dict(vars(self.session))
                session.update(ui_mode=mode,status="open",payment_status="unpaid",
                               client_secret=None if hosted else "fixture",
                               url="https://checkout.stripe.com/test" if hosted else None)
                api.create.return_value = stripe.checkout.Session.construct_from(session,None)
                result = HostedCheckout(db,shopper).open(self.order,ui_mode=mode)
                params = api.create.call_args.args[0]
                self.assertEqual(params["ui_mode"],mode)
                self.assertEqual("return_url" in params,not hosted)
                self.assertEqual("success_url" in params,hosted)
                self.assertEqual("client_secret" in result,not hosted)
                self.assertEqual(result["status"],"PENDING")
