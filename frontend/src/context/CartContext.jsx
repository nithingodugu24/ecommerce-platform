import React, { createContext, useContext, useState, useEffect } from 'react';
import { api } from '../api/client';
import { useAuth } from './AuthContext';

const CartContext = createContext(null);

export function CartProvider({ children }) {
  const { isAuthenticated } = useAuth();
  const [items, setItems] = useState(() => {
    try {
      const local = localStorage.getItem('ecom_cart');
      return local ? JSON.parse(local) : [];
    } catch {
      return [];
    }
  });
  const [isCartOpen, setIsCartOpen] = useState(false);

  useEffect(() => {
    localStorage.setItem('ecom_cart', JSON.stringify(items));
  }, [items]);

  const addToCart = async (product, quantity = 1) => {
    setItems((prev) => {
      const existing = prev.find((item) => item.productId === product.productId);
      if (existing) {
        return prev.map((item) =>
          item.productId === product.productId
            ? { ...item, quantity: item.quantity + quantity }
            : item
        );
      }
      return [
        ...prev,
        {
          productId: product.productId,
          name: product.name,
          price: product.price,
          category: product.category,
          image: product.image || 'https://images.unsplash.com/photo-1505740420928-5e560c06d30e?w=500&auto=format&fit=crop&q=60',
          quantity,
        },
      ];
    });

    // If authenticated, sync with cart-service in background
    if (isAuthenticated) {
      try {
        await api.cart.addItem(product.productId, quantity);
      } catch (err) {
        // Silently keep local cart if cart-service is down
        console.warn('Backend cart sync failed, saved locally:', err.message);
      }
    }
  };

  const updateQuantity = async (productId, quantity) => {
    if (quantity <= 0) {
      removeFromCart(productId);
      return;
    }

    setItems((prev) =>
      prev.map((item) =>
        item.productId === productId ? { ...item, quantity } : item
      )
    );

    if (isAuthenticated) {
      try {
        await api.cart.updateQuantity(productId, quantity);
      } catch (err) {
        console.warn('Backend cart quantity update failed:', err.message);
      }
    }
  };

  const removeFromCart = async (productId) => {
    setItems((prev) => prev.filter((item) => item.productId !== productId));

    if (isAuthenticated) {
      try {
        await api.cart.removeItem(productId);
      } catch (err) {
        console.warn('Backend cart remove item failed:', err.message);
      }
    }
  };

  const clearCart = async () => {
    setItems([]);
    if (isAuthenticated) {
      try {
        await api.cart.clear();
      } catch (err) {
        console.warn('Backend clear cart failed:', err.message);
      }
    }
  };

  const totalItems = items.reduce((sum, item) => sum + item.quantity, 0);
  const totalAmount = items.reduce((sum, item) => sum + item.price * item.quantity, 0);

  return (
    <CartContext.Provider
      value={{
        items,
        addToCart,
        updateQuantity,
        removeFromCart,
        clearCart,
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
