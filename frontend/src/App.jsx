import React, { useState, useEffect } from 'react';
import { AuthProvider } from './context/AuthContext';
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
import AdminModal from './components/AdminModal';
import { api } from './api/client';
import { MOCK_PRODUCTS } from './api/mockData';
import { ChevronLeft, ChevronRight, RefreshCw, ShoppingBag, ArrowRight } from 'lucide-react';

function MainApp() {
  const [products, setProducts] = useState([]);
  const [loading, setLoading] = useState(true);
  const [selectedCategory, setSelectedCategory] = useState('All');
  const [searchTerm, setSearchTerm] = useState('');
  const [activeSearch, setActiveSearch] = useState('');
  const [page, setPage] = useState(0);
  const [totalPages, setTotalPages] = useState(1);
  const [backendOnline, setBackendOnline] = useState(false);
  const [useMock, setUseMock] = useState(import.meta.env.VITE_DEMO_MODE === 'true');
  const [catalogError, setCatalogError] = useState('');

  // Modals & views
  const [selectedProduct, setSelectedProduct] = useState(null);
  const [isAuthOpen, setIsAuthOpen] = useState(false);
  const [isAdminOpen, setIsAdminOpen] = useState(false);
  const [isOrdersOpen, setIsOrdersOpen] = useState(false);
  const [isCheckoutOpen, setIsCheckoutOpen] = useState(false);
  const [activePaymentOrder, setActivePaymentOrder] = useState(null);

  // Check backend gateway status on port 8080
  useEffect(() => {
    checkBackend();
    const interval = setInterval(checkBackend, 15000);
    return () => clearInterval(interval);
  }, []);

  const checkBackend = async () => {
    const isUp = await api.checkGateway();
    setBackendOnline(isUp);
  };

  // Fetch products
  useEffect(() => {
    loadProducts();
  }, [page, activeSearch, selectedCategory, backendOnline, useMock]);

  const loadProducts = async () => {
    setLoading(true);

    setCatalogError('');
    if (!useMock) {
      try {
        let res;
        if (activeSearch.trim()) {
          res = await api.products.search(activeSearch.trim(), page, 8, selectedCategory);
        } else {
          res = await api.products.getAll(page, 8, selectedCategory);
        }

        if (res && Array.isArray(res.content)) {
          let items = res.content;
          if (selectedCategory !== 'All') {
            items = items.filter(
              (p) => p.category?.toLowerCase() === selectedCategory.toLowerCase()
            );
          }
          setProducts(items);
          setTotalPages(res.totalPages || 1);
          setLoading(false);
          return;
        }
      } catch (err) {
        setCatalogError(err.message || 'Catalog unavailable. Please retry.');
      }
    }

    if (!useMock) { setProducts([]); setTotalPages(1); setLoading(false); return; }
    // Explicit demo catalog
    let filtered = [...MOCK_PRODUCTS];
    if (selectedCategory !== 'All') {
      filtered = filtered.filter(
        (p) => p.category.toLowerCase() === selectedCategory.toLowerCase()
      );
    }
    if (activeSearch.trim()) {
      filtered = filtered.filter(
        (p) =>
          p.name.toLowerCase().includes(activeSearch.toLowerCase()) ||
          p.description?.toLowerCase().includes(activeSearch.toLowerCase())
      );
    }

    setProducts(filtered);
    setTotalPages(1);
    setLoading(false);
  };

  const handleSearch = (term) => {
    setActiveSearch(term);
    setPage(0);
  };

  const handleCategorySelect = (category) => {
    setSelectedCategory(category);
    setPage(0);
  };

  const handleOrderPlaced = (createdOrder) => {
    setIsCheckoutOpen(false);
    setActivePaymentOrder(createdOrder);
  };

  return (
    <div className="min-h-screen flex flex-col bg-gray-50/50">
      {/* Navbar */}
      <Navbar
        searchTerm={searchTerm}
        setSearchTerm={setSearchTerm}
        onSearch={handleSearch}
        onOpenAuth={() => setIsAuthOpen(true)}
        onOpenOrders={() => setIsOrdersOpen(true)}
        onOpenAdmin={() => setIsAdminOpen(true)}
        backendOnline={backendOnline}
        useMock={useMock}
        setUseMock={setUseMock}
      />

      {catalogError && <p role="alert" className="p-4 text-red-700">{catalogError}</p>}
      {/* Main content area */}
      {isOrdersOpen ? (
        <main className="flex-1">
          <OrdersView
            onPay={setActivePaymentOrder}
            onBackToShopping={() => setIsOrdersOpen(false)}
            onOpenAuth={() => setIsAuthOpen(true)}
          />
        </main>
      ) : (
        <main className="flex-1 max-w-7xl w-full mx-auto px-4 py-4">
          {/* Category Bar */}
          <CategoryBar
            selectedCategory={selectedCategory}
            onSelectCategory={handleCategorySelect}
          />

          {/* Hero Banner */}
          <div className="mb-6 rounded-2xl bg-slate-900 text-white p-8 shadow-sm flex flex-col md:flex-row items-center justify-between relative overflow-hidden border border-slate-800">
            <div className="z-10 space-y-3">
              <span className="inline-flex items-center gap-1.5 bg-indigo-500/20 border border-indigo-400/30 text-indigo-300 font-semibold text-xs px-3 py-1 rounded-full">
                Featured Collection
              </span>
              <h1 className="text-2xl sm:text-3xl font-bold tracking-tight">
                Quality Products at Great Prices
              </h1>
              <p className="text-xs text-gray-400 max-w-md leading-relaxed">
                Discover top-tier electronics, mobile devices, apparel, and lifestyle accessories.
              </p>
              <div className="pt-1 flex items-center gap-3">
                <button
                  onClick={() => { setSelectedCategory('All'); setActiveSearch(''); }}
                  className="bg-indigo-600 hover:bg-indigo-700 text-white font-medium text-xs px-4 py-2 rounded-lg transition flex items-center gap-1.5 shadow-sm"
                >
                  <span>Explore Catalog</span>
                  <ArrowRight size={13} />
                </button>
              </div>
            </div>

            <div className="mt-6 md:mt-0 z-10 flex items-center gap-4">
              <div className="bg-slate-800/80 backdrop-blur-md border border-slate-700/60 p-4 rounded-xl text-center">
                <span className="block text-2xl font-bold text-indigo-400">₹499+</span>
                <span className="text-[11px] text-gray-400">Starting Deals</span>
              </div>
            </div>

            {/* Subtle background glow */}
            <div className="absolute -right-16 -bottom-16 w-64 h-64 bg-indigo-600/10 rounded-full blur-3xl pointer-events-none" />
          </div>

          {/* Catalog Section */}
          <div className="bg-white p-6 rounded-xl shadow-sm border border-gray-200">
            {/* Section Header */}
            <div className="flex flex-wrap items-center justify-between gap-3 pb-4 mb-4 border-b border-gray-100">
              <div>
                <h2 className="text-base font-bold text-gray-900">
                  {selectedCategory === 'All' ? 'All Products' : `${selectedCategory}`}
                  {activeSearch && <span className="text-gray-500 font-normal"> — Search results for "{activeSearch}"</span>}
                </h2>
                <span className="text-xs text-gray-500">
                  Showing {products.length} products {backendOnline && !useMock ? '(Live from API Gateway on port 8080)' : '(Demo Catalog)'}
                </span>
              </div>

              <div className="flex items-center gap-2">
                <button
                  onClick={loadProducts}
                  className="p-1.5 rounded-lg hover:bg-gray-100 text-gray-600 transition"
                  title="Reload Products"
                >
                  <RefreshCw size={15} className={loading ? 'animate-spin' : ''} />
                </button>
              </div>
            </div>

            {/* Product Grid */}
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
                <p className="text-xs text-gray-400 mt-1">Try a different search query or select another category.</p>
                <button
                  onClick={() => { setActiveSearch(''); setSearchTerm(''); setSelectedCategory('All'); }}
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

            {/* Pagination */}
            {totalPages > 1 && (
              <div className="flex items-center justify-center gap-3 pt-6 mt-6 border-t border-gray-100 text-xs">
                <button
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

      {/* Cart Drawer */}
      <CartDrawer
        onProceedToCheckout={() => setIsCheckoutOpen(true)}
      />

      {/* Product Detail Modal */}
      {selectedProduct && (
        <ProductDetailModal
          product={selectedProduct}
          onClose={() => setSelectedProduct(null)}
          onBuyNow={() => setIsCheckoutOpen(true)}
        />
      )}

      {/* Checkout Modal */}
      {isCheckoutOpen && (
        <CheckoutModal
          onClose={() => setIsCheckoutOpen(false)}
          onOrderPlaced={handleOrderPlaced}
          onRequireAuth={() => setIsAuthOpen(true)}
        />
      )}

      {/* Payment Gateway Modal */}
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

      {/* Auth Modal */}
      {isAuthOpen && (
        <AuthModal
          onClose={() => setIsAuthOpen(false)}
        />
      )}

      {/* Admin Modal */}
      {isAdminOpen && (
        <AdminModal
          onClose={() => setIsAdminOpen(false)}
          onProductCreated={() => loadProducts()}
          onOpenAuth={() => setIsAuthOpen(true)}
        />
      )}

      {/* Footer */}
      <footer className="bg-slate-900 text-gray-400 text-xs mt-12 py-8 border-t border-slate-800">
        <div className="max-w-7xl mx-auto px-4 grid grid-cols-1 md:grid-cols-4 gap-6">
          <div>
            <h4 className="text-gray-200 font-bold uppercase mb-2">ShopHub Store</h4>
            <p className="text-[11px] leading-relaxed text-gray-400">
              Clean and responsive frontend for testing and managing the e-commerce microservices backend.
            </p>
          </div>

          <div>
            <h4 className="text-gray-200 font-bold uppercase mb-2">Microservices</h4>
            <ul className="space-y-1 text-[11px] text-gray-400">
              <li>• API Gateway: Port 8080</li>
              <li>• Auth Service: Port 8000</li>
              <li>• Product Service: Port 8001</li>
              <li>• Order Service: Port 8002</li>
              <li>• Inventory Service: Port 8003</li>
              <li>• Payment Service: Port 8004</li>
            </ul>
          </div>

          <div>
            <h4 className="text-gray-200 font-bold uppercase mb-2">Architecture</h4>
            <ul className="space-y-1 text-[11px] text-gray-400">
              <li>• Apache Kafka Event Messaging</li>
              <li>• Redis Caching & PostgreSQL</li>
              <li>• Eureka Service Discovery</li>
              <li>• Distributed Tracing & Logging</li>
            </ul>
          </div>

          <div>
            <h4 className="text-gray-200 font-bold uppercase mb-2">API Connection</h4>
            <div className="space-y-1.5 text-[11px]">
              <div className="flex items-center gap-2">
                <span className={`w-2 h-2 rounded-full ${backendOnline ? 'bg-emerald-400' : 'bg-amber-400'}`} />
                <span className="text-gray-300">
                  Gateway: {backendOnline ? 'Online (Port 8080)' : 'Offline (Mock Active)'}
                </span>
              </div>
              <p className="text-gray-500">
                Target Gateway: <code className="text-indigo-400">http://localhost:8080</code>
              </p>
            </div>
          </div>
        </div>

        <div className="max-w-7xl mx-auto px-4 mt-8 pt-4 border-t border-slate-800 flex justify-between items-center text-[11px] text-gray-500">
          <span>© 2026 E-Commerce Platform.</span>
          <span>React + Vite + Tailwind CSS</span>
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
