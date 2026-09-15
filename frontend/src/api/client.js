// API Client connecting to the API Gateway on port 8080
const API_BASE = import.meta.env.VITE_API_BASE_URL || 'http://localhost:8080';

export const getToken = () => localStorage.getItem('ecom_token');
export const setToken = (token) => {
  if (token) localStorage.setItem('ecom_token', token);
  else localStorage.removeItem('ecom_token');
};

export const getStoredUser = () => {
  const user = localStorage.getItem('ecom_user');
  return user ? JSON.parse(user) : null;
};

export const setStoredUser = (user) => {
  if (user) localStorage.setItem('ecom_user', JSON.stringify(user));
  else localStorage.removeItem('ecom_user');
};

async function request(endpoint, options = {}) {
  const token = getToken();
  const headers = {
    'Content-Type': 'application/json',
    ...(token ? { Authorization: `Bearer ${token}` } : {}),
    ...options.headers,
  };

  const url = `${API_BASE}${endpoint}`;

  try {
    const res = await fetch(url, {
      ...options,
      headers,
    });

    if (res.status === 204) {
      return null;
    }

    const contentType = res.headers.get('content-type');
    const isJson = contentType && contentType.includes('application/json');
    const data = isJson ? await res.json() : await res.text();

    if (!res.ok) {
      const errorMessage = (data && data.message) || (data && data.error) || (typeof data === 'string' ? data : `HTTP ${res.status}`);
      throw new Error(errorMessage);
    }

    return data;
  } catch (err) {
    throw err;
  }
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
      } catch (e) {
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
        body: JSON.stringify({ currentPassword, newPassword }),
      });
    }
  },

  // Products (product-service)
  products: {
    getAll: async (page = 0, size = 12) => {
      return request(`/products?page=${page}&size=${size}`);
    },

    getById: async (productId) => {
      return request(`/products/${productId}`);
    },

    search: async (name, page = 0, size = 12) => {
      return request(`/products/search/${encodeURIComponent(name)}?page=${page}&size=${size}`);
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
    create: async (items) => {
      return request('/orders', {
        method: 'POST',
        body: JSON.stringify({ items }),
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

    simulateWebhook: async (paymentId, success = true) => {
      return request('/payments/webhook', {
        method: 'POST',
        body: JSON.stringify({
          paymentId,
          success,
          referenceId: `REF-${Date.now()}`,
          errorCode: success ? null : 'PAYMENT_REJECTED'
        }),
      });
    }
  },

  // Admin APIs (product-service & inventory-service)
  admin: {
    createProduct: async (productData) => {
      return request('/admin/products', {
        method: 'POST',
        body: JSON.stringify(productData),
      });
    },

    deleteProduct: async (productId) => {
      return request(`/admin/products/${productId}`, {
        method: 'DELETE',
      });
    },

    updateInventory: async (productId, quantity) => {
      return request(`/admin/inventory/${productId}`, {
        method: 'POST',
        body: JSON.stringify({ quantity }),
      });
    }
  }
};
