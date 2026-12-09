import React, { useEffect, useState, useCallback } from 'react';
import {
  Search,
  RefreshCw,
  Eye,
  XCircle,
  ChevronLeft,
  ChevronRight,
  AlertCircle,
  CheckCircle,
  Loader2,
  X,
  MapPin,
  Package,
} from 'lucide-react';
import { api } from '../../api/client';
import {
  formatCurrency,
  formatDateTime,
  parseDeliveryAddress,
  ORDER_STATUS_STYLES,
} from './adminUtils';

const STATUS_FILTERS = [
  { id: '', label: 'All' },
  { id: 'PENDING', label: 'Pending' },
  { id: 'CONFIRMED', label: 'Confirmed' },
  { id: 'CANCELLED', label: 'Cancelled' },
  { id: 'FAILED', label: 'Failed' },
  { id: 'CREATED', label: 'Created' },
];

export default function AdminOrdersTab({ refreshSignal }) {
  const [orders, setOrders] = useState([]);
  const [page, setPage] = useState(0);
  const [totalPages, setTotalPages] = useState(1);
  const [totalElements, setTotalElements] = useState(0);
  const [statusFilter, setStatusFilter] = useState('');
  const [searchInput, setSearchInput] = useState('');
  const [searchQuery, setSearchQuery] = useState('');
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState('');
  const [feedback, setFeedback] = useState('');

  const [selectedOrder, setSelectedOrder] = useState(null);
  const [confirmCancelId, setConfirmCancelId] = useState(null);
  const [cancellingId, setCancellingId] = useState(null);

  useEffect(() => {
    const timer = setTimeout(() => {
      setSearchQuery(searchInput.trim());
      setPage(0);
    }, 300);
    return () => clearTimeout(timer);
  }, [searchInput]);

  const loadOrders = useCallback(async () => {
    setLoading(true);
    setError('');
    try {
      const res = await api.admin.getOrders({
        page,
        size: 15,
        status: statusFilter,
        search: searchQuery,
      });
      setOrders(res?.content || []);
      setTotalPages(Math.max(1, res?.totalPages || 1));
      setTotalElements(res?.totalElements ?? 0);
    } catch (err) {
      setError(err.message || 'Failed to load orders.');
    } finally {
      setLoading(false);
    }
  }, [page, statusFilter, searchQuery]);

  useEffect(() => {
    loadOrders();
  }, [loadOrders, refreshSignal]);

  const handleCancelOrder = async (orderId) => {
    setCancellingId(orderId);
    setError('');
    setFeedback('');
    try {
      const updated = await api.admin.cancelOrder(orderId);
      setOrders((prev) =>
        prev.map((o) => (o.orderId === orderId ? { ...o, status: updated.status } : o))
      );
      if (selectedOrder?.orderId === orderId) {
        setSelectedOrder(updated);
      }
      setFeedback(`Order ${orderId} cancelled. Inventory & payment compensation triggered.`);
      setConfirmCancelId(null);
    } catch (err) {
      setError(err.message || 'Failed to cancel order.');
    } finally {
      setCancellingId(null);
    }
  };

  const canCancel = (status) => status === 'CREATED' || status === 'PENDING' || status === 'CONFIRMED';

  const parsedAddress = selectedOrder ? parseDeliveryAddress(selectedOrder.deliveryAddress) : null;

  return (
    <div className="space-y-4">
      <div className="flex flex-wrap items-center justify-between gap-3">
        <div>
          <h2 className="text-lg font-bold text-slate-900">Order Management</h2>
          <p className="text-xs text-slate-500">
            Inspect customer orders, shipping details, and issue administrative cancellations.
          </p>
        </div>
        <button
          type="button"
          onClick={loadOrders}
          disabled={loading}
          className="inline-flex items-center gap-1.5 px-3 py-1.5 text-xs font-medium rounded-lg border border-slate-200 bg-white text-slate-700 hover:bg-slate-50 transition"
        >
          <RefreshCw size={13} className={loading ? 'animate-spin' : ''} />
          <span>Refresh</span>
        </button>
      </div>

      {error && (
        <div role="alert" className="bg-red-50 border border-red-200 text-red-700 px-3.5 py-2.5 rounded-xl text-xs flex items-center gap-2">
          <AlertCircle size={15} className="shrink-0" />
          <span>{error}</span>
        </div>
      )}

      {feedback && (
        <div role="status" className="bg-emerald-50 border border-emerald-200 text-emerald-700 px-3.5 py-2.5 rounded-xl text-xs flex items-center gap-2">
          <CheckCircle size={15} className="shrink-0" />
          <span>{feedback}</span>
        </div>
      )}

      <div className="bg-white rounded-xl border border-slate-200 p-4 shadow-sm space-y-3">
        <div className="flex flex-col md:flex-row md:items-center justify-between gap-3">
          <div className="flex flex-wrap gap-1.5">
            {STATUS_FILTERS.map((st) => (
              <button
                key={st.id || 'ALL'}
                type="button"
                onClick={() => {
                  setStatusFilter(st.id);
                  setPage(0);
                }}
                className={`px-3 py-1.5 rounded-lg text-xs font-semibold transition ${
                  statusFilter === st.id
                    ? 'bg-indigo-600 text-white shadow-sm'
                    : 'bg-slate-100 text-slate-600 hover:bg-slate-200'
                }`}
              >
                {st.label}
              </button>
            ))}
          </div>

          <div className="relative w-full md:w-72">
            <Search size={14} className="absolute left-3 top-1/2 -translate-y-1/2 text-slate-400" />
            <input
              type="text"
              aria-label="Search orders"
              value={searchInput}
              onChange={(e) => setSearchInput(e.target.value)}
              placeholder="Search Order ID or User ID..."
              className="w-full pl-9 pr-3 py-1.5 text-xs border border-slate-300 rounded-lg focus:outline-none focus:border-indigo-500"
            />
          </div>
        </div>

        <div className="overflow-x-auto">
          <table className="w-full text-left border-collapse text-xs">
            <thead>
              <tr className="border-b border-slate-200 text-[11px] uppercase tracking-wider text-slate-500 bg-slate-50">
                <th className="py-2.5 px-3 font-semibold">Order ID</th>
                <th className="py-2.5 px-3 font-semibold">Customer ID</th>
                <th className="py-2.5 px-3 font-semibold">Items</th>
                <th className="py-2.5 px-3 font-semibold">Total</th>
                <th className="py-2.5 px-3 font-semibold">Status</th>
                <th className="py-2.5 px-3 font-semibold">Placed At</th>
                <th className="py-2.5 px-3 font-semibold text-right">Actions</th>
              </tr>
            </thead>
            <tbody className="divide-y divide-slate-100">
              {loading ? (
                <tr>
                  <td colSpan={7} className="py-12 text-center text-slate-400">
                    <Loader2 size={20} className="animate-spin mx-auto mb-1 text-indigo-600" />
                    Loading orders...
                  </td>
                </tr>
              ) : orders.length === 0 ? (
                <tr>
                  <td colSpan={7} className="py-12 text-center text-slate-400">
                    No matching orders found.
                  </td>
                </tr>
              ) : (
                orders.map((order) => (
                  <tr key={order.orderId} className="hover:bg-slate-50/80 transition">
                    <td className="py-2.5 px-3 font-mono font-semibold text-slate-900 max-w-[190px] truncate" title={order.orderId}>
                      {order.orderId}
                    </td>
                    <td className="py-2.5 px-3 font-mono text-slate-600 max-w-[150px] truncate" title={order.userId}>
                      {order.userId || '—'}
                    </td>
                    <td className="py-2.5 px-3 text-slate-700">
                      {order.items?.reduce((sum, i) => sum + (i.quantity || 0), 0) || 0} pcs
                    </td>
                    <td className="py-2.5 px-3 font-semibold text-slate-900">
                      {formatCurrency(order.totalAmount)}
                    </td>
                    <td className="py-2.5 px-3">
                      <span
                        className={`inline-block px-2 py-0.5 text-[10px] font-bold rounded-full border ${
                          ORDER_STATUS_STYLES[order.status] || 'bg-slate-100 text-slate-700 border-slate-200'
                        }`}
                      >
                        {order.status}
                      </span>
                    </td>
                    <td className="py-2.5 px-3 text-slate-500 whitespace-nowrap">
                      {formatDateTime(order.createdAt)}
                    </td>
                    <td className="py-2.5 px-3 text-right whitespace-nowrap">
                      <div className="inline-flex items-center gap-1.5">
                        <button
                          type="button"
                          onClick={() => setSelectedOrder(order)}
                          className="inline-flex items-center gap-1 px-2.5 py-1 rounded-lg border border-slate-200 text-slate-700 hover:bg-slate-100 font-medium transition"
                        >
                          <Eye size={12} />
                          <span>Inspect</span>
                        </button>
                        {canCancel(order.status) && (
                          confirmCancelId === order.orderId ? (
                            <div className="inline-flex items-center gap-1">
                              <button
                                type="button"
                                disabled={cancellingId === order.orderId}
                                onClick={() => handleCancelOrder(order.orderId)}
                                className="px-2 py-1 rounded-lg bg-rose-600 hover:bg-rose-700 text-white font-semibold disabled:opacity-50"
                              >
                                {cancellingId === order.orderId ? '...' : 'Confirm'}
                              </button>
                              <button
                                type="button"
                                onClick={() => setConfirmCancelId(null)}
                                className="px-2 py-1 rounded-lg border border-slate-200 text-slate-600 hover:bg-slate-100"
                              >
                                No
                              </button>
                            </div>
                          ) : (
                            <button
                              type="button"
                              onClick={() => setConfirmCancelId(order.orderId)}
                              className="inline-flex items-center gap-1 px-2.5 py-1 rounded-lg border border-rose-200 text-rose-700 hover:bg-rose-50 font-medium transition"
                            >
                              <XCircle size={12} />
                              <span>Cancel</span>
                            </button>
                          )
                        )}
                      </div>
                    </td>
                  </tr>
                ))
              )}
            </tbody>
          </table>
        </div>

        <div className="flex items-center justify-between pt-2 border-t border-slate-100 text-xs text-slate-500">
          <span>
            Showing {orders.length} of {totalElements} orders
          </span>
          <div className="flex items-center gap-2">
            <button
              type="button"
              disabled={page === 0}
              onClick={() => setPage((p) => Math.max(0, p - 1))}
              className="inline-flex items-center gap-1 px-2.5 py-1 border border-slate-200 rounded-lg hover:bg-slate-50 disabled:opacity-40"
            >
              <ChevronLeft size={13} />
              <span>Prev</span>
            </button>
            <span className="font-medium text-slate-700">
              Page {page + 1} of {totalPages}
            </span>
            <button
              type="button"
              disabled={page >= totalPages - 1}
              onClick={() => setPage((p) => Math.min(totalPages - 1, p + 1))}
              className="inline-flex items-center gap-1 px-2.5 py-1 border border-slate-200 rounded-lg hover:bg-slate-50 disabled:opacity-40"
            >
              <span>Next</span>
              <ChevronRight size={13} />
            </button>
          </div>
        </div>
      </div>

      {selectedOrder && (
        <div
          role="dialog"
          aria-modal="true"
          aria-label="Order Details"
          className="fixed inset-0 z-50 flex items-center justify-center p-4 bg-black/50 backdrop-blur-sm"
        >
          <div className="bg-white rounded-2xl shadow-2xl max-w-xl w-full overflow-hidden flex flex-col max-h-[85vh]">
            <div className="px-5 py-4 bg-slate-900 text-white flex items-center justify-between">
              <div className="min-w-0">
                <p className="text-[11px] text-slate-400 uppercase tracking-wider">Order Detail</p>
                <h3 className="text-sm font-bold font-mono truncate">{selectedOrder.orderId}</h3>
              </div>
              <button
                type="button"
                aria-label="Close order details"
                onClick={() => setSelectedOrder(null)}
                className="p-1.5 rounded-lg hover:bg-white/10 transition"
              >
                <X size={18} />
              </button>
            </div>

            <div className="p-5 overflow-y-auto space-y-4 text-xs">
              <div className="grid grid-cols-2 gap-3 bg-slate-50 p-3.5 rounded-xl border border-slate-200">
                <div>
                  <span className="text-[11px] text-slate-500 block">Status</span>
                  <span
                    className={`inline-block mt-1 px-2.5 py-0.5 text-[11px] font-bold rounded-full border ${
                      ORDER_STATUS_STYLES[selectedOrder.status] || 'bg-slate-100 text-slate-700'
                    }`}
                  >
                    {selectedOrder.status}
                  </span>
                </div>
                <div>
                  <span className="text-[11px] text-slate-500 block">Total Amount</span>
                  <span className="text-base font-bold text-slate-900">
                    {formatCurrency(selectedOrder.totalAmount)}
                  </span>
                </div>
                <div>
                  <span className="text-[11px] text-slate-500 block">Customer ID</span>
                  <span className="font-mono text-slate-800 break-all">{selectedOrder.userId || '—'}</span>
                </div>
                <div>
                  <span className="text-[11px] text-slate-500 block">Placed At</span>
                  <span className="text-slate-800">{formatDateTime(selectedOrder.createdAt)}</span>
                </div>
              </div>

              {parsedAddress && (
                <div className="border border-slate-200 rounded-xl p-3.5">
                  <div className="flex items-center gap-1.5 font-semibold text-slate-800 mb-1.5">
                    <MapPin size={14} className="text-indigo-600" />
                    <span>Delivery Address</span>
                  </div>
                  <div className="text-slate-600 space-y-0.5">
                    {parsedAddress.fullName && <p className="font-semibold text-slate-900">{parsedAddress.fullName}</p>}
                    {parsedAddress.phone && <p>{parsedAddress.phone}</p>}
                    {parsedAddress.address && <p>{parsedAddress.address}</p>}
                    {(parsedAddress.city || parsedAddress.pincode) && (
                      <p>
                        {[parsedAddress.city, parsedAddress.pincode].filter(Boolean).join(' - ')}
                      </p>
                    )}
                  </div>
                </div>
              )}

              <div className="border border-slate-200 rounded-xl overflow-hidden">
                <div className="px-3.5 py-2.5 bg-slate-50 border-b border-slate-200 flex items-center gap-1.5 font-semibold text-slate-800">
                  <Package size={14} className="text-indigo-600" />
                  <span>Line Items ({selectedOrder.items?.length || 0})</span>
                </div>
                <div className="divide-y divide-slate-100">
                  {(selectedOrder.items || []).map((item, idx) => (
                    <div key={`${item.productId}-${idx}`} className="px-3.5 py-2.5 flex items-center justify-between gap-2">
                      <div className="min-w-0">
                        <p className="font-semibold text-slate-900 truncate">{item.productName || item.productId}</p>
                        <p className="text-[11px] font-mono text-slate-500">
                          {item.productId} · {formatCurrency(item.price)} × {item.quantity}
                        </p>
                      </div>
                      <span className="font-bold text-slate-900 shrink-0">
                        {formatCurrency((Number(item.price) || 0) * (item.quantity || 0))}
                      </span>
                    </div>
                  ))}
                </div>
              </div>
            </div>

            <div className="px-5 py-3 bg-slate-50 border-t border-slate-200 flex items-center justify-between">
              {canCancel(selectedOrder.status) ? (
                <button
                  type="button"
                  disabled={cancellingId === selectedOrder.orderId}
                  onClick={() => handleCancelOrder(selectedOrder.orderId)}
                  className="inline-flex items-center gap-1.5 px-3.5 py-2 rounded-lg bg-rose-600 hover:bg-rose-700 text-white text-xs font-semibold transition disabled:opacity-50"
                >
                  {cancellingId === selectedOrder.orderId ? (
                    <Loader2 size={13} className="animate-spin" />
                  ) : (
                    <XCircle size={13} />
                  )}
                  <span>Cancel Order</span>
                </button>
              ) : (
                <span className="text-[11px] text-slate-500">
                  Order is already {selectedOrder.status.toLowerCase()}.
                </span>
              )}
              <button
                type="button"
                onClick={() => setSelectedOrder(null)}
                className="px-3.5 py-2 rounded-lg border border-slate-300 bg-white text-slate-700 hover:bg-slate-100 text-xs font-semibold transition"
              >
                Close
              </button>
            </div>
          </div>
        </div>
      )}
    </div>
  );
}
