import React, { useState } from 'react';
import {
  LayoutDashboard,
  ShoppingBag,
  Boxes,
  Package,
  Users,
  ArrowLeft,
  ShieldCheck,
  RefreshCw,
} from 'lucide-react';
import { useAuth } from '../../context/AuthContext';
import AdminOverviewTab from './AdminOverviewTab';
import AdminOrdersTab from './AdminOrdersTab';
import AdminInventoryTab from './AdminInventoryTab';
import AdminProductsTab from './AdminProductsTab';
import AdminUsersTab from './AdminUsersTab';

const NAV_ITEMS = [
  { id: 'overview', label: 'Overview', icon: LayoutDashboard },
  { id: 'orders', label: 'Orders', icon: ShoppingBag },
  { id: 'inventory', label: 'Inventory', icon: Boxes },
  { id: 'products', label: 'Products', icon: Package },
  { id: 'users', label: 'Users', icon: Users },
];

export default function AdminPanel({ onBackToStorefront, onCatalogMutated, onOpenAuth }) {
  const { user, isAdmin } = useAuth();
  const [activeTab, setActiveTab] = useState('overview');
  const [refreshSignal, setRefreshSignal] = useState(0);

  if (!isAdmin) {
    return (
      <div className="max-w-lg mx-auto px-4 py-16 text-center">
        <div className="bg-white rounded-2xl border border-slate-200 shadow-sm p-8 space-y-4">
          <div className="w-12 h-12 rounded-xl bg-purple-50 text-purple-700 flex items-center justify-center mx-auto">
            <ShieldCheck size={24} />
          </div>
          <h2 className="text-lg font-bold text-slate-900">Administrator Access Required</h2>
          <p className="text-xs text-slate-500 leading-relaxed">
            Sign in with an administrator account to manage orders, inventory, catalog products, and
            user accounts.
          </p>
          <div className="flex items-center justify-center gap-3 pt-2">
            <button
              type="button"
              onClick={onBackToStorefront}
              className="px-4 py-2 rounded-lg border border-slate-300 text-slate-700 hover:bg-slate-50 text-xs font-semibold transition"
            >
              Back to Storefront
            </button>
            <button
              type="button"
              onClick={onOpenAuth}
              className="px-4 py-2 rounded-lg bg-purple-700 hover:bg-purple-800 text-white text-xs font-semibold transition shadow-sm"
            >
              Sign In
            </button>
          </div>
        </div>
      </div>
    );
  }

  return (
    <section aria-label="Admin Panel" className="max-w-7xl w-full mx-auto px-4 py-6">
      <div className="mb-5 flex flex-wrap items-center justify-between gap-3 bg-slate-900 text-white px-5 py-4 rounded-2xl shadow-sm border border-slate-800">
        <div className="flex items-center gap-3">
          <div className="w-10 h-10 rounded-xl bg-purple-600 flex items-center justify-center shadow">
            <ShieldCheck size={20} />
          </div>
          <div>
            <h1 className="text-base font-bold tracking-tight">Admin Control Panel</h1>
            <p className="text-[11px] text-slate-400">
              Signed in as <span className="text-slate-200 font-medium">{user?.email}</span>
            </p>
          </div>
        </div>

        <div className="flex items-center gap-2">
          <button
            type="button"
            onClick={() => setRefreshSignal((n) => n + 1)}
            className="inline-flex items-center gap-1.5 px-3 py-1.5 rounded-lg bg-slate-800 hover:bg-slate-700 text-slate-200 text-xs font-medium border border-slate-700 transition"
          >
            <RefreshCw size={13} />
            <span>Sync All</span>
          </button>
          <button
            type="button"
            onClick={onBackToStorefront}
            className="inline-flex items-center gap-1.5 px-3 py-1.5 rounded-lg bg-indigo-600 hover:bg-indigo-700 text-white text-xs font-semibold transition shadow-sm"
          >
            <ArrowLeft size={13} />
            <span>Storefront</span>
          </button>
        </div>
      </div>

      <div className="flex flex-col lg:flex-row gap-6 items-start">
        <aside className="w-full lg:w-56 shrink-0 bg-white rounded-2xl border border-slate-200 p-2 shadow-sm">
          <nav aria-label="Admin sections" className="flex lg:flex-col gap-1 overflow-x-auto">
            {NAV_ITEMS.map((item) => {
              const Icon = item.icon;
              const isActive = activeTab === item.id;
              return (
                <button
                  key={item.id}
                  type="button"
                  onClick={() => setActiveTab(item.id)}
                  aria-current={isActive ? 'page' : undefined}
                  className={`flex items-center gap-2.5 px-3.5 py-2.5 rounded-xl text-xs font-semibold whitespace-nowrap transition ${
                    isActive
                      ? 'bg-indigo-600 text-white shadow-sm'
                      : 'text-slate-600 hover:bg-slate-100 hover:text-slate-900'
                  }`}
                >
                  <Icon size={15} />
                  <span>{item.label}</span>
                </button>
              );
            })}
          </nav>
        </aside>

        <div className="flex-1 min-w-0 w-full">
          {activeTab === 'overview' && (
            <AdminOverviewTab onNavigate={setActiveTab} refreshSignal={refreshSignal} />
          )}
          {activeTab === 'orders' && <AdminOrdersTab refreshSignal={refreshSignal} />}
          {activeTab === 'inventory' && <AdminInventoryTab refreshSignal={refreshSignal} />}
          {activeTab === 'products' && (
            <AdminProductsTab
              onCatalogMutated={onCatalogMutated}
              refreshSignal={refreshSignal}
            />
          )}
          {activeTab === 'users' && <AdminUsersTab refreshSignal={refreshSignal} />}
        </div>
      </div>
    </section>
  );
}
