import React, { createContext, useContext, useEffect, useRef, useState } from 'react';
import { api } from '../api/client';
import { useAuth } from './AuthContext';

const CartContext = createContext(null);

const GUEST_CART_KEY = 'ecom_guest_cart';

function readGuestCart() {
  try {
    const parsed = JSON.parse(localStorage.getItem(GUEST_CART_KEY) || '[]');
    return Array.isArray(parsed) ? parsed : [];
  } catch {
    return [];
  }
}

export function CartProvider({ children }) {
  const { user, isAuthenticated, authReady } = useAuth();
  const owner = isAuthenticated && user?.userId ? user.userId : 'guest';

  const [state, setState] = useState({ owner: 'guest', items: readGuestCart() });
  const [error, setError] = useState('');
  const [isCartOpen, setIsCartOpen] = useState(false);

  const currentOwner = useRef(owner);
  currentOwner.current = owner;
  const operationQueue = useRef(Promise.resolve());
  const productCache = useRef(new Map());

  const items = state.owner === owner ? state.items : [];

  const hydrateCart = async (cart) => {
    const rawItems = Array.isArray(cart?.items) ? cart.items : [];
    return Promise.all(
      rawItems.map(async (item) => {
        let details = productCache.current.get(item.productId);
        if (!details) {
          try {
            details = await api.products.getById(item.productId);
            if (details) {
              productCache.current.set(item.productId, details);
            }
          } catch {
            details = null;
          }
        }
        const resolvedPrice =
          item.price !== undefined && item.price !== null
            ? Number(item.price)
            : Number(details?.price || 0);
        return {
          ...(details || {}),
          ...item,
          name: details?.name || item.name || item.productId,
          price: Number.isFinite(resolvedPrice) ? resolvedPrice : 0,
        };
      })
    );
  };

  useEffect(() => {
    if (!authReady) {
      return undefined;
    }

    let active = true;
    setError('');

    if (owner === 'guest') {
      setState({ owner: 'guest', items: readGuestCart() });
      return () => {
        active = false;
      };
    }

    setState({ owner, items: [] });

    operationQueue.current = operationQueue.current
      .catch(() => {})
      .then(async () => {
        if (currentOwner.current !== owner) {
          return;
        }
        try {
          let cart = await api.cart.get();
          const guestItems = readGuestCart();

          for (const guest of guestItems) {
            if (currentOwner.current !== owner) {
              return;
            }
            if (guest.name) {
              productCache.current.set(guest.productId, guest);
            }
            const existing = (cart?.items || []).find((i) => i.productId === guest.productId);
            if (existing) {
              const mergedQuantity = Math.max(existing.quantity, guest.quantity);
              cart = await api.cart.updateQuantity(guest.productId, mergedQuantity);
            } else {
              cart = await api.cart.addItem(guest.productId, guest.quantity);
            }
          }

          if (guestItems.length > 0) {
            localStorage.removeItem(GUEST_CART_KEY);
          }

          const loaded = await hydrateCart(cart);
          if (active && currentOwner.current === owner) {
            setState({ owner, items: loaded });
          }
        } catch (err) {
          if (active && currentOwner.current === owner) {
            setError(err.message || 'Unable to sync cart.');
          }
        }
      });

    return () => {
      active = false;
    };
  }, [owner, authReady]);

  const mutateCart = (localUpdater, remoteOperation) => {
    const targetOwner = owner;

    if (targetOwner === 'guest') {
      setState((previous) => {
        const base = previous.owner === 'guest' ? previous.items : readGuestCart();
        const next = localUpdater(base);
        localStorage.setItem(GUEST_CART_KEY, JSON.stringify(next));
        return { owner: 'guest', items: next };
      });
      return Promise.resolve(true);
    }

    const op = operationQueue.current
      .catch(() => {})
      .then(async () => {
        if (currentOwner.current !== targetOwner) {
          return false;
        }
        try {
          setError('');
          const result = await remoteOperation();
          const loaded = await hydrateCart(result || { items: [] });
          if (currentOwner.current === targetOwner) {
            setState({ owner: targetOwner, items: loaded });
          }
          return true;
        } catch (err) {
          if (currentOwner.current === targetOwner) {
            setError(err.message || 'Unable to update cart.');
          }
          return false;
        }
      });

    operationQueue.current = op;
    return op;
  };

  const addToCart = (product, quantity = 1) => {
    if (product?.productId && product?.name) {
      productCache.current.set(product.productId, product);
    }
    return mutateCart(
      (list) => {
        const existing = list.find((i) => i.productId === product.productId);
        if (existing) {
          return list.map((i) =>
            i.productId === product.productId
              ? { ...i, quantity: i.quantity + quantity }
              : i
          );
        }
        return [...list, { ...product, quantity }];
      },
      () => api.cart.addItem(product.productId, quantity)
    );
  };

  const removeFromCart = (productId) =>
    mutateCart(
      (list) => list.filter((i) => i.productId !== productId),
      () => api.cart.removeItem(productId)
    );

  const updateQuantity = (productId, quantity) => {
    if (quantity <= 0) {
      return removeFromCart(productId);
    }
    return mutateCart(
      (list) => list.map((i) => (i.productId === productId ? { ...i, quantity } : i)),
      () => api.cart.updateQuantity(productId, quantity)
    );
  };

  const clearCart = () =>
    mutateCart(
      () => [],
      async () => {
        await api.cart.clear();
        return { items: [] };
      }
    );

  const totalItems = items.reduce((sum, item) => sum + (Number(item.quantity) || 0), 0);
  const totalAmount = items.reduce(
    (sum, item) => sum + (Number(item.price) || 0) * (Number(item.quantity) || 0),
    0
  );

  return (
    <CartContext.Provider
      value={{
        items,
        addToCart,
        updateQuantity,
        removeFromCart,
        clearCart,
        error,
        clearError: () => setError(''),
        totalItems,
        totalAmount,
        isCartOpen,
        setIsCartOpen,
      }}
    >
      {children}
    </CartContext.Provider>
  );
}

export const useCart = () => useContext(CartContext);
