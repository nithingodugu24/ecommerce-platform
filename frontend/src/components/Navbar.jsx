import React, { useState } from 'react';
import {
  ShoppingBag,
  Search,
  User,
  Package,
  ShieldCheck,
  LogOut,
  ChevronDown,
  KeyRound,
} from 'lucide-react';
import { useAuth } from '../context/AuthContext';
import { useCart } from '../context/CartContext';

export default function Navbar({
  searchTerm,
  setSearchTerm,
  onSearch,
  onOpenAuth,
  onOpenAccount,
  onOpenOrders,
  onOpenAdmin,
  useMock,
  setUseMock,
}) {
  const { user, isAuthenticated, isAdmin, logout } = useAuth();
  const { totalItems, setIsCartOpen } = useCart();
  const [userDropdown, setUserDropdown] = useState(false);

  const showDemoToggle = import.meta.env.VITE_DEMO_MODE === 'true' || useMock;

  const handleSearchSubmit = (e) => {
    e.preventDefault();
    onSearch(searchTerm);
  };

  return (
    <nav className="bg-slate-900 text-white sticky top-0 z-40 shadow border-b border-slate-800">
      <div className="max-w-7xl mx-auto px-4 sm:px-6 lg:px-8">
        <div className="flex flex-wrap md:flex-nowrap items-center justify-between min-h-16 gap-2 py-2">
          <button
            type="button"
            className="flex items-center gap-2.5 text-left select-none focus:outline-none focus:ring-2 focus:ring-indigo-500 rounded-lg"
            onClick={() => {
              setSearchTerm('');
              onSearch('');
            }}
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
          </button>

          <form
            onSubmit={handleSearchSubmit}
            className="order-3 md:order-none w-full md:w-auto md:flex-1 max-w-xl relative"
          >
            <div className="relative">
              <input
                type="text"
                aria-label="Search products"
                placeholder="Search products by name..."
                value={searchTerm}
                onChange={(e) => setSearchTerm(e.target.value)}
                className="w-full pl-3.5 pr-10 py-2 rounded-lg bg-slate-800 border border-slate-700 text-gray-100 text-sm focus:outline-none focus:border-indigo-500 focus:ring-1 focus:ring-indigo-500 transition placeholder-gray-400"
              />
              <button
                type="submit"
                aria-label="Search"
                className="absolute right-2 top-1/2 -translate-y-1/2 text-gray-400 hover:text-indigo-400 p-1 transition"
                title="Search"
              >
                <Search size={18} />
              </button>
            </div>
          </form>

          <div className="flex items-center gap-1 sm:gap-3 shrink-0">
            {showDemoToggle && (
              <button
                type="button"
                onClick={() => setUseMock(!useMock)}
                className="hidden md:flex items-center gap-1.5 px-2.5 py-1 rounded-full text-xs font-medium bg-amber-950/80 text-amber-300 border border-amber-800 hover:bg-amber-900/60 transition"
              >
                <span className="w-2 h-2 rounded-full bg-amber-400" />
                <span>{useMock ? 'Demo Catalog' : 'Live Catalog'}</span>
              </button>
            )}

            {isAuthenticated ? (
              <div className="relative">
                <button
                  type="button"
                  onClick={() => setUserDropdown(!userDropdown)}
                  className="flex items-center gap-1.5 text-gray-200 hover:text-white text-sm py-1.5 px-2.5 rounded-lg hover:bg-slate-800 transition"
                >
                  <User size={17} className="text-indigo-400" />
                  <span className="max-w-[65px] sm:max-w-[110px] truncate text-xs font-medium">
                    {user?.email?.split('@')[0]}
                  </span>
                  <ChevronDown size={14} />
                </button>

                {userDropdown && (
                  <div
                    className="absolute right-0 mt-2 w-56 bg-white text-gray-800 rounded-lg shadow-xl py-2 z-50 border border-gray-100"
                    onMouseLeave={() => setUserDropdown(false)}
                  >
                    <div className="px-4 py-2 border-b border-gray-100">
                      <p className="text-xs text-gray-500">Signed in as</p>
                      <p className="text-sm font-semibold truncate">{user?.email}</p>
                      <span className="inline-block mt-1 px-2 py-0.5 text-[10px] font-bold bg-indigo-50 text-indigo-700 rounded">
                        {user?.role || 'USER'}
                      </span>
                    </div>

                    <button
                      type="button"
                      onClick={() => {
                        setUserDropdown(false);
                        onOpenOrders();
                      }}
                      className="w-full text-left px-4 py-2 text-sm hover:bg-gray-50 flex items-center gap-2"
                    >
                      <Package size={16} className="text-indigo-600" />
                      My Orders
                    </button>

                    <button
                      type="button"
                      onClick={() => {
                        setUserDropdown(false);
                        onOpenAccount();
                      }}
                      className="w-full text-left px-4 py-2 text-sm hover:bg-gray-50 flex items-center gap-2"
                    >
                      <KeyRound size={16} className="text-indigo-600" />
                      Account &amp; Password
                    </button>

                    {isAdmin && (
                      <button
                        type="button"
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
                      type="button"
                      onClick={() => {
                        setUserDropdown(false);
                        logout();
                      }}
                      className="w-full text-left px-4 py-2 text-sm hover:bg-red-50 text-red-600 flex items-center gap-2"
                    >
                      <LogOut size={16} />
                      Sign Out
                    </button>
                  </div>
                )}
              </div>
            ) : (
              <button
                type="button"
                onClick={onOpenAuth}
                className="bg-indigo-600 text-white font-medium px-4 py-1.5 rounded-lg text-xs hover:bg-indigo-700 shadow-sm transition"
              >
                Sign In
              </button>
            )}

            <button
              type="button"
              onClick={onOpenOrders}
              className="hidden sm:flex items-center gap-1.5 text-gray-300 hover:text-white text-xs font-medium py-1.5 px-2 rounded-lg hover:bg-slate-800 transition"
            >
              <Package size={17} />
              <span>Orders</span>
            </button>

            {isAdmin && (
              <button
                type="button"
                onClick={onOpenAdmin}
                className="flex items-center gap-1.5 font-medium text-xs px-2.5 py-1.5 rounded-lg bg-purple-700 hover:bg-purple-800 text-white shadow-sm transition"
                title="Manage Products and Inventory"
              >
                <ShieldCheck size={14} />
                <span className="hidden sm:inline">Admin</span>
              </button>
            )}

            <button
              type="button"
              aria-label="Open cart"
              onClick={() => setIsCartOpen(true)}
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
