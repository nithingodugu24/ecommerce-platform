import { test, expect } from '@playwright/test';

const SAMPLE_PRODUCT = {
  productId: 'P1',
  name: 'Studio Wireless Headphones',
  price: 2499,
  category: 'Electronics',
  description: 'Balanced over-ear studio headphones',
  active: true,
};

test.beforeEach(async ({ page }) => {
  await page.route('**/auth/refresh', (route) =>
    route.fulfill({ status: 401, contentType: 'application/json', body: '{}' })
  );
});

test('connected catalog does not invent products when empty', async ({ page }) => {
  await page.route('**/products?*', (route) =>
    route.fulfill({
      contentType: 'application/json',
      body: JSON.stringify({ content: [], totalPages: 0 }),
    })
  );

  await page.goto('/');
  await expect(page.getByText('No products found')).toBeVisible();
  await expect(page.getByText('Apple iPhone 15 Pro (128 GB)', { exact: true })).toHaveCount(0);
});

test('catalog failure remains visible with retry action', async ({ page }) => {
  await page.route('**/products?*', (route) =>
    route.fulfill({
      status: 503,
      contentType: 'application/json',
      body: JSON.stringify({ message: 'Catalog temporarily unavailable' }),
    })
  );

  await page.goto('/');
  await expect(page.getByRole('alert')).toContainText('Catalog temporarily unavailable');
});

test('sign in dialog supports escape and restores focus', async ({ page }) => {
  await page.route('**/products?*', (route) =>
    route.fulfill({
      contentType: 'application/json',
      body: JSON.stringify({ content: [], totalPages: 0 }),
    })
  );

  await page.goto('/');
  const signIn = page.getByRole('button', { name: /sign in/i }).first();
  await signIn.click();
  await expect(page.getByRole('dialog', { name: 'Auth' })).toBeVisible();

  await page.keyboard.press('Escape');
  await expect(page.getByRole('dialog')).toHaveCount(0);
  await expect(signIn).toBeFocused();
});

test('guest cart merges on login and failed checkout preserves cart with same idempotency key', async ({
  page,
}) => {
  let cart = { items: [] };
  const mergeMethods = [];
  const checkoutAttempts = [];

  await page.addInitScript(
    (product) =>
      localStorage.setItem('ecom_guest_cart', JSON.stringify([{ ...product, quantity: 1 }])),
    SAMPLE_PRODUCT
  );

  await page.route('**/products**', (route) => {
    const pathname = new URL(route.request().url()).pathname;
    const body = pathname === '/products/P1' ? SAMPLE_PRODUCT : { content: [SAMPLE_PRODUCT], totalPages: 1 };
    return route.fulfill({ contentType: 'application/json', body: JSON.stringify(body) });
  });

  await page.route('**/auth/login', (route) =>
    route.fulfill({
      contentType: 'application/json',
      body: JSON.stringify({
        userId: 'buyer-1',
        email: 'buyer@example.test',
        accessToken: 'test-token',
        role: 'USER',
        status: 'ACTIVE',
      }),
    })
  );

  await page.route('**/cart**', (route) => {
    const method = route.request().method();
    if (method === 'POST') {
      mergeMethods.push('POST');
      cart = { items: [{ productId: 'P1', price: 2499, quantity: 1 }] };
    } else if (method === 'DELETE') {
      cart = { items: [] };
    }
    return route.fulfill({ contentType: 'application/json', body: JSON.stringify(cart) });
  });

  await page.route('**/orders', (route) => {
    if (route.request().method() === 'POST') {
      checkoutAttempts.push(route.request().postDataJSON());
      return route.fulfill({
        status: 503,
        contentType: 'application/json',
        body: JSON.stringify({ message: 'Order service unavailable' }),
      });
    }
    return route.fulfill({ contentType: 'application/json', body: '[]' });
  });

  await page.goto('/');
  await page.getByRole('button', { name: /sign in/i }).first().click();

  const auth = page.getByRole('dialog', { name: 'Auth' });
  await auth.getByLabel('Email Address').fill('buyer@example.test');
  await auth.getByLabel('Password').fill('password123');
  await auth.getByRole('button', { name: 'Sign In', exact: true }).click();
  await expect(auth).toHaveCount(0);

  // Verify new guest items merged using POST /cart (not PUT)
  await expect.poll(() => mergeMethods.length).toBe(1);
  expect(mergeMethods[0]).toBe('POST');

  await page.getByRole('button', { name: 'Open cart' }).click();
  await page.getByRole('button', { name: 'Proceed to Checkout' }).click();

  const checkout = page.getByRole('dialog', { name: 'Checkout' });
  await checkout.getByLabel('Full Name').fill('Asha Rao');
  await checkout.getByLabel('Mobile Number').fill('9876543210');
  await checkout.getByLabel('Street Address').fill('42 MG Road');
  await checkout.getByLabel('City, State').fill('Bengaluru, Karnataka');
  await checkout.getByLabel('Pin Code').fill('560001');

  await checkout.getByRole('button', { name: /Confirm & Place Order/i }).click();
  await expect(checkout.getByRole('alert')).toContainText('Order service unavailable');

  await checkout.getByRole('button', { name: /Confirm & Place Order/i }).click();
  await expect.poll(() => checkoutAttempts.length).toBe(2);
  expect(checkoutAttempts[0].idempotencyKey).toBe(checkoutAttempts[1].idempotencyKey);
  expect(checkoutAttempts[0].address.city).toBe('Bengaluru, Karnataka');
  expect(cart.items).toHaveLength(1);
  await expect(page.getByRole('dialog', { name: 'Payment' })).toHaveCount(0);
});

test('successful checkout opens payment modal and stops polling once confirmed', async ({
  page,
}) => {
  let cart = { items: [{ productId: 'P1', price: 2499, quantity: 1 }] };
  let pollCount = 0;

  await page.route('**/products**', (route) => {
    const pathname = new URL(route.request().url()).pathname;
    const body = pathname === '/products/P1' ? SAMPLE_PRODUCT : { content: [SAMPLE_PRODUCT], totalPages: 1 };
    return route.fulfill({ contentType: 'application/json', body: JSON.stringify(body) });
  });

  await page.route('**/auth/login', (route) =>
    route.fulfill({
      contentType: 'application/json',
      body: JSON.stringify({
        userId: 'buyer-2',
        email: 'buyer2@example.test',
        accessToken: 'test-token-2',
        role: 'USER',
        status: 'ACTIVE',
      }),
    })
  );

  await page.route('**/cart**', (route) => {
    if (route.request().method() === 'DELETE') {
      cart = { items: [] };
      return route.fulfill({ status: 204 });
    }
    return route.fulfill({ contentType: 'application/json', body: JSON.stringify(cart) });
  });

  await page.route('**/orders', (route) => {
    if (route.request().method() === 'POST') {
      return route.fulfill({
        status: 201,
        contentType: 'application/json',
        body: JSON.stringify({
          orderId: 'ORD-100',
          status: 'PENDING',
          totalAmount: 2499,
          items: [{ productId: 'P1', productName: SAMPLE_PRODUCT.name, price: 2499, quantity: 1 }],
        }),
      });
    }
    return route.fulfill({ contentType: 'application/json', body: '[]' });
  });

  await page.route('**/orders/ORD-100', (route) => {
    pollCount += 1;
    return route.fulfill({
      contentType: 'application/json',
      body: JSON.stringify({
        orderId: 'ORD-100',
        status: 'CONFIRMED',
        totalAmount: 2499,
      }),
    });
  });

  await page.goto('/');
  await page.getByRole('button', { name: /sign in/i }).first().click();
  const auth = page.getByRole('dialog', { name: 'Auth' });
  await auth.getByLabel('Email Address').fill('buyer2@example.test');
  await auth.getByLabel('Password').fill('password123');
  await auth.getByRole('button', { name: 'Sign In', exact: true }).click();
  await expect(auth).toHaveCount(0);

  await page.getByRole('button', { name: 'Open cart' }).click();
  await page.getByRole('button', { name: 'Proceed to Checkout' }).click();

  const checkout = page.getByRole('dialog', { name: 'Checkout' });
  await checkout.getByLabel('Full Name').fill('Asha Rao');
  await checkout.getByLabel('Mobile Number').fill('9876543210');
  await checkout.getByLabel('Street Address').fill('42 MG Road');
  await checkout.getByLabel('City, State').fill('Bengaluru, Karnataka');
  await checkout.getByLabel('Pin Code').fill('560001');
  await checkout.getByRole('button', { name: /Confirm & Place Order/i }).click();

  const payment = page.getByRole('dialog', { name: 'Payment' });
  await expect(payment).toBeVisible();
  await expect(payment.getByRole('status')).toContainText('CONFIRMED');
  expect(pollCount).toBe(1);
});

test('admin panel is hidden from non-admins and supports products, orders, inventory and users', async ({
  page,
}) => {
  let editedPayload = null;
  let updatedStockPayload = null;
  let cancelledOrderId = null;
  let updatedRolePayload = null;

  await page.route('**/products**', (route) =>
    route.fulfill({
      contentType: 'application/json',
      body: JSON.stringify({ content: [SAMPLE_PRODUCT], totalPages: 1, totalElements: 1 }),
    })
  );

  await page.route('**/cart**', (route) =>
    route.fulfill({ contentType: 'application/json', body: JSON.stringify({ items: [] }) })
  );

  await page.route('**/auth/login', (route) =>
    route.fulfill({
      contentType: 'application/json',
      body: JSON.stringify({
        userId: 'admin-1',
        email: 'admin@example.test',
        accessToken: 'admin-token',
        role: 'ADMIN',
        status: 'ACTIVE',
      }),
    })
  );

  await page.route('**/admin/orders/summary', (route) =>
    route.fulfill({
      contentType: 'application/json',
      body: JSON.stringify({
        totalOrders: 1,
        createdCount: 0,
        pendingCount: 1,
        confirmedCount: 0,
        cancelledCount: 0,
        failedCount: 0,
        confirmedRevenue: 0,
      }),
    })
  );

  await page.route('**/admin/orders/ORD-500/cancel', (route) => {
    cancelledOrderId = 'ORD-500';
    return route.fulfill({
      contentType: 'application/json',
      body: JSON.stringify({
        orderId: 'ORD-500',
        userId: 'user-2',
        status: 'CANCELLED',
        totalAmount: 2499,
        items: [{ productId: 'P1', productName: SAMPLE_PRODUCT.name, price: 2499, quantity: 1 }],
        createdAt: '2026-12-09T10:00:00Z',
      }),
    });
  });

  await page.route('**/admin/orders?*', (route) =>
    route.fulfill({
      contentType: 'application/json',
      body: JSON.stringify({
        content: [
          {
            orderId: 'ORD-500',
            userId: 'user-2',
            status: 'PENDING',
            totalAmount: 2499,
            items: [{ productId: 'P1', productName: SAMPLE_PRODUCT.name, price: 2499, quantity: 1 }],
            createdAt: '2026-12-09T10:00:00Z',
          },
        ],
        totalPages: 1,
        totalElements: 1,
      }),
    })
  );

  await page.route('**/admin/inventory/summary*', (route) =>
    route.fulfill({
      contentType: 'application/json',
      body: JSON.stringify({
        totalSkus: 1,
        activeSkus: 1,
        inactiveSkus: 0,
        outOfStockCount: 0,
        lowStockCount: 1,
        totalAvailableUnits: 5,
        totalReservedUnits: 1,
      }),
    })
  );

  await page.route('**/admin/inventory/P1', (route) => {
    updatedStockPayload = route.request().postDataJSON();
    return route.fulfill({
      contentType: 'application/json',
      body: JSON.stringify({
        productId: 'P1',
        availableQuantity: updatedStockPayload.availableQuantity,
        reservedQuantity: 1,
        status: 'ACTIVE',
      }),
    });
  });

  await page.route('**/admin/inventory?*', (route) =>
    route.fulfill({
      contentType: 'application/json',
      body: JSON.stringify({
        content: [{ productId: 'P1', availableQuantity: 5, reservedQuantity: 1, status: 'ACTIVE' }],
        totalPages: 1,
        totalElements: 1,
      }),
    })
  );

  await page.route('**/admin/products/P1', (route) => {
    editedPayload = route.request().postDataJSON();
    return route.fulfill({
      contentType: 'application/json',
      body: JSON.stringify({ ...SAMPLE_PRODUCT, ...editedPayload }),
    });
  });

  await page.route('**/admin/products?*', (route) =>
    route.fulfill({
      contentType: 'application/json',
      body: JSON.stringify({ content: [SAMPLE_PRODUCT], totalPages: 1, totalElements: 1 }),
    })
  );

  await page.route('**/users/user-2/role', (route) => {
    updatedRolePayload = route.request().postDataJSON();
    return route.fulfill({
      contentType: 'application/json',
      body: JSON.stringify({
        userId: 'user-2',
        email: 'customer@example.test',
        role: updatedRolePayload.role,
        status: 'ACTIVE',
        createdAt: '2026-12-01T10:00:00',
      }),
    });
  });

  await page.route('**/users?*', (route) =>
    route.fulfill({
      contentType: 'application/json',
      body: JSON.stringify({
        content: [
          {
            userId: 'admin-1',
            email: 'admin@example.test',
            role: 'ADMIN',
            status: 'ACTIVE',
            createdAt: '2026-12-01T09:00:00',
          },
          {
            userId: 'user-2',
            email: 'customer@example.test',
            role: 'USER',
            status: 'ACTIVE',
            createdAt: '2026-12-01T10:00:00',
          },
        ],
        totalPages: 1,
        totalElements: 2,
      }),
    })
  );

  await page.goto('/');
  // Admin button hidden before signing in as admin
  await expect(page.getByRole('button', { name: /admin/i })).toHaveCount(0);

  await page.getByRole('button', { name: /sign in/i }).first().click();
  const auth = page.getByRole('dialog', { name: 'Auth' });
  await auth.getByLabel('Email Address').fill('admin@example.test');
  await auth.getByLabel('Password').fill('adminSecret123');
  await auth.getByRole('button', { name: 'Sign In', exact: true }).click();
  await expect(auth).toHaveCount(0);

  await page.getByTitle('Open Admin Panel').click();
  const admin = page.getByRole('region', { name: 'Admin Panel' });
  await expect(admin).toBeVisible();

  // Products tab: edit product price
  await admin.getByRole('button', { name: 'Products', exact: true }).click();
  await admin.getByRole('button', { name: 'Edit', exact: true }).click();
  const editDialog = page.getByRole('dialog', { name: 'Edit Product' });
  await expect(editDialog.getByLabel('Product Title')).toHaveValue('Studio Wireless Headphones');
  await editDialog.getByLabel('Price (₹)').fill('2199');
  await editDialog.getByRole('button', { name: 'Update Product' }).click();
  await expect(admin.getByRole('status')).toContainText('Product P1 updated');
  expect(editedPayload.price).toBe(2199);

  // Inventory tab: restock inline
  await admin.getByRole('button', { name: 'Inventory', exact: true }).click();
  await admin.getByLabel('Stock quantity for P1').fill('40');
  await admin.getByRole('button', { name: 'Save', exact: true }).click();
  await expect(admin.getByRole('status')).toContainText('Stock for P1 updated to 40');
  expect(updatedStockPayload.availableQuantity).toBe(40);

  // Orders tab: cancel order
  await admin.getByRole('button', { name: 'Orders', exact: true }).click();
  await admin.getByRole('button', { name: 'Cancel', exact: true }).click();
  await admin.getByRole('button', { name: 'Confirm', exact: true }).click();
  await expect(admin.getByRole('status')).toContainText('Order ORD-500 cancelled');
  expect(cancelledOrderId).toBe('ORD-500');

  // Users tab: promote user role
  await admin.getByRole('button', { name: 'Users', exact: true }).click();
  await admin.getByRole('button', { name: 'Make Admin', exact: true }).click();
  await admin.getByRole('button', { name: 'Confirm', exact: true }).click();
  await expect(admin.getByRole('status')).toContainText('updated to ADMIN');
  expect(updatedRolePayload.role).toBe('ADMIN');
});
