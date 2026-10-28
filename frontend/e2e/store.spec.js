import {test,expect} from '@playwright/test';
test.beforeEach(async({page})=>{
 await page.route('**/auth/refresh',route=>route.fulfill({status:401,contentType:'application/json',body:'{}'}));
});
test('connected catalog does not invent products when empty',async({page})=>{
 await page.route('**/products?*',route=>route.fulfill({contentType:'application/json',body:JSON.stringify({content:[],totalPages:0})}));
 await page.goto('/');await expect(page.getByText('Apple iPhone 15 Pro (128 GB)',{exact:true})).toHaveCount(0);
});
test('catalog failure remains visible',async({page})=>{
 await page.route('**/products?*',route=>route.fulfill({status:503,contentType:'application/json',body:'{"message":"Catalog temporarily unavailable"}'}));
 await page.goto('/');await expect(page.getByRole('alert')).toContainText('Catalog temporarily unavailable');
});
test('sign in dialog supports escape and restores focus',async({page})=>{
 await page.route('**/products?*',route=>route.fulfill({contentType:'application/json',body:'{"content":[],"totalPages":0}'}));
 await page.goto('/');const signIn=page.getByRole('button',{name:/sign in/i}).first();await signIn.click();
 await expect(page.getByRole('dialog',{name:'Auth'})).toBeVisible();await page.keyboard.press('Escape');await expect(page.getByRole('dialog')).toHaveCount(0);await expect(signIn).toBeFocused();
});

test('failed checkout preserves cart and retry uses the same key',async({page})=>{
 const product={productId:'P1',name:'Test headphones',price:12.34,category:'Electronics',description:'A real catalog item',active:true};
 let cart={items:[]};const attempts=[];
 await page.addInitScript(product=>localStorage.setItem('ecom_guest_cart',JSON.stringify([{...product,quantity:1}])),product);
 await page.route('**/products**',route=>route.fulfill({contentType:'application/json',body:JSON.stringify(new URL(route.request().url()).pathname==='/products/P1'?product:{content:[product],totalPages:1})}));
 await page.route('**/auth/login',route=>route.fulfill({contentType:'application/json',body:JSON.stringify({userId:'buyer',email:'buyer@example.test',accessToken:'test-token',role:'USER',status:'ACTIVE'})}));
 await page.route('**/cart**',route=>{if(route.request().method()==='PUT')cart={items:[{productId:'P1',price:12.34,quantity:1}]};if(route.request().method()==='DELETE')cart={items:[]};return route.fulfill({contentType:'application/json',body:JSON.stringify(cart)});});
 await page.route('**/orders',route=>{if(route.request().method()==='POST'){attempts.push(route.request().postDataJSON());return route.fulfill({status:503,contentType:'application/json',body:'{"message":"Order service unavailable"}'});}return route.fulfill({contentType:'application/json',body:'[]'});});
 await page.goto('/');await page.getByRole('button',{name:/sign in/i}).first().click();
 const auth=page.getByRole('dialog',{name:'Auth'});await auth.locator('input[type=email]').fill('buyer@example.test');await auth.locator('input[type=password]').fill('password123');await auth.getByRole('button',{name:'Sign In',exact:true}).click();await expect(auth).toHaveCount(0);
 await page.getByRole('button',{name:'Open cart'}).click();await page.getByRole('button',{name:'Proceed to Checkout'}).click();
 const checkout=page.getByRole('dialog',{name:'Checkout'});await checkout.getByRole('button',{name:'Confirm & Place Order'}).click();await expect(checkout.getByRole('alert')).toContainText('Order service unavailable');
 await checkout.getByRole('button',{name:'Confirm & Place Order'}).click();await expect.poll(()=>attempts.length).toBe(2);expect(attempts[0].idempotencyKey).toBe(attempts[1].idempotencyKey);expect(cart.items).toHaveLength(1);await expect(page.getByRole('dialog',{name:'Payment'})).toHaveCount(0);
});
