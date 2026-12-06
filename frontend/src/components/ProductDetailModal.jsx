import React, { useState } from 'react';
import { X, ShoppingBag, Zap, Shield, RotateCcw, Truck } from 'lucide-react';
import { useDialog } from '../hooks/useDialog';
import { useCart } from '../context/CartContext';
import { FALLBACK_PRODUCT_IMAGE } from '../utils/placeholderImage';

export default function ProductDetailModal({ product, onClose, onBuyNow }) {
  const dialogRef = useDialog(onClose);
  const [quantity, setQuantity] = useState(1);
  const { addToCart } = useCart();

  if (!product) return null;

  const formattedPrice = new Intl.NumberFormat('en-IN', {
    style: 'currency',
    currency: 'INR',
    maximumFractionDigits: 2,
  }).format(Number(product.price) || 0);

  const handleAddToCart = async () => {
    const ok = await addToCart(product, quantity);
    if (!ok) return;
    onClose();
  };

  const handleBuyNow = async () => {
    const ok = await addToCart(product, quantity);
    if (!ok) return;
    onClose();
    if (onBuyNow) onBuyNow();
  };

  return (
    <div
      ref={dialogRef}
      role="dialog"
      aria-modal="true"
      aria-label="ProductDetail"
      tabIndex={-1}
      className="fixed inset-0 z-50 flex items-center justify-center p-4 bg-black/60 backdrop-blur-sm"
    >
      <div className="bg-white rounded-xl shadow-2xl max-w-3xl w-full overflow-hidden relative max-h-[90vh] flex flex-col">
        <button
          type="button"
          aria-label="Close"
          onClick={onClose}
          className="absolute top-4 right-4 z-10 p-1.5 rounded-full bg-gray-100 hover:bg-gray-200 text-gray-600 transition"
        >
          <X size={20} />
        </button>

        <div className="overflow-y-auto p-6 grid grid-cols-1 md:grid-cols-2 gap-8">
          <div className="flex flex-col items-center justify-between">
            <div className="w-full h-64 sm:h-80 bg-gray-50 rounded-xl p-4 flex items-center justify-center border border-gray-100">
              <img
                src={product.image || FALLBACK_PRODUCT_IMAGE}
                alt={product.name}
                className="max-h-full max-w-full object-contain"
                onError={(e) => {
                  if (e.currentTarget.src !== FALLBACK_PRODUCT_IMAGE) {
                    e.currentTarget.src = FALLBACK_PRODUCT_IMAGE;
                  }
                }}
              />
            </div>

            <div className="flex items-center gap-3 my-4">
              <span className="text-xs font-medium text-gray-700">Quantity:</span>
              <div className="flex items-center border border-gray-300 rounded-lg">
                <button
                  type="button"
                  aria-label="Decrease quantity"
                  onClick={() => setQuantity(Math.max(1, quantity - 1))}
                  className="px-2.5 py-1 text-gray-600 hover:bg-gray-100 rounded-l-lg transition"
                >
                  -
                </button>
                <span className="px-3 py-1 text-xs font-semibold">{quantity}</span>
                <button
                  type="button"
                  aria-label="Increase quantity"
                  onClick={() => setQuantity(Math.min(100, quantity + 1))}
                  className="px-2.5 py-1 text-gray-600 hover:bg-gray-100 rounded-r-lg transition"
                >
                  +
                </button>
              </div>
            </div>

            <div className="grid grid-cols-2 gap-3 w-full">
              <button
                type="button"
                onClick={handleAddToCart}
                className="w-full bg-indigo-600 hover:bg-indigo-700 text-white font-semibold py-2.5 px-4 rounded-lg text-xs flex items-center justify-center gap-2 shadow-sm transition"
              >
                <ShoppingBag size={16} />
                Add to Cart
              </button>
              <button
                type="button"
                onClick={handleBuyNow}
                className="w-full bg-slate-900 hover:bg-slate-800 text-white font-semibold py-2.5 px-4 rounded-lg text-xs flex items-center justify-center gap-2 shadow-sm transition"
              >
                <Zap size={16} />
                Buy Now
              </button>
            </div>
          </div>

          <div className="flex flex-col">
            <div className="text-xs uppercase tracking-wider text-indigo-600 font-bold mb-1">
              {product.category || 'General'}
            </div>

            <h2 className="text-xl font-bold text-gray-900 leading-snug">{product.name}</h2>

            <div className="mt-4 pb-4 border-b border-gray-100">
              <span className="text-2xl font-bold text-gray-900">{formattedPrice}</span>
              <p className="text-xs text-gray-500 mt-1">Inclusive of all taxes</p>
            </div>

            <div className="mt-4 flex-1">
              <h4 className="text-xs font-semibold uppercase tracking-wider text-gray-700 mb-1">
                Description
              </h4>
              <p className="text-xs text-gray-600 leading-relaxed whitespace-pre-line">
                {product.description || 'No description provided for this product.'}
              </p>
            </div>

            <div className="mt-6 pt-4 border-t border-gray-100 grid grid-cols-3 gap-2 text-center text-xs text-gray-600">
              <div className="flex flex-col items-center gap-1">
                <Truck size={18} className="text-indigo-600" />
                <span>Free Delivery</span>
              </div>
              <div className="flex flex-col items-center gap-1">
                <RotateCcw size={18} className="text-indigo-600" />
                <span>Easy Returns</span>
              </div>
              <div className="flex flex-col items-center gap-1">
                <Shield size={18} className="text-indigo-600" />
                <span>Secure Checkout</span>
              </div>
            </div>
          </div>
        </div>
      </div>
    </div>
  );
}
