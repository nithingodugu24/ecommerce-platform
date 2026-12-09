import React, { useEffect, useState, useCallback } from 'react';
import {
  IndianRupee,
  ShoppingBag,
  AlertTriangle,
  Users,
  Package,
  RefreshCw,
  ArrowRight,
  Clock,
  CheckCircle2,
  XCircle,
  Loader2,
} from 'lucide-react';
import { api } from '../../api/client';
import { formatCurrency, formatDateTime, ORDER_STATUS_STYLES } from './adminUtils';

export default function AdminOverviewTab({ onNavigate, refreshSignal }) {
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState('');
  const [orderSummary, setOrderSummary] = useState(null);
  const [inventorySummary, setInventorySummary] = useState(null);
  const [recentOrders, setRecentOrders] = useState([]);
  const [lowStockItems, setLowStockItems] = useState([]);
  const [userTotal, setUserTotal] = useState(0);
  const [productTotal, setProductTotal] = useState(0);

  const loadOverview = useCallback(async () => {
    setLoading(true);
    setError('');
    try {
      const results = await Promise.allSettled([
        api.admin.getOrdersSummary(),
        api.admin.getInventorySummary(10),
        api.admin.getOrders({ page: 0, size: 5 }),
        api.admin.getInventoryList({ page: 0, size: 5, lowStockOnly: true, status: 'ACTIVE', threshold: 10 }),
        api.admin.getUsers({ page: 0, size: 1 }),
        api.admin.getProducts({ page: 0, size: 1, active: true }),
      ]);

      const failures = [];
      if (results[0].status === 'fulfilled') setOrderSummary(results[0].value);
      else failures.push('orders summary');

      if (results[1].status === 'fulfilled') setInventorySummary(results[1].value);
      else failures.push('inventory summary');

      if (results[2].status === 'fulfilled') setRecentOrders(results[2].value?.content || []);
      else failures.push('recent orders');

      if (results[3].status === 'fulfilled') setLowStockItems(results[3].value?.content || []);
      else failures.push('low-stock alerts');

      if (results[4].status === 'fulfilled') setUserTotal(results[4].value?.totalElements ?? 0);
      else failures.push('users count');

      if (results[5].status === 'fulfilled') setProductTotal(results[5].value?.totalElements ?? 0);
      else failures.push('products count');

      if (failures.length > 0) {
        setError(`Some metrics could not be loaded (${failures.join(', ')}).`);
      }
    } catch (err) {
      setError(err.message || 'Failed to load dashboard overview.');
    } finally {
      setLoading(false);
    }
  }, []);

  useEffect(() => {
    loadOverview();
  }, [loadOverview, refreshSignal]);

  const attentionStockCount =
    (inventorySummary?.outOfStockCount ?? 0) + (inventorySummary?.lowStockCount ?? 0);

  return (
    <div className="space-y-6">
      <div className="flex flex-wrap items-center justify-between gap-3">
        <div>
          <h2 className="text-lg font-bold text-slate-900">Operations Overview</h2>
          <p className="text-xs text-slate-500">
            Live snapshot across orders, inventory, catalog, and user accounts.
          </p>
        </div>
        <button
          type="button"
          onClick={loadOverview}
          disabled={loading}
          className="inline-flex items-center gap-1.5 px-3 py-1.5 text-xs font-medium rounded-lg border border-slate-200 bg-white text-slate-700 hover:bg-slate-50 transition disabled:opacity-50"
        >
          <RefreshCw size={13} className={loading ? 'animate-spin' : ''} />
          <span>Refresh Metrics</span>
        </button>
      </div>

      {error && (
        <div
          role="alert"
          className="bg-amber-50 border border-amber-200 text-amber-800 px-3.5 py-2.5 rounded-xl text-xs flex items-center gap-2"
        >
          <AlertTriangle size={15} className="shrink-0" />
          <span>{error}</span>
        </div>
      )}

      {loading && !orderSummary && !inventorySummary ? (
        <div className="py-16 flex flex-col items-center justify-center text-slate-400 gap-2">
          <Loader2 size={24} className="animate-spin text-indigo-600" />
          <span className="text-xs">Loading operations metrics...</span>
        </div>
      ) : (
        <>
          <div className="grid grid-cols-1 sm:grid-cols-2 xl:grid-cols-4 gap-4">
            <div className="bg-white rounded-xl border border-slate-200 p-4 shadow-sm">
              <div className="flex items-center justify-between">
                <span className="text-xs font-medium text-slate-500">Confirmed Revenue</span>
                <div className="w-8 h-8 rounded-lg bg-emerald-50 text-emerald-600 flex items-center justify-center">
                  <IndianRupee size={16} />
                </div>
              </div>
              <p className="text-2xl font-bold text-slate-900 mt-2">
                {formatCurrency(orderSummary?.confirmedRevenue ?? 0)}
              </p>
              <p className="text-[11px] text-slate-500 mt-1">
                {orderSummary?.confirmedCount ?? 0} confirmed orders
              </p>
            </div>

            <button
              type="button"
              onClick={() => onNavigate('orders')}
              className="text-left bg-white rounded-xl border border-slate-200 p-4 shadow-sm hover:border-indigo-300 transition group"
            >
              <div className="flex items-center justify-between">
                <span className="text-xs font-medium text-slate-500">Total Orders</span>
                <div className="w-8 h-8 rounded-lg bg-indigo-50 text-indigo-600 flex items-center justify-center">
                  <ShoppingBag size={16} />
                </div>
              </div>
              <p className="text-2xl font-bold text-slate-900 mt-2">
                {orderSummary?.totalOrders ?? 0}
              </p>
              <div className="flex items-center justify-between text-[11px] text-slate-500 mt-1">
                <span>{orderSummary?.pendingCount ?? 0} pending payment</span>
                <ArrowRight size={12} className="text-indigo-500 opacity-0 group-hover:opacity-100 transition" />
              </div>
            </button>

            <button
              type="button"
              onClick={() => onNavigate('inventory')}
              className="text-left bg-white rounded-xl border border-slate-200 p-4 shadow-sm hover:border-amber-300 transition group"
            >
              <div className="flex items-center justify-between">
                <span className="text-xs font-medium text-slate-500">Inventory Alerts</span>
                <div className="w-8 h-8 rounded-lg bg-amber-50 text-amber-600 flex items-center justify-center">
                  <AlertTriangle size={16} />
                </div>
              </div>
              <p className="text-2xl font-bold text-slate-900 mt-2">{attentionStockCount}</p>
              <div className="flex items-center justify-between text-[11px] text-slate-500 mt-1">
                <span>
                  {inventorySummary?.outOfStockCount ?? 0} out of stock ·{' '}
                  {inventorySummary?.lowStockCount ?? 0} low
                </span>
                <ArrowRight size={12} className="text-amber-600 opacity-0 group-hover:opacity-100 transition" />
              </div>
            </button>

            <button
              type="button"
              onClick={() => onNavigate('users')}
              className="text-left bg-white rounded-xl border border-slate-200 p-4 shadow-sm hover:border-purple-300 transition group"
            >
              <div className="flex items-center justify-between">
                <span className="text-xs font-medium text-slate-500">Registered Users</span>
                <div className="w-8 h-8 rounded-lg bg-purple-50 text-purple-600 flex items-center justify-center">
                  <Users size={16} />
                </div>
              </div>
              <p className="text-2xl font-bold text-slate-900 mt-2">{userTotal}</p>
              <div className="flex items-center justify-between text-[11px] text-slate-500 mt-1">
                <span>{productTotal} active catalog products</span>
                <ArrowRight size={12} className="text-purple-600 opacity-0 group-hover:opacity-100 transition" />
              </div>
            </button>
          </div>

          {orderSummary && (
            <div className="bg-white rounded-xl border border-slate-200 p-4 shadow-sm">
              <h3 className="text-xs font-semibold uppercase tracking-wider text-slate-500 mb-3">
                Order Status Breakdown
              </h3>
              <div className="grid grid-cols-2 sm:grid-cols-5 gap-3 text-xs">
                {[
                  { label: 'Pending', value: orderSummary.pendingCount, icon: Clock, tone: 'text-amber-700 bg-amber-50' },
                  { label: 'Confirmed', value: orderSummary.confirmedCount, icon: CheckCircle2, tone: 'text-emerald-700 bg-emerald-50' },
                  { label: 'Cancelled', value: orderSummary.cancelledCount, icon: XCircle, tone: 'text-rose-700 bg-rose-50' },
                  { label: 'Failed', value: orderSummary.failedCount, icon: AlertTriangle, tone: 'text-red-700 bg-red-50' },
                  { label: 'Created', value: orderSummary.createdCount, icon: Package, tone: 'text-slate-700 bg-slate-100' },
                ].map((stat) => {
                  const Icon = stat.icon;
                  return (
                    <div key={stat.label} className={`rounded-lg p-3 ${stat.tone} flex items-center justify-between`}>
                      <div>
                        <span className="block text-[11px] opacity-80">{stat.label}</span>
                        <span className="text-lg font-bold">{stat.value ?? 0}</span>
                      </div>
                      <Icon size={18} className="opacity-70" />
                    </div>
                  );
                })}
              </div>
            </div>
          )}

          <div className="grid grid-cols-1 lg:grid-cols-2 gap-5">
            <div className="bg-white rounded-xl border border-slate-200 shadow-sm overflow-hidden">
              <div className="px-4 py-3 border-b border-slate-100 flex items-center justify-between">
                <h3 className="text-sm font-bold text-slate-900">Recent Orders</h3>
                <button
                  type="button"
                  onClick={() => onNavigate('orders')}
                  className="text-xs font-semibold text-indigo-600 hover:text-indigo-800 inline-flex items-center gap-1"
                >
                  <span>View all</span>
                  <ArrowRight size={12} />
                </button>
              </div>
              {recentOrders.length === 0 ? (
                <p className="p-6 text-center text-xs text-slate-400">No orders placed yet.</p>
              ) : (
                <div className="divide-y divide-slate-100">
                  {recentOrders.map((order) => (
                    <div key={order.orderId} className="px-4 py-3 flex items-center justify-between gap-3 text-xs">
                      <div className="min-w-0">
                        <p className="font-semibold text-slate-900 truncate">{order.orderId}</p>
                        <p className="text-[11px] text-slate-500">
                          {formatDateTime(order.createdAt)} · {order.items?.length || 0} item(s)
                        </p>
                      </div>
                      <div className="text-right shrink-0">
                        <p className="font-bold text-slate-900">{formatCurrency(order.totalAmount)}</p>
                        <span
                          className={`inline-block mt-0.5 px-2 py-0.5 text-[10px] font-semibold rounded-full border ${
                            ORDER_STATUS_STYLES[order.status] || 'bg-slate-100 text-slate-700 border-slate-200'
                          }`}
                        >
                          {order.status}
                        </span>
                      </div>
                    </div>
                  ))}
                </div>
              )}
            </div>

            <div className="bg-white rounded-xl border border-slate-200 shadow-sm overflow-hidden">
              <div className="px-4 py-3 border-b border-slate-100 flex items-center justify-between">
                <h3 className="text-sm font-bold text-slate-900">Low Stock Alerts (≤ 10)</h3>
                <button
                  type="button"
                  onClick={() => onNavigate('inventory')}
                  className="text-xs font-semibold text-indigo-600 hover:text-indigo-800 inline-flex items-center gap-1"
                >
                  <span>Manage stock</span>
                  <ArrowRight size={12} />
                </button>
              </div>
              {lowStockItems.length === 0 ? (
                <p className="p-6 text-center text-xs text-emerald-600 font-medium">
                  All active SKUs are healthy!
                </p>
              ) : (
                <div className="divide-y divide-slate-100">
                  {lowStockItems.map((inv) => (
                    <div key={inv.productId} className="px-4 py-3 flex items-center justify-between gap-3 text-xs">
                      <div className="min-w-0">
                        <p className="font-semibold text-slate-900 truncate">{inv.productId}</p>
                        <p className="text-[11px] text-slate-500">
                          Reserved: {inv.reservedQuantity ?? 0} units
                        </p>
                      </div>
                      <span
                        className={`px-2.5 py-1 rounded-full text-[11px] font-bold ${
                          inv.availableQuantity === 0
                            ? 'bg-red-100 text-red-700'
                            : 'bg-amber-100 text-amber-800'
                        }`}
                      >
                        {inv.availableQuantity === 0
                          ? 'Out of stock'
                          : `${inv.availableQuantity} left`}
                      </span>
                    </div>
                  ))}
                </div>
              )}
            </div>
          </div>
        </>
      )}
    </div>
  );
}
