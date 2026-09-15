import React from 'react';
import { Star, ShoppingBag } from 'lucide-react';
import { useCart } from '../context/CartContext';

export default function ProductCard({ product, onSelect }) {
  const { addToCart } = useCart();

  const handleAddToCart = (e) => {
    e.stopPropagation();
    addToCart(product, 1);
  };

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

  return (
    <div
      onClick={() => onSelect(product)}
      className="bg-white rounded-xl border border-gray-200/80 hover:border-indigo-300 hover:shadow-lg transition-all duration-200 flex flex-col cursor-pointer p-4 group"
    >
      {/* Product Image */}
      <div className="w-full h-48 sm:h-52 overflow-hidden flex items-center justify-center p-2 mb-3 relative bg-gray-50/60 rounded-lg">
        <img
          src={product.image || fallbackImage}
          alt={product.name}
          className="max-h-full max-w-full object-contain group-hover:scale-105 transition-transform duration-300"
          onError={(e) => {
            e.target.src = fallbackImage;
          }}
        />
        {product.category && (
          <span className="absolute top-2 left-2 bg-white/90 backdrop-blur-sm text-gray-700 text-[10px] font-semibold px-2 py-0.5 rounded shadow-sm">
            {product.category}
          </span>
        )}
      </div>

      {/* Product Details */}
      <div className="flex-1 flex flex-col justify-between">
        <div>
          <h3 className="text-sm font-semibold text-gray-800 line-clamp-2 leading-snug group-hover:text-indigo-600 transition-colors">
            {product.name}
          </h3>

          <p className="text-xs text-gray-500 mt-1 line-clamp-2">
            {product.description || 'Quality tested genuine product with manufacturer warranty.'}
          </p>

          {/* Rating */}
          <div className="flex items-center gap-1.5 mt-2">
            <span className="bg-emerald-600 text-white text-[11px] font-bold px-1.5 py-0.5 rounded flex items-center gap-0.5">
              {product.rating || 4.5} <Star size={10} fill="white" />
            </span>
            <span className="text-[11px] text-gray-400">
              ({product.reviewsCount || 420})
            </span>
          </div>
        </div>

        {/* Pricing and CTA */}
        <div className="mt-3 pt-3 border-t border-gray-100 flex items-center justify-between">
          <div>
            <div className="flex items-baseline gap-1.5">
              <span className="text-base font-bold text-gray-900">
                {formattedPrice}
              </span>
              <span className="text-xs text-gray-400 line-through">
                {originalPrice}
              </span>
            </div>
            <span className="text-[10px] font-medium text-emerald-600">Save 16%</span>
          </div>

          <button
            onClick={handleAddToCart}
            className="bg-indigo-600 hover:bg-indigo-700 text-white font-medium px-3 py-1.5 rounded-lg text-xs flex items-center gap-1.5 shadow-sm transition"
            title="Add to Cart"
          >
            <ShoppingBag size={13} />
            <span>Add</span>
          </button>
        </div>
      </div>
    </div>
  );
}
