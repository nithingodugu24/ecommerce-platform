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
