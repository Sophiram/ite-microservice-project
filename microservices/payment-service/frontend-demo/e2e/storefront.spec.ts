import { expect, test, type Page, type Route } from "@playwright/test";
import fs from "node:fs";
import path from "node:path";

const products = [
  {
    id: "00000000-0000-4000-8000-000000000001",
    businessId: "e2e-vendor",
    sku: "DESK-001",
    name: "Desk Lamp",
    description: "A warm, adjustable desk lamp for a focused workspace.",
    unitPrice: 12.5,
    currency: "USD",
    availableQuantity: 8,
    status: "ACTIVE",
  },
  {
    id: "00000000-0000-4000-8000-000000000002",
    businessId: "e2e-vendor",
    sku: "PAPER-001",
    name: "Linen Notebook",
    description: "A durable notebook with smooth, responsibly sourced paper.",
    unitPrice: 8,
    currency: "USD",
    availableQuantity: 0,
    status: "ACTIVE",
  },
];

const customer = {
  customerId: "00000000-0000-4000-8000-000000000003",
  username: "e2e-customer",
  givenName: "Test",
  familyName: "Customer",
  email: "customer@example.test",
  phoneNumber: "+85512345678",
  status: "ACTIVE",
  segment: "STANDARD",
};

const user = {
  sub: "00000000-0000-4000-8000-000000000004",
  username: "e2e-customer",
  email: customer.email,
  name: "Test Customer",
  roles: ["USER"],
  scopes: ["openid", "profile"],
};

const testPng = Buffer.from(
  "iVBORw0KGgoAAAANSUhEUgAAAAEAAAABCAQAAAC1HAwCAAAAC0lEQVR42mP8/x8AAwMCAO+j8ioAAAAASUVORK5CYII=",
  "base64",
);

async function installApiFixtures(page: Page) {
  const paymentProviderRequests: string[] = [];
  let order: {
    orderId: string;
    totalAmount: number;
    currency: string;
    orderStatus: string;
    trackingId: string;
    customerId: string;
    businessId: string;
    deliveryAddress: { street: string; postalCode: string; city: string };
    items: { productId: string; quantity: number; price: number; subTotal: number }[];
  } | null = null;

  await page.route("**/api/auth/session", (route) =>
    route.fulfill({ json: { authenticated: true, user, customer } }),
  );
  page.on("request", (request) => {
    const hostname = new URL(request.url()).hostname;
    if (hostname.endsWith(".stripe.com") || hostname === "api-bakong.nbc.gov.kh") {
      paymentProviderRequests.push(request.url());
    }
  });

  await page.route("**/api/store/**", async (route: Route) => {
    const request = route.request();
    const url = new URL(request.url());
    const endpoint = url.pathname.replace(/^\/api\/store/, "");
    const method = request.method();
    const send = (body: unknown, status = 200) => route.fulfill({ status, json: body });

    if (endpoint === "/products" && method === "GET") {
      return send(products);
    }
    if (endpoint === `/products/${products[0].id}` && method === "GET") {
      return send(products[0]);
    }
    if (endpoint === "/orders" && method === "POST") {
      const payload = request.postDataJSON() as {
        items: { productId: string; quantity: number }[];
        deliveryAddress: { street: string; postalCode: string; city: string };
      };
      const items = payload.items.map(({ productId, quantity }) => {
        const product = products.find((candidate) => candidate.id === productId);
        if (!product || quantity > product.availableQuantity) {
          throw new Error("Invalid test order fixture.");
        }
        return {
          productId,
          quantity,
          price: product.unitPrice,
          subTotal: product.unitPrice * quantity,
        };
      });
      order = {
        orderId: "00000000-0000-4000-8000-000000000005",
        totalAmount: items.reduce((total, item) => total + item.subTotal, 0),
        currency: "USD",
        orderStatus: "PENDING",
        trackingId: "e2e-tracking-001",
        customerId: customer.customerId,
        businessId: "e2e-vendor",
        deliveryAddress: payload.deliveryAddress,
        items,
      };
      return send(order, 201);
    }
    if (endpoint === "/orders" && method === "GET") {
      return send(order ? [order] : []);
    }
    if (endpoint === `/orders/${order?.orderId}/details` && method === "GET") {
      return order ? send(order) : send({ detail: "Not found" }, 404);
    }
    if (endpoint === `/orders/${order?.orderId}` && method === "GET") {
      return order ? send(order) : send({ detail: "Not found" }, 404);
    }
    if (
      [
        "/iam/me/user-sessions",
        "/iam/me/login-history",
        "/iam/me/connected-apps",
      ].includes(endpoint) &&
      method === "GET"
    ) {
      return send([]);
    }
    if (endpoint === `/payments/orders/${order?.orderId}` && method === "GET") {
      return send([]);
    }
    return send({ detail: `Unhandled test API route: ${method} ${endpoint}` }, 501);
  });
  return paymentProviderRequests;
}

async function createTestOrder(page: Page) {
  await page.goto("/");
  await page.getByRole("link", { name: "Desk Lamp" }).first().click();
  await expect(page.getByRole("heading", { name: "Desk Lamp" })).toBeVisible();
  await page.getByLabel("Quantity").fill("2");
  await page.getByRole("button", { name: "Add to cart" }).click();
  await page.goto("/cart");
  await expect(page.getByRole("heading", { name: "Shopping Cart" })).toBeVisible();
  await expect(page.getByText("USD 25.00").first()).toBeVisible();
  await page.getByRole("button", { name: "Place Order & Proceed to Checkout" }).click();
  await expect(page).toHaveURL(/\/checkout\/00000000-0000-4000-8000-000000000005$/);

}

test("desktop home, product details, wishlist and live-style catalogue fixture", async ({ page }) => {
  const paymentProviderRequests = await installApiFixtures(page);
  await page.goto("/");
  await expect(page.getByRole("heading", { name: /Make room for/ })).toBeVisible();
  await expect(page.getByRole("heading", { name: "Featured products" })).toBeVisible();
  await expect(page.getByText("8 available")).toBeVisible();
  await expect(page.getByText("Currently unavailable")).toBeVisible();

  const screenshotPath = path.join(process.cwd(), "e2e", "screenshots");
  fs.mkdirSync(screenshotPath, { recursive: true });
  await expect(page.locator(".sf-product-media img.is-loaded")).toHaveCount(2);
  await page.screenshot({ animations: "disabled", path: path.join(screenshotPath, "storefront-desktop.png"), fullPage: true });

  await page.getByRole("link", { name: "Desk Lamp" }).first().click();
  await expect(page.getByRole("heading", { name: "Desk Lamp" })).toBeVisible();
  await page.getByRole("button", { name: "♡ Save" }).click();
  await expect(page.getByRole("button", { name: "♥ Saved" })).toBeVisible();
  expect(paymentProviderRequests).toEqual([]);
});

test("mobile navigation and layout", async ({ page }) => {
  const paymentProviderRequests = await installApiFixtures(page);
  await page.setViewportSize({ width: 390, height: 844 });
  await page.goto("/");
  await expect(page.getByRole("heading", { name: /Make room for/ })).toBeVisible();
  await page.getByRole("button", { name: "Open menu" }).click();
  await expect(page.getByRole("navigation", { name: "Main navigation" }).getByRole("link", { name: "Products" })).toBeVisible();

  const screenshotPath = path.join(process.cwd(), "e2e", "screenshots");
  fs.mkdirSync(screenshotPath, { recursive: true });
  await expect(page.locator(".sf-product-media img.is-loaded")).toHaveCount(2);
  await page.screenshot({ animations: "disabled", path: path.join(screenshotPath, "storefront-mobile.png"), fullPage: true });
  const sizes = await page.evaluate(() => ({
    document: document.documentElement.scrollWidth,
    viewport: document.documentElement.clientWidth,
  }));
  expect(sizes.document).toBeLessThanOrEqual(sizes.viewport);
  expect(paymentProviderRequests).toEqual([]);
});

test("search, categories, account, order history and offline payment guide render", async ({ page }) => {
  const paymentProviderRequests = await installApiFixtures(page);

  await page.goto("/search?q=DESK-001");
  await expect(page.getByText(/1 result\(s\) for "DESK-001"/)).toBeVisible();
  await expect(page.getByRole("link", { name: "Desk Lamp" }).first()).toBeVisible();

  await page.goto("/categories?category=DESK");
  await expect(page.getByRole("heading", { name: "Categories" })).toBeVisible();
  await expect(page.getByRole("button", { name: "DESK (1)" })).toBeVisible();

  await createTestOrder(page);
  await page.goto("/orders");
  await expect(page.getByText("PENDING")).toBeVisible();
  await page.getByRole("link", { name: "Details" }).click();
  await expect(page.getByRole("heading", { name: "Order Details" })).toBeVisible();
  await expect(page.getByText("Order total")).toBeVisible();

  await page.goto("/profile");
  await expect(page.getByRole("heading", { name: "Sign-in details" })).toBeVisible();
  await expect(page.locator(".sf-main").getByText(customer.username)).toBeVisible();

  await page.goto("/settings");
  await expect(page.getByRole("heading", { name: "Account Settings" })).toBeVisible();
  await expect(page.getByText("No stored sessions found.")).toBeVisible();

  await page.goto("/classroom");
  await expect(page.getByRole("tab", { name: /Custom elements/ })).toBeVisible();
  await expect(page.getByText(/These are explanatory previews—not Stripe-rendered UI/)).toBeVisible();
  await expect(page.getByText("Illustration · not a provider component")).toBeVisible();
  expect(paymentProviderRequests).toEqual([]);
});

test("checkout stays unavailable without provider settings", async ({page}) => {
  const requests = await installApiFixtures(page);
  await createTestOrder(page);
  await expect(page.getByText("Bakong KHQR",{exact:true})).toBeVisible();
  await expect(page.getByText("Stripe",{exact:true})).toBeVisible();
  await expect(page.getByRole("heading",{name:"Order summary"})).toBeVisible();
  await page.getByRole("button",{name:/Stripe/}).first().click();
  await expect(page.getByRole("status").filter({hasText:"Stripe sandbox is unavailable"})).toBeVisible();
  await page.getByRole("link",{name:/View order/i}).click();
  await expect(page.getByText("PENDING",{exact:true}).first()).toBeVisible();
  expect(requests).toEqual([]);
});

test("account menu and catalogue controls work on narrow screens", async ({page}) => {
  const external = await installApiFixtures(page);
  await page.setViewportSize({width: 360, height: 800});
  await page.goto("/products");
  await page.locator(".shop-account summary").click();
  await page.locator(".shop-account").getByRole("link", {name:"My profile"}).click();
  await expect(page.getByRole("heading", {name:"Sign-in details"})).toBeVisible();
  for (const route of ["/", "/products", "/wishlist", "/cart", "/orders", "/settings"]) {
    await page.goto(route);
    await expect(page.locator(".sf-main")).toBeVisible();
    await expect(page.locator(".shop-loading")).toHaveCount(0);
    expect(await page.evaluate(() => document.documentElement.scrollWidth), route).toBeLessThanOrEqual(360);
  }
  expect(external).toEqual([]);
});

test("a confirmed Stripe receipt blocks a second payment after reload",async ({page})=>{
  const requests=await installApiFixtures(page);
  await createTestOrder(page);
  const id=page.url().split("/").pop();
  await page.route("**/api/store/payments/orders/*",route=>route.fulfill({json:[
    {order_id:id,provider:"STRIPE",status:"PAID",amount_minor:2500,currency:"USD"}
  ]}));
  await page.reload();
  await expect(page.getByText("Stripe Sandbox - PAID")).toBeVisible();
  await expect(page.getByText("PENDING",{exact:true})).toBeVisible();
  await expect(page.getByText(/Do not pay again/)).toBeVisible();
  await expect(page.getByRole("heading",{name:"Choose how to pay"})).toHaveCount(0);
  expect(requests).toEqual([]);
});
