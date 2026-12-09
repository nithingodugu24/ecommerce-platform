import React, { useState, useEffect, useCallback } from 'react';
import { AuthProvider, useAuth } from './context/AuthContext';
import { CartProvider } from './context/CartContext';
import Navbar from './components/Navbar';
import CategoryBar from './components/CategoryBar';
import ProductCard from './components/ProductCard';
import ProductDetailModal from './components/ProductDetailModal';
import CartDrawer from './components/CartDrawer';
import CheckoutModal from './components/CheckoutModal';
import PaymentModal from './components/PaymentModal';
import OrdersView from './components/OrdersView';
import AuthModal from './components/AuthModal';
import AccountModal from './components/AccountModal';
import AdminPanel from './components/admin/AdminPanel';
import { api } from './api/client';
import { MOCK_PRODUCTS } from './api/mockData';
import { ChevronLeft, ChevronRight, RefreshCw, ShoppingBag, ArrowRight, AlertCircle } from 'lucide-react';

function MainApp() {
  const { user, isAuthenticated } = useAuth();
  const [products, setProducts] = useState([]);
  const [loading, setLoading] = useState(true);
  const [selectedCategory, setSelectedCategory] = useState('All');
  const [searchTerm, setSearchTerm] = useState('');
  const [activeSearch, setActiveSearch] = useState('');
  const [page, setPage] = useState(0);
  const [totalPages, setTotalPages] = useState(1);
  const [useMock, setUseMock] = useState(import.meta.env.VITE_DEMO_MODE === 'true');
  const [catalogError, setCatalogError] = useState('');

  const [selectedProduct, setSelectedProduct] = useState(null);
  const [isAuthOpen, setIsAuthOpen] = useState(false);
  const [isAccountOpen, setIsAccountOpen] = useState(false);
  const [isAdminOpen, setIsAdminOpen] = useState(false);
  const [isOrdersOpen, setIsOrdersOpen] = useState(false);
  const [isCheckoutOpen, setIsCheckoutOpen] = useState(false);
  const [activePaymentOrder, setActivePaymentOrder] = useState(null);
  const [reloadTick, setReloadTick] = useState(0);

  // Reset user-scoped overlays on sign-out or account switch
  useEffect(() => {
    setIsCheckoutOpen(false);
    setActivePaymentOrder(null);
    setIsAdminOpen(false);
    setIsAccountOpen(false);
    if (!isAuthenticated) {
      setIsOrdersOpen(false);
    }
  }, [user?.userId, isAuthenticated]);

  // Debounce search input while preserving instant Enter submit
  useEffect(() => {
    const timer = setTimeout(() => {
      setActiveSearch(searchTerm.trim());
      setPage(0);
    }, 300);
    return () => clearTimeout(timer);
  }, [searchTerm]);

  useEffect(() => {
    const controller = new AbortController();
    let active = true;

    const loadCatalog = async () => {
      setLoading(true);
      setCatalogError('');

      if (!useMock) {
        try {
          const res = activeSearch
            ? await api.products.search(activeSearch, page, 8, selectedCategory, {
                signal: controller.signal,
              })
            : await api.products.getAll(page, 8, selectedCategory, {
                signal: controller.signal,
              });

          if (!active) return;
          if (res && Array.isArray(res.content)) {
            setProducts(res.content);
            setTotalPages(Math.max(1, res.totalPages || 1));
            setLoading(false);
            return;
          }
          setProducts([]);
          setTotalPages(1);
        } catch (err) {
          if (!active || err.name === 'AbortError') return;
          setCatalogError(err.message || 'Catalog temporarily unavailable. Please retry.');
          setProducts([]);
          setTotalPages(1);
        } finally {
          if (active) setLoading(false);
        }
        return;
      }

      let filtered = [...MOCK_PRODUCTS];
      if (selectedCategory !== 'All') {
        filtered = filtered.filter(
          (p) => p.category.toLowerCase() === selectedCategory.toLowerCase()
        );
      }
      if (activeSearch) {
        filtered = filtered.filter(
          (p) =>
            p.name.toLowerCase().includes(activeSearch.toLowerCase()) ||
            p.description?.toLowerCase().includes(activeSearch.toLowerCase())
        );
      }

      if (active) {
        setProducts(filtered);
        setTotalPages(1);
        setLoading(false);
      }
    };

    loadCatalog();
    return () => {
      active = false;
      controller.abort();
    };
  }, [page, activeSearch, selectedCategory, useMock, reloadTick]);

  const reloadProducts = useCallback(() => {
    setReloadTick((n) => n + 1);
  }, []);

  const handleSearch = (term) => {
    setActiveSearch(term.trim());
    setPage(0);
    setIsOrdersOpen(false);
    setIsAdminOpen(false);
  };

  const handleCategorySelect = (category) => {
    setSelectedCategory(category);
    setPage(0);
  };

  const handleResetFilters = () => {
    setSelectedCategory('All');
    setSearchTerm('');
    setActiveSearch('');
    setPage(0);
  };

  const handleOrderPlaced = (createdOrder) => {
    setIsCheckoutOpen(false);
    setActivePaymentOrder(createdOrder);
  };

  return (
    <div className="min-h-screen flex flex-col bg-gray-50/50">
      <Navbar
        searchTerm={searchTerm}
        setSearchTerm={setSearchTerm}
        onSearch={handleSearch}
        onOpenAuth={() => setIsAuthOpen(true)}
        onOpenAccount={() => setIsAccountOpen(true)}
        onOpenOrders={() => {
          setIsAdminOpen(false);
          setIsOrdersOpen(true);
        }}
        onOpenAdmin={() => {
          setIsOrdersOpen(false);
          setIsAdminOpen(true);
        }}
        useMock={useMock}
        setUseMock={setUseMock}
      />

      {catalogError && (
        <div
          role="alert"
          className="max-w-7xl w-full mx-auto px-4 pt-4"
        >
          <div className="bg-red-50 border border-red-200 text-red-700 px-4 py-3 rounded-xl text-xs flex items-center justify-between gap-3">
            <div className="flex items-center gap-2">
              <AlertCircle size={16} className="shrink-0" />
              <span>{catalogError}</span>
            </div>
            <button
              type="button"
              onClick={reloadProducts}
              className="font-semibold text-red-700 hover:text-red-900 underline shrink-0"
            >
              Retry
            </button>
          </div>
        </div>
      )}

      {isAdminOpen ? (
        <main className="flex-1">
          <AdminPanel
            onBackToStorefront={() => setIsAdminOpen(false)}
            onCatalogMutated={reloadProducts}
            onOpenAuth={() => setIsAuthOpen(true)}
          />
        </main>
      ) : isOrdersOpen ? (
        <main className="flex-1">
          <OrdersView
            onPay={setActivePaymentOrder}
            onBackToShopping={() => setIsOrdersOpen(false)}
            onOpenAuth={() => setIsAuthOpen(true)}
          />
        </main>
      ) : (
        <main className="flex-1 max-w-7xl w-full mx-auto px-4 py-4">
          <CategoryBar
            selectedCategory={selectedCategory}
            onSelectCategory={handleCategorySelect}
          />

          <div className="mb-6 rounded-2xl bg-slate-900 text-white p-8 shadow-sm flex flex-col md:flex-row items-center justify-between relative overflow-hidden border border-slate-800">
            <div className="z-10 space-y-3">
              <span className="inline-flex items-center gap-1.5 bg-indigo-500/20 border border-indigo-400/30 text-indigo-300 font-semibold text-xs px-3 py-1 rounded-full">
                Featured Collection
              </span>
              <h1 className="text-2xl sm:text-3xl font-bold tracking-tight">
                Quality Products at Great Prices
              </h1>
              <p className="text-xs text-gray-400 max-w-md leading-relaxed">
                Explore electronics, apparel, home essentials, and accessories with real-time stock
                reservation and secure checkout.
              </p>
              <div className="pt-1 flex items-center gap-3">
                <button
                  type="button"
                  onClick={handleResetFilters}
                  className="bg-indigo-600 hover:bg-indigo-700 text-white font-medium text-xs px-4 py-2 rounded-lg transition flex items-center gap-1.5 shadow-sm"
                >
                  <span>Explore Catalog</span>
                  <ArrowRight size={13} />
                </button>
              </div>
            </div>

            <div className="mt-6 md:mt-0 z-10 flex items-center gap-4">
              <div className="bg-slate-800/80 backdrop-blur-md border border-slate-700/60 p-4 rounded-xl text-center">
                <span className="block text-2xl font-bold text-indigo-400">Free</span>
                <span className="text-[11px] text-gray-400">Standard Delivery</span>
              </div>
            </div>

            <div className="absolute -right-16 -bottom-16 w-64 h-64 bg-indigo-600/10 rounded-full blur-3xl pointer-events-none" />
          </div>

          <div className="bg-white p-6 rounded-xl shadow-sm border border-gray-200">
            <div className="flex flex-wrap items-center justify-between gap-3 pb-4 mb-4 border-b border-gray-100">
              <div>
                <h2 className="text-base font-bold text-gray-900">
                  {selectedCategory === 'All' ? 'All Products' : selectedCategory}
                  {activeSearch && (
                    <span className="text-gray-500 font-normal">
                      {' '}
                      — Results for &ldquo;{activeSearch}&rdquo;
                    </span>
                  )}
                </h2>
                <span className="text-xs text-gray-500">
                  Showing {products.length} {products.length === 1 ? 'product' : 'products'}
                  {useMock ? ' (Demo Catalog)' : ''}
                </span>
              </div>

              <button
                type="button"
                aria-label="Reload products"
                onClick={reloadProducts}
                className="p-1.5 rounded-lg hover:bg-gray-100 text-gray-600 transition"
                title="Reload Products"
              >
                <RefreshCw size={15} className={loading ? 'animate-spin' : ''} />
              </button>
            </div>

            {loading ? (
              <div className="grid grid-cols-2 sm:grid-cols-3 lg:grid-cols-4 gap-4 py-8">
                {[1, 2, 3, 4, 5, 6, 7, 8].map((n) => (
                  <div key={n} className="border border-gray-100 rounded-xl p-4 animate-pulse">
                    <div className="bg-gray-200 h-40 rounded-lg mb-3" />
                    <div className="bg-gray-200 h-4 rounded w-3/4 mb-2" />
                    <div className="bg-gray-200 h-4 rounded w-1/2" />
                  </div>
                ))}
              </div>
            ) : products.length === 0 ? (
              <div className="text-center py-16 text-gray-500">
                <ShoppingBag size={48} className="text-gray-300 mx-auto mb-2" />
                <p className="text-sm font-semibold text-gray-800">No products found</p>
                <p className="text-xs text-gray-400 mt-1">
                  Try a different search term or browse another category.
                </p>
                <button
                  type="button"
                  onClick={handleResetFilters}
                  className="mt-4 bg-indigo-600 text-white text-xs px-4 py-2 rounded-lg font-medium shadow-sm hover:bg-indigo-700 transition"
                >
                  Reset Filters
                </button>
              </div>
            ) : (
              <div className="grid grid-cols-2 sm:grid-cols-3 lg:grid-cols-4 gap-4">
                {products.map((product) => (
                  <ProductCard
                    key={product.productId}
                    product={product}
                    onSelect={(p) => setSelectedProduct(p)}
                  />
                ))}
              </div>
            )}

            {totalPages > 1 && (
              <div className="flex items-center justify-center gap-3 pt-6 mt-6 border-t border-gray-100 text-xs">
                <button
                  type="button"
                  onClick={() => setPage(Math.max(0, page - 1))}
                  disabled={page === 0}
                  className="flex items-center gap-1 px-3 py-1.5 border border-gray-300 rounded-lg font-medium text-gray-700 hover:bg-gray-50 disabled:opacity-40 transition"
                >
                  <ChevronLeft size={14} />
                  <span>Previous</span>
                </button>

                <span className="font-medium text-gray-600">
                  Page {page + 1} of {totalPages}
                </span>

                <button
                  type="button"
                  onClick={() => setPage(Math.min(totalPages - 1, page + 1))}
                  disabled={page >= totalPages - 1}
                  className="flex items-center gap-1 px-3 py-1.5 border border-gray-300 rounded-lg font-medium text-gray-700 hover:bg-gray-50 disabled:opacity-40 transition"
                >
                  <span>Next</span>
                  <ChevronRight size={14} />
                </button>
              </div>
            )}
          </div>
        </main>
      )}

      <CartDrawer onProceedToCheckout={() => setIsCheckoutOpen(true)} />

      {selectedProduct && (
        <ProductDetailModal
          product={selectedProduct}
          onClose={() => setSelectedProduct(null)}
          onBuyNow={() => setIsCheckoutOpen(true)}
        />
      )}

      {isCheckoutOpen && (
        <CheckoutModal
          onClose={() => setIsCheckoutOpen(false)}
          onOrderPlaced={handleOrderPlaced}
          onRequireAuth={() => setIsAuthOpen(true)}
        />
      )}

      {activePaymentOrder && (
        <PaymentModal
          order={activePaymentOrder}
          onClose={() => setActivePaymentOrder(null)}
          onViewOrders={() => {
            setActivePaymentOrder(null);
            setIsOrdersOpen(true);
          }}
        />
      )}

      {isAuthOpen && <AuthModal onClose={() => setIsAuthOpen(false)} />}

      {isAccountOpen && (
        <AccountModal
          onClose={() => setIsAccountOpen(false)}
          onPasswordChanged={() => {
            setIsAccountOpen(false);
            setIsAuthOpen(true);
          }}
        />
      )}

      <footer className="bg-slate-900 text-gray-400 text-xs mt-12 py-8 border-t border-slate-800">
        <div className="max-w-7xl mx-auto px-4 grid grid-cols-1 md:grid-cols-3 gap-6">
          <div>
            <h4 className="text-gray-200 font-bold uppercase mb-2">ShopHub</h4>
            <p className="text-[11px] leading-relaxed text-gray-400">
              Online storefront with authoritative pricing, inventory reservation, and tracked
              checkout.
            </p>
          </div>

          <div>
            <h4 className="text-gray-200 font-bold uppercase mb-2">Customer Care</h4>
            <ul className="space-y-1 text-[11px] text-gray-400">
              <li>Free standard delivery on all orders</li>
              <li>Real-time order tracking and cancellation</li>
              <li>Secure test-mode card checkout</li>
            </ul>
          </div>

          <div>
            <h4 className="text-gray-200 font-bold uppercase mb-2">Account</h4>
            <ul className="space-y-1 text-[11px] text-gray-400">
              <li>Persistent server-synced shopping cart</li>
              <li>Order history with delivery snapshots</li>
              <li>Session security &amp; password management</li>
            </ul>
          </div>
        </div>

        <div className="max-w-7xl mx-auto px-4 mt-8 pt-4 border-t border-slate-800 flex justify-between items-center text-[11px] text-gray-500">
          <span>© 2026 ShopHub Commerce.</span>
          <span>All rights reserved.</span>
        </div>
      </footer>
    </div>
  );
}

export default function App() {
  return (
    <AuthProvider>
      <CartProvider>
        <MainApp />
      </CartProvider>
    </AuthProvider>
  );
}
