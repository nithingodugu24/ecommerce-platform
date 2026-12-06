import React, { useState, useRef } from 'react';
import { X, CheckCircle, MapPin, Truck, AlertCircle, Loader2 } from 'lucide-react';
import { useDialog } from '../hooks/useDialog';
import { useAuth } from '../context/AuthContext';
import { useCart } from '../context/CartContext';
import { api } from '../api/client';

export default function CheckoutModal({ onClose, onOrderPlaced, onRequireAuth }) {
  const dialogRef = useDialog(onClose);
  const { isAuthenticated, user } = useAuth();
  const { items, totalAmount, clearCart } = useCart();
  const attempt = useRef({ payload: '', key: '' });
  const [loading, setLoading] = useState(false);
  const [error, setError] = useState('');

  const [address, setAddress] = useState({
    name: '',
    phone: '',
    pincode: '',
    street: '',
    city: '',
  });

  const formattedTotal = new Intl.NumberFormat('en-IN', {
    style: 'currency',
    currency: 'INR',
    maximumFractionDigits: 2,
  }).format(totalAmount);

  const handlePlaceOrder = async (e) => {
    e.preventDefault();
    if (!isAuthenticated) {
      onRequireAuth();
      return;
    }

    if (items.length === 0) {
      setError('Your cart is empty.');
      return;
    }

    setLoading(true);
    setError('');

    try {
      const orderItems = items.map((item) => ({
        productId: item.productId,
        quantity: item.quantity,
      }));
      const cleanAddress = {
        name: address.name.trim(),
        phone: address.phone.trim(),
        street: address.street.trim(),
        city: address.city.trim(),
        pincode: address.pincode.trim(),
      };

      const payload = JSON.stringify({ orderItems, address: cleanAddress });
      const storageKey = `checkout-attempt:${user.userId}`;
      let saved = null;
      try {
        saved = JSON.parse(sessionStorage.getItem(storageKey) || 'null');
      } catch {
        saved = null;
      }

      if (saved?.payload === payload) {
        attempt.current = saved;
      } else if (attempt.current.payload !== payload) {
        attempt.current = { payload, key: crypto.randomUUID() };
      }

      sessionStorage.setItem(storageKey, JSON.stringify(attempt.current));
      const createdOrder = await api.orders.create(orderItems, cleanAddress, attempt.current.key);
      sessionStorage.removeItem(storageKey);
      await clearCart();
      onOrderPlaced(createdOrder);
    } catch (err) {
      setError(err.message || 'Failed to place order. Please try again.');
    } finally {
      setLoading(false);
    }
  };

  return (
    <div
      ref={dialogRef}
      role="dialog"
      aria-modal="true"
      aria-label="Checkout"
      tabIndex={-1}
      className="fixed inset-0 z-50 flex items-center justify-center p-4 bg-black/60 backdrop-blur-sm"
    >
      <div className="bg-white rounded-xl shadow-2xl max-w-xl w-full overflow-hidden relative max-h-[90vh] flex flex-col">
        <div className="p-4 bg-slate-900 text-white flex items-center justify-between border-b border-slate-800">
          <div className="flex items-center gap-2">
            <Truck size={20} className="text-indigo-400" />
            <h3 className="text-base font-semibold">Checkout &amp; Delivery</h3>
          </div>
          <button
            type="button"
            aria-label="Close"
            onClick={onClose}
            className="p-1 hover:bg-white/10 rounded-lg transition"
          >
            <X size={18} />
          </button>
        </div>

        <form onSubmit={handlePlaceOrder} className="flex flex-col flex-1 overflow-hidden">
          <div className="overflow-y-auto p-6 space-y-5">
            {!isAuthenticated && (
              <div className="bg-amber-50 border border-amber-200 text-amber-800 p-3 rounded-lg text-xs flex items-center justify-between gap-3">
                <div className="flex items-center gap-2">
                  <AlertCircle size={16} className="shrink-0" />
                  <span>Please sign in to place your order.</span>
                </div>
                <button
                  type="button"
                  onClick={onRequireAuth}
                  className="bg-amber-600 text-white px-3 py-1 rounded text-xs font-semibold hover:bg-amber-700 transition shrink-0"
                >
                  Sign In
                </button>
              </div>
            )}

            {error && (
              <div
                role="alert"
                className="bg-red-50 border border-red-200 text-red-700 p-3 rounded-lg text-xs flex items-center gap-2"
              >
                <AlertCircle size={16} className="shrink-0" />
                <span>{error}</span>
              </div>
            )}

            <div>
              <h4 className="text-xs font-bold uppercase text-gray-500 tracking-wider mb-3 flex items-center gap-1.5">
                <MapPin size={14} className="text-indigo-600" />
                Delivery Address
              </h4>
              <div className="grid grid-cols-1 sm:grid-cols-2 gap-3 text-xs">
                <div>
                  <label htmlFor="checkout-name" className="block text-gray-600 mb-1">
                    Full Name
                  </label>
                  <input
                    id="checkout-name"
                    type="text"
                    value={address.name}
                    onChange={(e) => setAddress({ ...address, name: e.target.value })}
                    placeholder="Full name"
                    maxLength={120}
                    required
                    className="w-full border border-gray-300 rounded-lg px-2.5 py-1.5 focus:border-indigo-500 focus:ring-1 focus:ring-indigo-500 outline-none"
                  />
                </div>
                <div>
                  <label htmlFor="checkout-phone" className="block text-gray-600 mb-1">
                    Mobile Number
                  </label>
                  <input
                    id="checkout-phone"
                    type="tel"
                    value={address.phone}
                    onChange={(e) => setAddress({ ...address, phone: e.target.value })}
                    placeholder="10-digit mobile number"
                    maxLength={30}
                    required
                    className="w-full border border-gray-300 rounded-lg px-2.5 py-1.5 focus:border-indigo-500 focus:ring-1 focus:ring-indigo-500 outline-none"
                  />
                </div>
                <div className="sm:col-span-2">
                  <label htmlFor="checkout-street" className="block text-gray-600 mb-1">
                    Street Address
                  </label>
                  <input
                    id="checkout-street"
                    type="text"
                    value={address.street}
                    onChange={(e) => setAddress({ ...address, street: e.target.value })}
                    placeholder="House / Flat, Street, Area"
                    maxLength={250}
                    required
                    className="w-full border border-gray-300 rounded-lg px-2.5 py-1.5 focus:border-indigo-500 focus:ring-1 focus:ring-indigo-500 outline-none"
                  />
                </div>
                <div>
                  <label htmlFor="checkout-city" className="block text-gray-600 mb-1">
                    City, State
                  </label>
                  <input
                    id="checkout-city"
                    type="text"
                    value={address.city}
                    onChange={(e) => setAddress({ ...address, city: e.target.value })}
                    placeholder="City, State"
                    maxLength={120}
                    required
                    className="w-full border border-gray-300 rounded-lg px-2.5 py-1.5 focus:border-indigo-500 focus:ring-1 focus:ring-indigo-500 outline-none"
                  />
                </div>
                <div>
                  <label htmlFor="checkout-pincode" className="block text-gray-600 mb-1">
                    Pin Code
                  </label>
                  <input
                    id="checkout-pincode"
                    type="text"
                    value={address.pincode}
                    onChange={(e) => setAddress({ ...address, pincode: e.target.value })}
                    placeholder="Postal / PIN code"
                    maxLength={20}
                    required
                    className="w-full border border-gray-300 rounded-lg px-2.5 py-1.5 focus:border-indigo-500 focus:ring-1 focus:ring-indigo-500 outline-none"
                  />
                </div>
              </div>
            </div>

            <div>
              <h4 className="text-xs font-bold uppercase text-gray-500 tracking-wider mb-2">
                Items Ordered ({items.length})
              </h4>
              <div className="max-h-36 overflow-y-auto border border-gray-200 rounded-lg divide-y divide-gray-100 p-2">
                {items.map((item) => (
                  <div key={item.productId} className="py-1.5 flex justify-between text-xs">
                    <span className="truncate max-w-[280px] text-gray-800">
                      {item.name} <span className="text-gray-400">× {item.quantity}</span>
                    </span>
                    <span className="font-semibold text-gray-900">
                      ₹{((Number(item.price) || 0) * item.quantity).toLocaleString('en-IN')}
                    </span>
                  </div>
                ))}
              </div>
            </div>

            <div className="bg-gray-50 p-3 rounded-lg border border-gray-200 text-xs space-y-1">
              <div className="flex justify-between text-gray-600">
                <span>Items Subtotal:</span>
                <span>{formattedTotal}</span>
              </div>
              <div className="flex justify-between text-emerald-700 font-medium">
                <span>Shipping:</span>
                <span>FREE</span>
              </div>
              <div className="border-t border-gray-200 pt-1.5 flex justify-between text-sm font-bold text-gray-900">
                <span>Total:</span>
                <span className="text-indigo-600">{formattedTotal}</span>
              </div>
            </div>
          </div>

          <div className="p-4 bg-gray-50 border-t border-gray-200 flex justify-end gap-3">
            <button
              type="button"
              onClick={onClose}
              className="px-4 py-2 border border-gray-300 text-gray-700 rounded-lg text-xs font-medium hover:bg-gray-100 transition"
            >
              Cancel
            </button>
            <button
              type="submit"
              disabled={loading || !isAuthenticated}
              className="bg-indigo-600 hover:bg-indigo-700 text-white font-bold py-2 px-6 rounded-lg text-xs flex items-center gap-1.5 shadow-sm transition disabled:opacity-50"
            >
              {loading ? (
                <>
                  <Loader2 size={14} className="animate-spin" />
                  <span>Placing Order...</span>
                </>
              ) : (
                <>
                  <CheckCircle size={14} />
                  <span>Confirm &amp; Place Order</span>
                </>
              )}
            </button>
          </div>
        </form>
      </div>
    </div>
  );
}
