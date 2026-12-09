const API_BASE = import.meta.env?.VITE_API_BASE_URL || '';

let accessToken = null;
let refreshPromise = null;
let sessionVersion = 0;

export const getToken = () => accessToken;

export const setToken = (token) => {
  sessionVersion += 1;
  accessToken = token || null;
  localStorage.removeItem('ecom_token');
};

export const getStoredUser = () => {
  try {
    return JSON.parse(localStorage.getItem('ecom_user') || 'null');
  } catch {
    return null;
  }
};

export const setStoredUser = (user) => {
  if (user) {
    localStorage.setItem(
      'ecom_user',
      JSON.stringify({
        userId: user.userId,
        email: user.email,
        role: user.role,
        status: user.status,
      })
    );
  } else {
    localStorage.removeItem('ecom_user');
  }
};

export async function refreshSession() {
  if (!refreshPromise) {
    refreshPromise = (async () => {
      const version = sessionVersion;
      try {
        const response = await fetch(`${API_BASE}/auth/refresh`, {
          method: 'POST',
          credentials: 'include',
          signal: AbortSignal.timeout(10000),
        });
        if (!response.ok) {
          throw new Error('Your session has ended. Please sign in.');
        }
        const data = await response.json();
        if (version !== sessionVersion) {
          throw new Error('Session changed');
        }
        setToken(data.accessToken);
        setStoredUser(data);
        return data;
      } catch (error) {
        if (version === sessionVersion) {
          setToken(null);
          setStoredUser(null);
          window.dispatchEvent(new Event('ecom:session-ended'));
        }
        throw error;
      } finally {
        refreshPromise = null;
      }
    })();
  }
  return refreshPromise;
}

export async function request(endpoint, options = {}, retried = false) {
  const token = getToken();
  const hasBody = options.body !== undefined && options.body !== null;
  const headers = {
    ...(hasBody ? { 'Content-Type': 'application/json' } : {}),
    ...(token ? { Authorization: `Bearer ${token}` } : {}),
    ...options.headers,
  };

  const url = `${API_BASE}${endpoint}`;
  const res = await fetch(url, {
    ...options,
    headers,
    credentials: 'include',
    signal: options.signal || AbortSignal.timeout(20000),
  });

  if (res.status === 401 && !retried && !endpoint.startsWith('/auth/')) {
    await refreshSession();
    return request(endpoint, options, true);
  }

  if (res.status === 204) {
    return null;
  }

  const contentType = res.headers.get('content-type') || '';
  const text = await res.text();
  let data = null;
  if (text) {
    if (contentType.includes('application/json')) {
      try {
        data = JSON.parse(text);
      } catch {
        data = text;
      }
    } else {
      data = text;
    }
  }

  if (!res.ok) {
    const errorMessage =
      (data && typeof data === 'object' && (data.message || data.error)) ||
      (typeof data === 'string' && data) ||
      `Request failed (${res.status})`;
    const error = new Error(errorMessage);
    error.status = res.status;
    throw error;
  }

  return data;
}

export const api = {
  auth: {
    login: async (email, password) => {
      const data = await request('/auth/login', {
        method: 'POST',
        body: JSON.stringify({ email, password }),
      });
      if (data && data.accessToken) {
        setToken(data.accessToken);
        setStoredUser({
          userId: data.userId,
          email: data.email,
          role: data.role,
          status: data.status,
        });
      }
      return data;
    },

    register: async (email, password) =>
      request('/auth/register', {
        method: 'POST',
        body: JSON.stringify({ email, password }),
      }),

    logout: async () => {
      try {
        await request('/auth/logout', { method: 'POST' });
      } catch {
        // Clear local session state even if logout request fails
      }
      setToken(null);
      setStoredUser(null);
    },

    getProfile: async () => request('/users/me'),

    changePassword: async (currentPassword, newPassword) =>
      request('/users/me/password', {
        method: 'PUT',
        body: JSON.stringify({ oldPassword: currentPassword, newPassword }),
      }),
  },

  products: {
    getAll: async (page = 0, size = 12, category = 'All', options = {}) => {
      const cleanCategory = encodeURIComponent(category === 'All' ? '' : category);
      return request(`/products?page=${page}&size=${size}&category=${cleanCategory}`, options);
    },

    getById: async (productId, options = {}) =>
      request(`/products/${encodeURIComponent(productId)}`, options),

    search: async (name, page = 0, size = 12, category = 'All', options = {}) => {
      const cleanCategory = encodeURIComponent(category === 'All' ? '' : category);
      return request(
        `/products/search/${encodeURIComponent(name)}?page=${page}&size=${size}&category=${cleanCategory}`,
        options
      );
    },
  },

  cart: {
    get: async () => request('/cart'),

    addItem: async (productId, quantity = 1) =>
      request('/cart', {
        method: 'POST',
        body: JSON.stringify({ items: [{ productId, quantity }] }),
      }),

    updateQuantity: async (productId, quantity) =>
      request(`/cart/items/${encodeURIComponent(productId)}`, {
        method: 'PUT',
        body: JSON.stringify({ quantity }),
      }),

    removeItem: async (productId) =>
      request(`/cart/items/${encodeURIComponent(productId)}`, {
        method: 'DELETE',
      }),

    clear: async () =>
      request('/cart', {
        method: 'DELETE',
      }),

    checkout: async () =>
      request('/cart/checkout', {
        method: 'POST',
      }),
  },

  orders: {
    create: async (items, address, idempotencyKey) =>
      request('/orders', {
        method: 'POST',
        body: JSON.stringify({ items, address, idempotencyKey }),
      }),

    getAll: async () => request('/orders'),

    getById: async (orderId) => request(`/orders/${encodeURIComponent(orderId)}`),

    cancel: async (orderId) =>
      request(`/orders/cancel/${encodeURIComponent(orderId)}`, {
        method: 'POST',
      }),
  },

  payments: {
    pay: async (orderId) =>
      request(`/payments/pay/${encodeURIComponent(orderId)}`, {
        method: 'POST',
      }),

    getById: async (paymentId) => request(`/payments/${encodeURIComponent(paymentId)}`),
  },

  admin: {
    getProducts: async ({ page = 0, size = 20, category = '', search = '', active = null } = {}) => {
      const params = new URLSearchParams({ page: String(page), size: String(size) });
      if (category && category !== 'All') params.set('category', category);
      if (search && search.trim()) params.set('search', search.trim());
      if (active !== null && active !== undefined && active !== '') {
        params.set('active', String(active));
      }
      return request(`/admin/products?${params.toString()}`);
    },

    createProduct: async (productData) =>
      request('/admin/products', {
        method: 'POST',
        body: JSON.stringify(productData),
      }),

    editProduct: async (productId, data) =>
      request(`/admin/products/${encodeURIComponent(productId)}`, {
        method: 'PUT',
        body: JSON.stringify(data),
      }),

    deleteProduct: async (productId) =>
      request(`/admin/products/${encodeURIComponent(productId)}`, {
        method: 'DELETE',
      }),

    getInventoryList: async ({
      page = 0,
      size = 20,
      search = '',
      status = '',
      lowStockOnly = false,
      threshold = 10,
    } = {}) => {
      const params = new URLSearchParams({
        page: String(page),
        size: String(size),
        lowStockOnly: String(Boolean(lowStockOnly)),
        threshold: String(threshold),
      });
      if (search && search.trim()) params.set('search', search.trim());
      if (status) params.set('status', status);
      return request(`/admin/inventory?${params.toString()}`);
    },

    getInventorySummary: async (threshold = 10) =>
      request(`/admin/inventory/summary?threshold=${encodeURIComponent(threshold)}`),

    getInventoryByProductId: async (productId) =>
      request(`/admin/inventory/${encodeURIComponent(productId)}`),

    updateInventory: async (productId, quantity) =>
      request(`/admin/inventory/${encodeURIComponent(productId)}`, {
        method: 'POST',
        body: JSON.stringify({ availableQuantity: quantity }),
      }),

    getOrders: async ({ page = 0, size = 20, status = '', search = '' } = {}) => {
      const params = new URLSearchParams({ page: String(page), size: String(size) });
      if (status) params.set('status', status);
      if (search && search.trim()) params.set('search', search.trim());
      return request(`/admin/orders?${params.toString()}`);
    },

    getOrdersSummary: async () => request('/admin/orders/summary'),

    getOrderById: async (orderId) =>
      request(`/admin/orders/${encodeURIComponent(orderId)}`),

    cancelOrder: async (orderId) =>
      request(`/admin/orders/${encodeURIComponent(orderId)}/cancel`, {
        method: 'POST',
      }),

    getUsers: async ({ page = 0, size = 20, search = '', role = '', status = '' } = {}) => {
      const params = new URLSearchParams({ page: String(page), size: String(size) });
      if (search && search.trim()) params.set('search', search.trim());
      if (role) params.set('role', role);
      if (status) params.set('status', status);
      return request(`/users?${params.toString()}`);
    },

    updateUserStatus: async (userId, status) =>
      request(`/users/${encodeURIComponent(userId)}/status`, {
        method: 'PATCH',
        body: JSON.stringify({ status }),
      }),

    updateUserRole: async (userId, role) =>
      request(`/users/${encodeURIComponent(userId)}/role`, {
        method: 'PATCH',
        body: JSON.stringify({ role }),
      }),
  },
};
