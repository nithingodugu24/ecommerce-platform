import React, { useState } from 'react';
import { X, Star, ShoppingBag, Zap, Shield, RotateCcw, Truck } from 'lucide-react';
import { useCart } from '../context/CartContext';

export default function ProductDetailModal({ product, onClose, onBuyNow }) {
  const [quantity, setQuantity] = useState(1);
  const { addToCart } = useCart();

  if (!product) return null;

  const formattedPrice = new Intl.NumberFormat('en-IN', {
    style: 'currency',
    currency: 'INR',
    maximumFractionDigits: 0,
  }).format(product.price);

  const originalPrice = new Intl.NumberFormat('en-IN', {
    style: 'currency',
    currency: 'INR',
    maximumFractionDigits: 0,
  }).format(product.price * 1.2);

  const fallbackImage = 'https://images.unsplash.com/photo-1523275335684-37898b6baf30?w=500&auto=format&fit=crop&q=60';

  const handleAddToCart = () => {
    addToCart(product, quantity);
    onClose();
  };

  const handleBuyNow = () => {
    addToCart(product, quantity);
    onClose();
    if (onBuyNow) onBuyNow();
  };

  return (
    <div className="fixed inset-0 z-50 flex items-center justify-center p-4 bg-black/60 backdrop-blur-sm animate-fade-in">
      <div className="bg-white rounded-xl shadow-2xl max-w-3xl w-full overflow-hidden relative max-h-[90vh] flex flex-col">
        {/* Close Button */}
        <button
          onClick={onClose}
          className="absolute top-4 right-4 z-10 p-1.5 rounded-full bg-gray-100 hover:bg-gray-200 text-gray-600 transition"
        >
          <X size={20} />
        </button>

        <div className="overflow-y-auto p-6 grid grid-cols-1 md:grid-cols-2 gap-8">
          {/* Left: Image & Action buttons */}
          <div className="flex flex-col items-center justify-between">
            <div className="w-full h-64 sm:h-80 bg-gray-50 rounded-xl p-4 flex items-center justify-center border border-gray-100">
              <img
                src={product.image || fallbackImage}
                alt={product.name}
                className="max-h-full max-w-full object-contain"
                onError={(e) => {
                  e.target.src = fallbackImage;
                }}
              />
            </div>

            {/* Quantity Selector */}
            <div className="flex items-center gap-3 my-4">
              <span className="text-xs font-medium text-gray-700">Quantity:</span>
              <div className="flex items-center border border-gray-300 rounded-lg">
                <button
                  onClick={() => setQuantity(Math.max(1, quantity - 1))}
                  className="px-2.5 py-1 text-gray-600 hover:bg-gray-100 rounded-l-lg transition"
                >
                  -
                </button>
                <span className="px-3 py-1 text-xs font-semibold">{quantity}</span>
                <button
                  onClick={() => setQuantity(quantity + 1)}
                  className="px-2.5 py-1 text-gray-600 hover:bg-gray-100 rounded-r-lg transition"
                >
                  +
                </button>
              </div>
            </div>

            <div className="grid grid-cols-2 gap-3 w-full">
              <button
                onClick={handleAddToCart}
                className="w-full bg-indigo-600 hover:bg-indigo-700 text-white font-semibold py-2.5 px-4 rounded-lg text-xs flex items-center justify-center gap-2 shadow-sm transition"
              >
                <ShoppingBag size={16} />
                Add to Cart
              </button>
              <button
                onClick={handleBuyNow}
                className="w-full bg-slate-900 hover:bg-slate-800 text-white font-semibold py-2.5 px-4 rounded-lg text-xs flex items-center justify-center gap-2 shadow-sm transition"
              >
                <Zap size={16} />
                Buy Now
              </button>
            </div>
          </div>

          {/* Right: Details & specs */}
          <div className="flex flex-col">
            <div className="text-xs uppercase tracking-wider text-indigo-600 font-bold mb-1">
              {product.category || 'General'}
            </div>

            <h2 className="text-xl font-bold text-gray-900 leading-snug">
              {product.name}
            </h2>

            {/* Rating */}
            <div className="flex items-center gap-2 mt-2">
              <span className="bg-emerald-600 text-white text-xs font-bold px-2 py-0.5 rounded flex items-center gap-1">
                {product.rating || 4.5} <Star size={11} fill="white" />
              </span>
              <span className="text-xs text-gray-500">
                {product.reviewsCount || 420} Reviews
              </span>
            </div>

            {/* Pricing */}
            <div className="mt-4 pb-4 border-b border-gray-100">
              <div className="flex items-baseline gap-3">
                <span className="text-2xl font-bold text-gray-900">{formattedPrice}</span>
                <span className="text-sm text-gray-400 line-through">{originalPrice}</span>
                <span className="text-xs font-semibold text-emerald-600">Save 16%</span>
              </div>
              <p className="text-xs text-gray-500 mt-1">Inclusive of all taxes</p>
            </div>

            {/* Description */}
            <div className="mt-4">
              <h4 className="text-xs font-semibold uppercase tracking-wider text-gray-700 mb-1">Description</h4>
              <p className="text-xs text-gray-600 leading-relaxed whitespace-pre-line">
                {product.description || 'No detailed description provided.'}
              </p>
            </div>

            {/* Backend metadata badge */}
            <div className="mt-4 p-3 bg-gray-50 rounded-lg border border-gray-200 text-xs text-gray-600 space-y-1">
              <div><span className="font-semibold text-gray-700">Product ID:</span> <code className="text-gray-800 bg-white px-1.5 py-0.5 rounded border border-gray-200 text-[11px]">{product.productId}</code></div>
              <div><span className="font-semibold text-gray-700">Status:</span> <span className="text-emerald-700 font-medium">In Stock</span></div>
            </div>

            {/* Value perks */}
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
