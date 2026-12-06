import React from 'react';
import { X, Trash2, Plus, Minus, ShoppingBag, ArrowRight, AlertCircle } from 'lucide-react';
import { useDialog } from '../hooks/useDialog';
import { useCart } from '../context/CartContext';
import { FALLBACK_PRODUCT_IMAGE } from '../utils/placeholderImage';

export default function CartDrawer({ onProceedToCheckout }) {
  const {
    items,
    isCartOpen,
    setIsCartOpen,
    updateQuantity,
    removeFromCart,
    clearCart,
    error,
    clearError,
    totalItems,
    totalAmount,
  } = useCart();

  const dialogRef = useDialog(() => setIsCartOpen(false), isCartOpen);
  if (!isCartOpen) return null;

  const formattedTotal = new Intl.NumberFormat('en-IN', {
    style: 'currency',
    currency: 'INR',
    maximumFractionDigits: 2,
  }).format(totalAmount);

  return (
    <div
      ref={dialogRef}
      role="dialog"
      aria-modal="true"
      aria-label="CartDrawer"
      tabIndex={-1}
      className="fixed inset-0 z-50 overflow-hidden"
    >
      <div
        className="absolute inset-0 bg-black/50 backdrop-blur-sm transition-opacity"
        onClick={() => setIsCartOpen(false)}
      />

      <div className="fixed inset-y-0 right-0 max-w-full flex pl-10">
        <div className="w-screen max-w-md bg-white shadow-2xl flex flex-col">
          <div className="p-4 bg-slate-900 text-white flex items-center justify-between border-b border-slate-800">
            <div className="flex items-center gap-2">
              <ShoppingBag size={20} className="text-indigo-400" />
              <h2 className="text-base font-semibold">Shopping Cart ({totalItems})</h2>
            </div>
            <button
              type="button"
              aria-label="Close"
              onClick={() => setIsCartOpen(false)}
              className="p-1 hover:bg-white/10 rounded-lg transition"
            >
              <X size={18} />
            </button>
          </div>

          {error && (
            <div
              role="alert"
              className="mx-4 mt-3 bg-red-50 border border-red-200 text-red-700 p-2.5 rounded-lg text-xs flex items-center justify-between gap-2"
            >
              <div className="flex items-center gap-2">
                <AlertCircle size={15} className="shrink-0" />
                <span>{error}</span>
              </div>
              <button
                type="button"
                aria-label="Dismiss cart error"
                onClick={clearError}
                className="text-red-500 hover:text-red-700"
              >
                <X size={14} />
              </button>
            </div>
          )}

          <div className="flex-1 overflow-y-auto p-4 divide-y divide-gray-100">
            {items.length === 0 ? (
              <div className="h-full flex flex-col items-center justify-center text-center p-6 text-gray-500">
                <ShoppingBag size={52} className="text-gray-300 mb-3" />
                <p className="text-sm font-semibold text-gray-800">Your cart is empty</p>
                <p className="text-xs text-gray-400 mt-1 mb-4">
                  Add some products from the catalog to get started.
                </p>
                <button
                  type="button"
                  onClick={() => setIsCartOpen(false)}
                  className="bg-indigo-600 text-white font-medium text-xs px-5 py-2 rounded-lg shadow-sm hover:bg-indigo-700 transition"
                >
                  Start Shopping
                </button>
              </div>
            ) : (
              items.map((item) => {
                const unitPrice = Number(item.price) || 0;
                const itemTotal = new Intl.NumberFormat('en-IN', {
                  style: 'currency',
                  currency: 'INR',
                  maximumFractionDigits: 2,
                }).format(unitPrice * item.quantity);

                return (
                  <div key={item.productId} className="py-4 flex gap-3">
                    <img
                      src={item.image || FALLBACK_PRODUCT_IMAGE}
                      alt={item.name}
                      onError={(e) => {
                        if (e.currentTarget.src !== FALLBACK_PRODUCT_IMAGE) {
                          e.currentTarget.src = FALLBACK_PRODUCT_IMAGE;
                        }
                      }}
                      className="w-16 h-16 object-contain rounded-lg border border-gray-100 p-1 flex-shrink-0 bg-gray-50"
                    />

                    <div className="flex-1 flex flex-col justify-between">
                      <div>
                        <h4 className="text-xs font-semibold text-gray-800 line-clamp-2">
                          {item.name}
                        </h4>
                        <div className="flex items-baseline gap-2 mt-1">
                          <span className="text-sm font-bold text-gray-900">{itemTotal}</span>
                          <span className="text-[11px] text-gray-400">
                            (₹{unitPrice.toLocaleString('en-IN')} each)
                          </span>
                        </div>
                      </div>

                      <div className="flex items-center justify-between mt-3">
                        <div className="flex items-center border border-gray-200 rounded-lg">
                          <button
                            type="button"
                            aria-label={`Decrease quantity for ${item.name}`}
                            onClick={() => updateQuantity(item.productId, item.quantity - 1)}
                            className="p-1 hover:bg-gray-100 text-gray-600 rounded-l-lg transition"
                            title="Decrease"
                          >
                            <Minus size={12} />
                          </button>
                          <span className="px-2.5 text-xs font-bold text-gray-800">
                            {item.quantity}
                          </span>
                          <button
                            type="button"
                            aria-label={`Increase quantity for ${item.name}`}
                            onClick={() => updateQuantity(item.productId, item.quantity + 1)}
                            className="p-1 hover:bg-gray-100 text-gray-600 rounded-r-lg transition"
                            title="Increase"
                          >
                            <Plus size={12} />
                          </button>
                        </div>

                        <button
                          type="button"
                          onClick={() => removeFromCart(item.productId)}
                          className="text-xs text-red-500 hover:text-red-700 font-medium flex items-center gap-1 transition"
                        >
                          <Trash2 size={13} />
                          Remove
                        </button>
                      </div>
                    </div>
                  </div>
                );
              })
            )}
          </div>

          {items.length > 0 && (
            <div className="border-t border-gray-200 p-4 bg-gray-50">
              <div className="space-y-1.5 mb-4 text-xs text-gray-600">
                <div className="flex justify-between">
                  <span>Subtotal ({totalItems} items)</span>
                  <span>{formattedTotal}</span>
                </div>
                <div className="flex justify-between text-emerald-700 font-medium">
                  <span>Shipping</span>
                  <span>FREE</span>
                </div>
                <div className="border-t border-gray-200 pt-2 flex justify-between text-sm font-bold text-gray-900">
                  <span>Total Amount</span>
                  <span>{formattedTotal}</span>
                </div>
              </div>

              <div className="flex gap-2">
                <button
                  type="button"
                  onClick={clearCart}
                  className="px-3 py-2 border border-gray-300 text-gray-700 rounded-lg text-xs font-semibold hover:bg-gray-100 transition"
                >
                  Clear
                </button>
                <button
                  type="button"
                  onClick={() => {
                    setIsCartOpen(false);
                    onProceedToCheckout();
                  }}
                  className="flex-1 bg-indigo-600 hover:bg-indigo-700 text-white font-bold py-2.5 px-4 rounded-lg text-xs flex items-center justify-center gap-1.5 shadow-sm transition"
                >
                  <span>Proceed to Checkout</span>
                  <ArrowRight size={14} />
                </button>
              </div>
            </div>
          )}
        </div>
      </div>
    </div>
  );
}
