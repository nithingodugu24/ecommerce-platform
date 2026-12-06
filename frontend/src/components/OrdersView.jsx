import React, { useState, useEffect, useCallback } from 'react';
import {
  Package,
  RefreshCw,
  ArrowLeft,
  CheckCircle2,
  Clock,
  XCircle,
  Ban,
  CreditCard,
  MapPin,
  AlertCircle,
} from 'lucide-react';
import { api } from '../api/client';
import { useAuth } from '../context/AuthContext';

function formatDeliveryAddress(raw) {
  if (!raw) return '';
  try {
    const addr = typeof raw === 'string' ? JSON.parse(raw) : raw;
    if (!addr || typeof addr !== 'object') return '';
    return [addr.name, addr.street, addr.city, addr.pincode].filter(Boolean).join(', ');
  } catch {
    return '';
  }
}

export default function OrdersView({ onBackToShopping, onOpenAuth, onPay }) {
  const { isAuthenticated, user } = useAuth();
  const [orders, setOrders] = useState([]);
  const [loading, setLoading] = useState(false);
  const [error, setError] = useState('');
  const [actionLoading, setActionLoading] = useState(null);
  const [confirmCancelId, setConfirmCancelId] = useState(null);

  const fetchOrders = useCallback(async () => {
    setLoading(true);
    setError('');
    try {
      const data = await api.orders.getAll();
      setOrders(Array.isArray(data) ? data : []);
    } catch (err) {
      setError(err.message || 'Could not load orders. Please retry.');
      setOrders([]);
    } finally {
      setLoading(false);
    }
  }, []);

  useEffect(() => {
    if (isAuthenticated && user?.userId) {
      fetchOrders();
    } else {
      setOrders([]);
      setError('');
      setConfirmCancelId(null);
    }
  }, [isAuthenticated, user?.userId, fetchOrders]);

  const handleCancelOrder = async (orderId) => {
    setActionLoading(orderId);
    setError('');
    try {
      const updated = await api.orders.cancel(orderId);
      setOrders((prev) =>
        prev.map((o) =>
          o.orderId === orderId ? { ...o, status: updated?.status || 'CANCELLED' } : o
        )
      );
      setConfirmCancelId(null);
    } catch (err) {
      setError(err.message || 'Failed to cancel order.');
    } finally {
      setActionLoading(null);
    }
  };

  const getStatusBadge = (status) => {
    switch (status?.toUpperCase()) {
      case 'CONFIRMED':
        return (
          <span className="inline-flex items-center gap-1 px-2.5 py-1 rounded-full text-xs font-semibold bg-emerald-50 text-emerald-700">
            <CheckCircle2 size={13} />
            CONFIRMED
          </span>
        );
      case 'CANCELLED':
      case 'FAILED':
        return (
          <span className="inline-flex items-center gap-1 px-2.5 py-1 rounded-full text-xs font-semibold bg-red-50 text-red-700">
            <XCircle size={13} />
            {status.toUpperCase()}
          </span>
        );
      default:
        return (
          <span className="inline-flex items-center gap-1 px-2.5 py-1 rounded-full text-xs font-semibold bg-blue-50 text-blue-700">
            <Clock size={13} />
            {status || 'CREATED'}
          </span>
        );
    }
  };

  if (!isAuthenticated) {
    return (
      <div className="max-w-4xl mx-auto px-4 py-12 text-center">
        <div className="bg-white p-8 rounded-xl shadow-sm border border-gray-200">
          <Package size={48} className="text-indigo-600 mx-auto mb-3" />
          <h3 className="text-base font-bold text-gray-800">Please sign in to view your orders</h3>
          <p className="text-xs text-gray-500 mt-1 mb-5">
            Sign in to check your order status, delivery details, and payment history.
          </p>
          <button
            type="button"
            onClick={onOpenAuth}
            className="bg-indigo-600 hover:bg-indigo-700 text-white font-medium text-xs px-5 py-2 rounded-lg shadow-sm transition"
          >
            Sign In
          </button>
        </div>
      </div>
    );
  }

  return (
    <div className="max-w-5xl mx-auto px-4 py-6">
      <div className="flex items-center justify-between mb-6">
        <div className="flex items-center gap-3">
          <button
            type="button"
            aria-label="Back to products"
            onClick={onBackToShopping}
            className="p-1.5 rounded-lg hover:bg-gray-200 text-gray-600 transition"
            title="Back to products"
          >
            <ArrowLeft size={20} />
          </button>
          <div>
            <h1 className="text-xl font-bold text-gray-900">My Orders</h1>
            <p className="text-xs text-gray-500">Track and manage your placed orders</p>
          </div>
        </div>

        <button
          type="button"
          onClick={fetchOrders}
          disabled={loading}
          className="flex items-center gap-1.5 text-xs text-indigo-600 font-semibold bg-white border border-gray-300 hover:bg-indigo-50 px-3 py-1.5 rounded-lg shadow-sm transition"
        >
          <RefreshCw size={13} className={loading ? 'animate-spin' : ''} />
          <span>Refresh</span>
        </button>
      </div>

      {error && (
        <div
          role="alert"
          className="mb-4 bg-red-50 border border-red-200 text-red-700 p-3 rounded-lg text-xs flex items-center gap-2"
        >
          <AlertCircle size={15} className="shrink-0" />
          <span>{error}</span>
        </div>
      )}

      {loading ? (
        <div className="text-center py-16 text-gray-500">
          <RefreshCw size={32} className="animate-spin text-indigo-600 mx-auto mb-3" />
          <p className="text-sm">Loading your orders...</p>
        </div>
      ) : orders.length === 0 ? (
        <div className="bg-white rounded-xl p-10 text-center shadow-sm border border-gray-200">
          <Package size={52} className="text-gray-300 mx-auto mb-3" />
          <h4 className="text-base font-semibold text-gray-800">No orders yet</h4>
          <p className="text-xs text-gray-500 mt-1 mb-5">
            Orders you place will appear here with live payment and delivery status.
          </p>
          <button
            type="button"
            onClick={onBackToShopping}
            className="bg-indigo-600 hover:bg-indigo-700 text-white font-medium text-xs px-5 py-2 rounded-lg shadow-sm transition"
          >
            Start Shopping
          </button>
        </div>
      ) : (
        <div className="space-y-4">
          {orders.map((order) => {
            const formattedTotal = new Intl.NumberFormat('en-IN', {
              style: 'currency',
              currency: 'INR',
              maximumFractionDigits: 2,
            }).format(Number(order.totalAmount) || 0);

            const statusUpper = order.status?.toUpperCase();
            const canCancel = ['CREATED', 'PENDING', 'CONFIRMED'].includes(statusUpper);
            const addressLine = formatDeliveryAddress(order.deliveryAddress);

            return (
              <div
                key={order.orderId}
                className="bg-white rounded-xl border border-gray-200 shadow-sm p-5 hover:shadow transition"
              >
                <div className="flex flex-wrap items-center justify-between gap-3 pb-3 border-b border-gray-100 text-xs text-gray-600">
                  <div className="flex items-center gap-3">
                    <span className="font-bold text-gray-900 font-mono">
                      Order #{order.orderId}
                    </span>
                    <span className="text-gray-300">|</span>
                    <span>
                      {order.createdAt ? new Date(order.createdAt).toLocaleString() : 'Recent'}
                    </span>
                  </div>

                  <div className="flex items-center gap-3">
                    {getStatusBadge(order.status)}
                    <span className="text-sm font-bold text-gray-900">{formattedTotal}</span>
                  </div>
                </div>

                <div className="py-3 divide-y divide-gray-50">
                  {order.items && order.items.length > 0 ? (
                    order.items.map((item, idx) => (
                      <div key={idx} className="py-2 flex items-center justify-between text-xs">
                        <div className="flex items-center gap-2">
                          <span className="w-2 h-2 rounded-full bg-indigo-600" />
                          <span className="text-gray-800 font-medium">
                            {item.productName || item.name || item.productId}
                          </span>
                          <span className="text-gray-400">× {item.quantity}</span>
                        </div>
                        {item.price !== undefined && item.price !== null && (
                          <span className="font-semibold text-gray-700">
                            ₹{(Number(item.price) * item.quantity).toLocaleString('en-IN')}
                          </span>
                        )}
                      </div>
                    ))
                  ) : (
                    <p className="text-xs text-gray-500 py-1">No line items available</p>
                  )}
                </div>

                {addressLine && (
                  <div className="mt-1 mb-3 text-xs text-gray-600 bg-gray-50 border border-gray-100 rounded-lg px-3 py-2 flex items-start gap-2">
                    <MapPin size={14} className="text-indigo-600 mt-0.5 shrink-0" />
                    <span>
                      <span className="font-semibold text-gray-700">Deliver to:</span> {addressLine}
                    </span>
                  </div>
                )}

                {(statusUpper === 'PENDING' || canCancel) && (
                  <div className="pt-3 border-t border-gray-100 flex flex-wrap items-center justify-end gap-2">
                    {statusUpper === 'PENDING' && (
                      <button
                        type="button"
                        onClick={() => onPay(order)}
                        className="bg-indigo-600 hover:bg-indigo-700 text-white text-xs font-semibold px-3.5 py-1.5 rounded-lg flex items-center gap-1.5 shadow-sm transition"
                      >
                        <CreditCard size={13} />
                        <span>Pay Now</span>
                      </button>
                    )}

                    {canCancel && confirmCancelId === order.orderId ? (
                      <div className="flex items-center gap-2">
                        <span className="text-xs text-gray-600">
                          {statusUpper === 'CONFIRMED'
                            ? 'Cancel & request refund?'
                            : 'Cancel this order?'}
                        </span>
                        <button
                          type="button"
                          onClick={() => handleCancelOrder(order.orderId)}
                          disabled={actionLoading === order.orderId}
                          className="text-xs bg-red-600 hover:bg-red-700 text-white font-semibold px-3 py-1.5 rounded-lg transition disabled:opacity-50"
                        >
                          {actionLoading === order.orderId ? 'Cancelling...' : 'Confirm Cancel'}
                        </button>
                        <button
                          type="button"
                          onClick={() => setConfirmCancelId(null)}
                          className="text-xs text-gray-600 hover:text-gray-800 px-2 py-1.5 rounded-lg border border-gray-200"
                        >
                          Keep
                        </button>
                      </div>
                    ) : canCancel ? (
                      <button
                        type="button"
                        onClick={() => setConfirmCancelId(order.orderId)}
                        disabled={actionLoading === order.orderId}
                        className="text-xs text-red-600 hover:text-red-800 font-semibold px-3 py-1.5 rounded-lg border border-red-200 hover:bg-red-50 flex items-center gap-1 transition disabled:opacity-50"
                      >
                        <Ban size={12} />
                        <span>Cancel Order</span>
                      </button>
                    ) : null}
                  </div>
                )}
              </div>
            );
          })}
        </div>
      )}
    </div>
  );
}
