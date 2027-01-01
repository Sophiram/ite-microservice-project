// Opt-in rendering check. Receive only scoped Stripe test details over stdin.
const {chromium} = require("@playwright/test");
const {randomUUID} = require("node:crypto");
const {spawn} = require("node:child_process");
const net = require("node:net");

async function check() {
  let raw = "";
  for await (const part of process.stdin) raw += part;
  const inputs=JSON.parse(raw);
  const listener=net.createServer();
  await new Promise(resolve=>listener.listen(0,"127.0.0.1",resolve));
  const port=listener.address().port;
  await new Promise(resolve=>listener.close(resolve));
  const base="http://127.0.0.1:"+port;
  const server=spawn(process.execPath,[require.resolve("next/dist/bin/next"),"start","-H","127.0.0.1","-p",String(port)],
    {stdio:"ignore",windowsHide:true,env:{...process.env,STRIPE_STORE_SANDBOX:"1"}});
  let browser;
  try {
    for(let i=0;i<40;i++){
      try {if((await fetch(base)).ok) break;} catch {}
      await new Promise(r=>setTimeout(r,500));
    }
    browser=await chromium.launch({channel:"chrome",headless:true});
    for(const {orderId,mode,result} of inputs){
      const page=await browser.newPage({viewport:{width:mode==="elements"?390:1200,height:960}});
      page.setDefaultTimeout(18000);
      const productId=randomUUID();
      const customer={customerId:randomUUID(),email:"customer@example.test",givenName:"Test",familyName:"Shopper"};
      const order={orderId,orderStatus:"PENDING",totalAmount:17,currency:"USD",
        items:[{productId,quantity:1,price:17,subTotal:17}]};
      await page.route(base+"/api/**",route=>{
        const req=route.request();
        const path=new URL(req.url()).pathname;
        const send=json=>route.fulfill({json});
        if(path==="/api/auth/session") return send({authenticated:true,user:{sub:randomUUID(),roles:[],name:"Shopper"},customer});
        if(path.endsWith("/details")) return send(order);
        if(path.endsWith("/products/"+productId)) return send({id:productId,name:"Test item"});
        if(path.endsWith("/payments/orders/"+orderId)) return send([]);
        if(path==="/api/store/payments" && req.method()==="POST" && req.postDataJSON().ui_mode===mode)
          return send(result);
        return route.fulfill({status:404,json:{}});
      });
      try {
        await page.goto(base+"/checkout/"+orderId);
        await page.getByRole("button",{name:/Stripe.*Elements/}).click();
        await page.locator("select").selectOption(mode);
        await page.getByRole("button",{name:mode==="hosted_page"?"Continue to Stripe":"Load payment methods"}).click();
        if(mode==="hosted_page") await page.waitForURL("https://checkout.stripe.com/**");
        else await page.waitForFunction(()=>[...document.querySelectorAll("iframe")].some(frame=>
          /^https:\/\/[^/]*\.stripe\.com\//.test(frame.src) && frame.clientHeight>45 && frame.clientWidth>160));
        console.log(mode,"visible Stripe frame or hosted redirect");
      } catch {
        console.log(mode,"render unverified",await page.locator("iframe").count(),"frames");
        process.exitCode=1;
      } finally {await page.close();}
    }
  } finally {
    await browser?.close();
    server.kill();
  }
}
check().catch(()=>{console.error("Rendering check failed");process.exitCode=1;});
