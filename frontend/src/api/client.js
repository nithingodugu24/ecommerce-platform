// API Client connecting to the API Gateway on port 8080
const API_BASE = import.meta.env?.VITE_API_BASE_URL || '';

let accessToken = null;
let refreshPromise;
let sessionVersion = 0;
export const getToken = () => accessToken;
export const setToken = token => { sessionVersion++; accessToken = token || null; localStorage.removeItem('ecom_token'); };
export const getStoredUser = () => { try { return JSON.parse(localStorage.getItem('ecom_user') || 'null'); } catch { return null; } };
export const setStoredUser = user => { if (user) localStorage.setItem('ecom_user',JSON.stringify({ userId:user.userId, email:user.email, role:user.role, status:user.status })); else localStorage.removeItem('ecom_user'); };
export async function refreshSession() {
  if (!refreshPromise) refreshPromise = (async () => {
    const version = sessionVersion;
    try {
      const response = await fetch(`${API_BASE}/auth/refresh`, { method:'POST', credentials:'include', signal:AbortSignal.timeout(10000) });
      if (!response.ok) throw new Error('Your session has ended. Please sign in.');
      const data = await response.json(); if (version !== sessionVersion) throw new Error('Session changed'); setToken(data.accessToken); setStoredUser(data); return data;
    } catch (error) {
      if (version === sessionVersion) { setToken(null);setStoredUser(null);window.dispatchEvent(new Event('ecom:session-ended')); } throw error;
    } finally { refreshPromise = null; }
  })();
  return refreshPromise;
}

export async function request(endpoint, options = {}, retried = false) {
  const token = getToken();
  const headers = {
    'Content-Type': 'application/json',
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
      await refreshSession(); return request(endpoint,options,true);
    }
    if (res.status === 204) {
      return null;
    }

    const contentType = res.headers.get('content-type');
    const isJson = contentType && contentType.includes('application/json');
    const data = isJson ? await res.json() : await res.text();

    if (!res.ok) {
      const errorMessage = (data && data.message) || (data && data.error) || (typeof data === 'string' ? data : `HTTP ${res.status}`);
      const error = new Error(errorMessage); error.status = res.status; throw error;
    }

    return data;
}

export const api = {
  // Check gateway availability
  checkGateway: async () => {
    try {
      const res = await fetch(`${API_BASE}/products?page=0&size=1`, {
        signal: AbortSignal.timeout(2500)
      });
      return res.ok || res.status === 401; // Responding gateway
    } catch {
      return false;
    }
  },

  // Auth endpoints (auth-service)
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

    register: async (email, password) => {
      return request('/auth/register', {
        method: 'POST',
        body: JSON.stringify({ email, password }),
      });
    },

    logout: async () => {
      try {
        await request('/auth/logout', { method: 'POST' });
      } catch {
        // Continue clearing local state even if endpoint fails
      }
      setToken(null);
      setStoredUser(null);
    },

    getProfile: async () => {
      return request('/users/me');
    },

    changePassword: async (currentPassword, newPassword) => {
      return request('/users/me/password', {
        method: 'PUT',
        body: JSON.stringify({ oldPassword: currentPassword, newPassword }),
      });
    }
  },

  // Products (product-service)
  products: {
    getAll: async (page = 0, size = 12, category = 'All') => {
      return request(`/products?page=${page}&size=${size}&category=${encodeURIComponent(category === 'All' ? '' : category)}`);
    },

    getById: async (productId) => {
      return request(`/products/${productId}`);
    },

    search: async (name, page = 0, size = 12, category = 'All') => {
      return request(`/products/search/${encodeURIComponent(name)}?page=${page}&size=${size}&category=${encodeURIComponent(category === 'All' ? '' : category)}`);
    }
  },

  // Cart (cart-service)
  cart: {
    get: async () => {
      return request('/cart');
    },

    addItem: async (productId, quantity = 1) => {
      return request('/cart', {
        method: 'POST',
        body: JSON.stringify({
          items: [{ productId, quantity }]
        }),
      });
    },

    updateQuantity: async (productId, quantity) => {
      return request(`/cart/items/${productId}`, {
        method: 'PUT',
        body: JSON.stringify({ quantity }),
      });
    },

    removeItem: async (productId) => {
      return request(`/cart/items/${productId}`, {
        method: 'DELETE',
      });
    },

    clear: async () => {
      return request('/cart', {
        method: 'DELETE',
      });
    },

    checkout: async () => {
      return request('/cart/checkout', {
        method: 'POST',
      });
    }
  },

  // Orders (order-service)
  orders: {
    create: async (items, address, idempotencyKey) => {
      return request('/orders', {
        method: 'POST',
        body: JSON.stringify({ items, address, idempotencyKey }),
      });
    },

    getAll: async () => {
      return request('/orders');
    },

    getById: async (orderId) => {
      return request(`/orders/${orderId}`);
    },

    cancel: async (orderId) => {
      return request(`/orders/cancel/${orderId}`, {
        method: 'POST',
      });
    }
  },

  // Payments (payment-service)
  payments: {
    pay: async (orderId) => {
      return request(`/payments/pay/${orderId}`, {
        method: 'POST',
      });
    },


  },

  // Admin APIs (product-service & inventory-service)
  admin: {
    createProduct: async (productData) => {
      return request('/admin/products', {
        method: 'POST',
        body: JSON.stringify(productData),
      });
    },

    editProduct: async (productId, data) => request(`/admin/products/${productId}`, { method: 'PUT', body: JSON.stringify(data) }),
    deleteProduct: async (productId) => {
      return request(`/admin/products/${productId}`, {
        method: 'DELETE',
      });
    },

    updateInventory: async (productId, quantity) => {
      return request(`/admin/inventory/${productId}`, {
        method: 'POST',
        body: JSON.stringify({ availableQuantity: quantity }),
      });
    }
  }
};
