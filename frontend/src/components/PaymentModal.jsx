import React, { useState, useEffect } from 'react';
import {
  X,
  CreditCard,
  ExternalLink,
  CheckCircle2,
  XCircle,
  Clock,
  AlertCircle,
  Loader2,
  RefreshCw,
} from 'lucide-react';
import { useDialog } from '../hooks/useDialog';
import { api } from '../api/client';

const TERMINAL_STATUSES = new Set(['CONFIRMED', 'CANCELLED', 'FAILED']);

export default function PaymentModal({ order, onClose, onViewOrders }) {
  const dialogRef = useDialog(onClose);
  const [session, setSession] = useState(null);
  const [status, setStatus] = useState(order.status || 'PENDING');
  const [error, setError] = useState('');
  const [busy, setBusy] = useState(false);

  const isTerminal = TERMINAL_STATUSES.has(status?.toUpperCase());

  const startPayment = async () => {
    setBusy(true);
    setError('');
    try {
      const created = await api.payments.pay(order.orderId);
      setSession(created);
    } catch (err) {
      setError(err.message || 'Unable to start payment session.');
    } finally {
      setBusy(false);
    }
  };

  useEffect(() => {
    let active = true;
    let timerId = null;

    const pollOrder = async () => {
      try {
        const current = await api.orders.getById(order.orderId);
        if (!active || !current) return;
        setStatus(current.status);
        if (TERMINAL_STATUSES.has(current.status?.toUpperCase()) && timerId) {
          clearInterval(timerId);
          timerId = null;
        }
      } catch (err) {
        if (active) {
          setError(err.message || 'Unable to refresh order status.');
        }
      }
    };

    pollOrder();
    if (!TERMINAL_STATUSES.has(order.status?.toUpperCase())) {
      timerId = setInterval(pollOrder, 3000);
    }

    return () => {
      active = false;
      if (timerId) {
        clearInterval(timerId);
      }
    };
  }, [order.orderId, order.status]);

  const formattedAmount = new Intl.NumberFormat('en-IN', {
    style: 'currency',
    currency: 'INR',
    maximumFractionDigits: 2,
  }).format(Number(order.totalAmount) || 0);

  const renderStatusBadge = () => {
    switch (status?.toUpperCase()) {
      case 'CONFIRMED':
        return (
          <span className="inline-flex items-center gap-1.5 px-2.5 py-1 rounded-full text-xs font-semibold bg-emerald-50 text-emerald-700 border border-emerald-200">
            <CheckCircle2 size={14} />
            CONFIRMED
          </span>
        );
      case 'CANCELLED':
      case 'FAILED':
        return (
          <span className="inline-flex items-center gap-1.5 px-2.5 py-1 rounded-full text-xs font-semibold bg-red-50 text-red-700 border border-red-200">
            <XCircle size={14} />
            {status}
          </span>
        );
      default:
        return (
          <span className="inline-flex items-center gap-1.5 px-2.5 py-1 rounded-full text-xs font-semibold bg-blue-50 text-blue-700 border border-blue-200">
            <Clock size={14} />
            {status}
          </span>
        );
    }
  };

  return (
    <div
      ref={dialogRef}
      role="dialog"
      aria-modal="true"
      aria-label="Payment"
      tabIndex={-1}
      className="fixed inset-0 z-50 flex items-center justify-center bg-black/60 backdrop-blur-sm p-4"
    >
      <section className="bg-white rounded-xl shadow-2xl w-full max-w-md overflow-hidden flex flex-col">
        <div className="p-4 bg-slate-900 text-white flex items-center justify-between border-b border-slate-800">
          <div className="flex items-center gap-2">
            <CreditCard size={18} className="text-indigo-400" />
            <h2 className="text-base font-semibold">Order Payment</h2>
          </div>
          <button
            type="button"
            aria-label="Close payment"
            onClick={onClose}
            className="p-1 hover:bg-white/10 rounded-lg transition"
          >
            <X size={18} />
          </button>
        </div>

        <div className="p-6 space-y-4">
          <div className="bg-gray-50 border border-gray-200 rounded-lg p-4 space-y-2 text-xs">
            <div className="flex items-center justify-between gap-2">
              <span className="text-gray-500">Order Reference</span>
              <span className="font-mono font-semibold text-gray-800 truncate max-w-[220px]">
                {order.orderId}
              </span>
            </div>
            <div className="flex items-center justify-between">
              <span className="text-gray-500">Total Amount</span>
              <span className="text-base font-bold text-gray-900">{formattedAmount}</span>
            </div>
            <div className="flex items-center justify-between pt-1 border-t border-gray-200">
              <span className="text-gray-500">Order Status</span>
              <span role="status">{renderStatusBadge()}</span>
            </div>
          </div>

          {error && (
            <div
              role="alert"
              className="bg-red-50 border border-red-200 text-red-700 p-3 rounded-lg text-xs flex items-center gap-2"
            >
              <AlertCircle size={15} className="shrink-0" />
              <span>{error}</span>
            </div>
          )}

          {status === 'CONFIRMED' && (
            <div className="bg-emerald-50 border border-emerald-200 text-emerald-800 p-3 rounded-lg text-xs flex items-center gap-2">
              <CheckCircle2 size={16} className="shrink-0" />
              <span>Payment verified and order confirmed.</span>
            </div>
          )}

          {status === 'PENDING' && !session && (
            <button
              type="button"
              disabled={busy}
              onClick={startPayment}
              className="w-full bg-indigo-600 hover:bg-indigo-700 text-white font-semibold py-2.5 px-4 rounded-lg text-xs flex items-center justify-center gap-2 shadow-sm transition disabled:opacity-50"
            >
              {busy ? (
                <>
                  <Loader2 size={14} className="animate-spin" />
                  <span>Preparing secure checkout...</span>
                </>
              ) : (
                <>
                  <CreditCard size={14} />
                  <span>Prepare Secure Checkout</span>
                </>
              )}
            </button>
          )}

          {session?.gatewayUrl && status === 'PENDING' && (
            <a
              href={session.gatewayUrl}
              target="_blank"
              rel="noopener noreferrer"
              className="w-full bg-indigo-600 hover:bg-indigo-700 text-white font-semibold py-2.5 px-4 rounded-lg text-xs flex items-center justify-center gap-2 shadow-sm transition"
            >
              <span>Open Stripe Test Checkout</span>
              <ExternalLink size={14} />
            </a>
          )}

          {!isTerminal && (
            <p className="text-[11px] text-gray-500 flex items-center gap-1.5 leading-relaxed">
              <RefreshCw size={12} className="animate-spin shrink-0 text-indigo-500" />
              <span>
                Test-mode checkout only. Order status updates automatically once the payment
                callback is verified.
              </span>
            </p>
          )}

          <div className="pt-2 border-t border-gray-100 flex justify-end gap-2">
            <button
              type="button"
              onClick={onClose}
              className="px-4 py-2 border border-gray-300 text-gray-700 rounded-lg text-xs font-medium hover:bg-gray-50 transition"
            >
              Close
            </button>
            <button
              type="button"
              onClick={onViewOrders}
              className="px-4 py-2 bg-slate-900 hover:bg-slate-800 text-white rounded-lg text-xs font-semibold transition"
            >
              View Orders
            </button>
          </div>
        </div>
      </section>
    </div>
  );
}
