import React, { useState } from 'react';
import { ShoppingBag, Search, User, Package, ShieldCheck, LogOut, ChevronDown } from 'lucide-react';
import { useAuth } from '../context/AuthContext';
import { useCart } from '../context/CartContext';

export default function Navbar({
  searchTerm,
  setSearchTerm,
  onSearch,
  onOpenAuth,
  onOpenOrders,
  onOpenAdmin,
  backendOnline,
  useMock,
  setUseMock,
}) {
  const { user, isAuthenticated, isAdmin, logout } = useAuth();
  const { totalItems, setIsCartOpen } = useCart();
  const [userDropdown, setUserDropdown] = useState(false);

  const handleSearchSubmit = (e) => {
    e.preventDefault();
    onSearch(searchTerm);
  };

  return (
    <nav className="bg-slate-900 text-white sticky top-0 z-40 shadow border-b border-slate-800">
      <div className="max-w-7xl mx-auto px-4 sm:px-6 lg:px-8">
        <div className="flex flex-wrap md:flex-nowrap items-center justify-between min-h-16 gap-2 py-2">
          {/* Logo */}
          <div
            className="flex items-center gap-2.5 cursor-pointer select-none"
            onClick={() => { setSearchTerm(''); onSearch(''); }}
          >
            <div className="w-9 h-9 rounded-lg bg-indigo-600 flex items-center justify-center text-white shadow">
              <ShoppingBag size={20} />
            </div>
            <div className="flex flex-col">
              <span className="text-lg font-bold tracking-tight text-white leading-tight">
                Shop<span className="text-indigo-400">Hub</span>
              </span>
              <span className="text-[10px] text-gray-400 tracking-wider uppercase font-medium">
                Storefront
              </span>
            </div>
          </div>

          {/* Search Bar */}
          <form onSubmit={handleSearchSubmit} className="order-3 md:order-none w-full md:w-auto md:flex-1 max-w-xl relative">
            <div className="relative">
              <input
                type="text"
                placeholder="Search products by name or category..."
                value={searchTerm}
                onChange={(e) => setSearchTerm(e.target.value)}
                className="w-full pl-3.5 pr-10 py-2 rounded-lg bg-slate-800 border border-slate-700 text-gray-100 text-sm focus:outline-none focus:border-indigo-500 focus:ring-1 focus:ring-indigo-500 transition placeholder-gray-400"
              />
              <button
                type="submit"
                className="absolute right-2 top-1/2 -translate-y-1/2 text-gray-400 hover:text-indigo-400 p-1 transition"
                title="Search"
              >
                <Search size={18} />
              </button>
            </div>
          </form>

          {/* Right Navigation & Actions */}
          <div className="flex items-center gap-1 sm:gap-4 shrink-0">
            {/* Backend Status Indicator (Port 8080) */}
            <button
              onClick={() => setUseMock(!useMock)}
              className={`hidden md:flex items-center gap-1.5 px-2.5 py-1 rounded-full text-xs font-medium transition ${
                backendOnline && !useMock
                  ? 'bg-emerald-950/80 text-emerald-400 border border-emerald-800 hover:bg-emerald-900/60'
                  : 'bg-amber-950/80 text-amber-400 border border-amber-800 hover:bg-amber-900/60'
              }`}
              title={
                backendOnline
                  ? useMock
                    ? 'Using Mock Data (Click to switch to Live Gateway API)'
                    : 'API Gateway Connected on port 8080'
                  : 'Store unavailable. Click to view the demo catalog.'
              }
            >
              <span className={`w-2 h-2 rounded-full ${backendOnline && !useMock ? 'bg-emerald-400 animate-pulse' : 'bg-amber-400'}`} />
              <span>{backendOnline && !useMock ? 'Gateway Live (8080)' : useMock ? 'Demo catalog' : 'Store offline'}</span>
            </button>

            {/* Auth / Account */}
            {isAuthenticated ? (
              <div className="relative">
                <button
                  onClick={() => setUserDropdown(!userDropdown)}
                  className="flex items-center gap-1.5 text-gray-200 hover:text-white text-sm py-1.5 px-2.5 rounded-lg hover:bg-slate-800 transition"
                >
                  <User size={17} className="text-indigo-400" />
                  <span className="max-w-[65px] sm:max-w-[110px] truncate text-xs font-medium">{user?.email?.split('@')[0]}</span>
                  <ChevronDown size={14} />
                </button>

                {userDropdown && (
                  <div
                    className="absolute right-0 mt-2 w-52 bg-white text-gray-800 rounded-lg shadow-xl py-2 z-50 border border-gray-100"
                    onMouseLeave={() => setUserDropdown(false)}
                  >
                    <div className="px-4 py-2 border-b border-gray-100">
                      <p className="text-xs text-gray-500">Signed in as</p>
                      <p className="text-sm font-semibold truncate">{user?.email}</p>
                      <span className="inline-block mt-1 px-2 py-0.5 text-[10px] font-bold bg-indigo-50 text-indigo-700 rounded">
                        {user?.role || 'CUSTOMER'}
                      </span>
                    </div>

                    <button
                      onClick={() => {
                        setUserDropdown(false);
                        onOpenOrders();
                      }}
                      className="w-full text-left px-4 py-2 text-sm hover:bg-gray-50 flex items-center gap-2"
                    >
                      <Package size={16} className="text-indigo-600" />
                      My Orders
                    </button>

                    {isAdmin && (
                      <button
                        onClick={() => {
                          setUserDropdown(false);
                          onOpenAdmin();
                        }}
                        className="w-full text-left px-4 py-2 text-sm hover:bg-gray-50 flex items-center gap-2 text-purple-700 font-medium"
                      >
                        <ShieldCheck size={16} />
                        Admin Console
                      </button>
                    )}

                    <div className="border-t border-gray-100 my-1" />

                    <button
                      onClick={() => {
                        setUserDropdown(false);
                        logout();
                      }}
                      className="w-full text-left px-4 py-2 text-sm hover:bg-red-50 text-red-600 flex items-center gap-2"
                    >
                      <LogOut size={16} />
                      Logout
                    </button>
                  </div>
                )}
              </div>
            ) : (
              <button
                onClick={onOpenAuth}
                className="bg-indigo-600 text-white font-medium px-4 py-1.5 rounded-lg text-xs hover:bg-indigo-700 shadow-sm transition"
              >
                Sign In
              </button>
            )}

            {/* Orders Link */}
            <button
              onClick={onOpenOrders}
              className="hidden sm:flex items-center gap-1.5 text-gray-300 hover:text-white text-xs font-medium py-1.5 px-2 rounded-lg hover:bg-slate-800 transition"
            >
              <Package size={17} />
              <span>Orders</span>
            </button>

            {/* Admin shortcut */}
            <button
              onClick={onOpenAdmin}
              className={`flex items-center gap-1.5 font-medium text-xs px-2.5 py-1.5 rounded-lg transition ${
                isAdmin
                  ? 'bg-purple-700 hover:bg-purple-800 text-white shadow-sm'
                  : 'bg-slate-800 hover:bg-slate-700 text-purple-300 border border-purple-800/60'
              }`}
              title="Open Admin Console (Product & Inventory Management)"
            >
              <ShieldCheck size={14} />
              <span className="hidden sm:inline">Admin</span>
            </button>

            {/* Cart Button */}
            <button
              aria-label="Open cart" onClick={() => setIsCartOpen(true)}
              className="flex items-center gap-2 text-gray-200 hover:text-white relative text-xs font-medium py-1.5 px-3 rounded-lg hover:bg-slate-800 transition"
            >
              <div className="relative">
                <ShoppingBag size={19} />
                {totalItems > 0 && (
                  <span className="absolute -top-2 -right-2 bg-indigo-500 text-white text-[10px] font-bold rounded-full w-4 h-4 flex items-center justify-center">
                    {totalItems}
                  </span>
                )}
              </div>
              <span className="hidden sm:inline font-semibold">Cart</span>
            </button>
          </div>
        </div>
      </div>
    </nav>
  );
}
