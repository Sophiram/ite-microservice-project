// Run only from verification/verify_services.py against a fresh loopback store.
import { chromium } from "@playwright/test";
import { readFileSync, unlinkSync, existsSync } from "node:fs";
import assert from "node:assert/strict";

const { CHECK_WEB: base, CHECK_IAM: issuer } = process.env;
assert.ok([base, issuer].every(origin => /^http:\/\/127\.0\.0\.1:\d+$/.test(origin)));
const chrome = "C:/Program Files/Google/Chrome/Application/chrome.exe";
const browser = await chromium.launch(existsSync(chrome) ? { executablePath: chrome } : {});
const log = console.error;

async function call(page, path, body, allowed = [200]) {
  const res = await page.request.fetch(base + "/api/" + path, {
    ...(body ? { method: "POST", data: body } : {}), maxRedirects: 0, timeout: 30000,
  });
  if (!allowed.includes(res.status())) {
    log(body ? "POST" : "GET", "expected", allowed);
    throw new Error(path.split("/").slice(0, 2).join("/") + " HTTP " + res.status());
  }
  if (res.ok() && res.status() !== 204) return res.json();
}

async function login(name) {
  const page = await browser.newPage({ serviceWorkers: "block" });
  page.setDefaultTimeout(20000);
  await page.route("**/*", route => [base, issuer].includes(new URL(route.request().url()).origin)
    ? route.continue() : route.abort());
  page.on("response", response => {
    const url = new URL(response.url());
    if (response.request().isNavigationRequest() || url.pathname.includes("2fa")) {
      log(url.pathname, response.status());
    }
  });
  await call(page, "store/customers/me", null, [401]);
  await page.goto(base + "/api/auth/login?returnTo=/profile", { waitUntil: "domcontentloaded" });
  assert.equal(new URL(page.url()).origin, issuer);
  await page.locator("input[name=username]").fill(name);
  await page.locator("input[name=password]").fill(process.env["CHECK_" + name.toUpperCase()]);
  await page.locator("form button[type=submit]").first().click();
  const inbox = process.env.CHECK_MAIL + "/" + name + ".mail";
  const otp = page.locator('input[maxlength="6"]');
  await otp.waitFor();
  const message = readFileSync(inbox, "utf8");
  unlinkSync(inbox);
  await otp.fill(message);
  await page.locator("form button[type=submit]").first().click();
  const form = page.locator('form[action="/oauth2/authorize"]');
  await form.waitFor();
  for (const box of await form.locator('input[type=checkbox]:enabled').all()) await box.check();
  await form.locator('button[type=submit]').click();
  await page.waitForURL(url => url.origin === base);
  const error = new URL(page.url()).searchParams.get("authError");
  if (error) throw new Error("IAM " + error);
  const session = await call(page, "auth/session");
  assert.equal(session.authenticated, true);
  assert.equal(session.user.username, name);
  assert.match(session.user.sub, /^[0-9a-f-]{36}$/i);
  assert.ok(!("access_token" in session || "accessToken" in session));
  assert.deepEqual([...session.user.scopes].sort(), ["customer.read", "openid", "orders.read", "profile"]);
  const cookies = await page.context().cookies(base);
  assert.ok(cookies.some(c => c.name === "istad_sid" && c.httpOnly));
  assert.ok(!cookies.some(c => c.name === "istad_pkce"));
  log("IAM PKCE and authenticated session verified");
  const profile = { username: name, givenName: name, familyName: "Local", email: name + "@example.invalid", phoneNumber: name === "alpha" ? "012345678" : "012345679" };
  await call(page, "store/customers", profile, [201]);
  await call(page, "store/customers", profile, [409]);
  const me = await call(page, "store/customers/me");
  assert.ok(me.customerId);
  assert.equal((await call(page, "auth/session")).customer.customerId, me.customerId);
  return { page, me };
}

try {
  const { page, me } = await login("alpha");
  const products = await call(page, "store/products");
  const product = (products.content || products)[0];
  assert.ok(product?.id && product.availableQuantity >= 2);
  const businessId = product.businessId;
  const order = {
    businessId, price: 17, deliveryAddress: { street: "Test", postalCode: "12000", city: "Phnom Penh" },
    items: [{ productId: product.id, quantity: 2, price: 8.5, subTotal: 17 }],
  };
  await call(page, "store/orders", { ...order, price: 1 }, [400]);
  log("Customer, products and server price rejection verified");
  const { orderId } = await call(page, "store/orders", order, [201]);
  assert.ok(orderId);
  const path = "store/orders/" + orderId;
  const quote = await call(page, path);
  assert.equal(Number(quote.totalAmount), 17);
  assert.equal(quote.currency, "USD");
  await call(page, path + "/details");
  const other = await login("beta");
  assert.notEqual(me.customerId, other.me.customerId);
  await call(other.page, "store/orders", { ...order, customerId: me.customerId }, [403]);
  await call(other.page, path, null, [404]);
  await call(other.page, path + "/details", null, [404]);
  assert.equal((await call(other.page, "store/orders")).length, 0);
  assert.equal((await call(page, "store/orders"))[0].orderId, orderId);
  log("Gateway, price and ownership checks passed");
    assert.equal(quote.orderStatus, "PENDING");
    await call(page, "store/payments", {order_id:orderId,provider:"STRIPE"}, [503]);
    await page.goto(base + "/checkout/" + orderId);
    await page.getByRole("button",{name:/Stripe/}).first().click();
    await page.getByText(/Stripe sandbox is unavailable/i).waitFor();
    console.log(JSON.stringify([{orderId,customerId:me.customerId,businessId,totalAmount:17}]));
} catch (err) {
  // Avoid Playwright call logs that may contain a code, a cookie or a query string.
  const message = String(err.message).split("\n")[0];
  log(/^(IAM [\w_]+|[\w/]+ HTTP \d+)$/.test(message) ? message : err.name,
      err.stack.split("\n").find(line => line.includes("verify-login.mjs:"))?.split("verify-login.mjs:").pop());
  process.exitCode = 1;
} finally {
  await browser.close();
}
