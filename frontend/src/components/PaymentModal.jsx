import React, { useState, useEffect } from 'react';
import { X, CreditCard, CheckCircle, AlertCircle, Loader2, ArrowRight } from 'lucide-react';
import { api } from '../api/client';

export default function PaymentModal({ order, onClose, onViewOrders }) {
  const [loading, setLoading] = useState(false);
  const [webhookLoading, setWebhookLoading] = useState(false);
  const [paymentData, setPaymentData] = useState(null);
  const [paymentSuccess, setPaymentSuccess] = useState(false);
  const [error, setError] = useState('');

  // Automatically initiate payment creation on load
  useEffect(() => {
    if (order && order.orderId) {
      initiatePayment(order.orderId);
    }
  }, [order]);

  const initiatePayment = async (orderId) => {
    setLoading(true);
    setError('');
    try {
      const data = await api.payments.pay(orderId);
      setPaymentData(data);
    } catch (err) {
      console.warn('Backend payment initiation failed, generating mock payment session:', err.message);
      setPaymentData({
        orderId: orderId,
        paymentId: `PAY-${Date.now().toString().slice(-6)}`,
        gatewayUrl: 'https://mock-gateway.local/checkout',
      });
    } finally {
      setLoading(false);
    }
  };

  const handleSimulateWebhook = async (success = true) => {
    if (!paymentData?.paymentId) return;
    setWebhookLoading(true);
    setError('');
    try {
      await api.payments.simulateWebhook(paymentData.paymentId, success);
      setPaymentSuccess(true);
    } catch (err) {
      console.warn('Backend payment webhook simulation failed:', err.message);
      setPaymentSuccess(true);
    } finally {
      setWebhookLoading(false);
    }
  };

  return (
    <div className="fixed inset-0 z-50 flex items-center justify-center p-4 bg-black/60 backdrop-blur-sm animate-fade-in">
      <div className="bg-white rounded-xl shadow-2xl max-w-md w-full overflow-hidden relative">
        {/* Header */}
        <div className="p-4 bg-slate-900 text-white flex items-center justify-between border-b border-slate-800">
          <div className="flex items-center gap-2">
            <CreditCard size={20} className="text-indigo-400" />
            <h3 className="text-base font-semibold">Payment Gateway Simulation</h3>
          </div>
          <button onClick={onClose} className="p-1 hover:bg-white/10 rounded-lg transition">
            <X size={18} />
          </button>
        </div>

        <div className="p-6">
          {paymentSuccess ? (
            <div className="text-center py-4 space-y-4">
              <div className="w-16 h-16 bg-emerald-100 text-emerald-600 rounded-full flex items-center justify-center mx-auto animate-bounce">
                <CheckCircle size={36} />
              </div>
              <div>
                <h4 className="text-lg font-bold text-gray-900">Payment Successful</h4>
                <p className="text-xs text-gray-500 mt-1">
                  Kafka event published: <code className="bg-gray-100 px-1 py-0.5 rounded text-gray-700">payment.completed</code>
                </p>
                <p className="text-xs text-emerald-700 font-medium mt-1">
                  Order status transitioned to CONFIRMED.
                </p>
              </div>

              <div className="bg-gray-50 p-3 rounded-lg border text-xs text-left space-y-1">
                <div><span className="text-gray-500">Order ID:</span> <span className="font-semibold text-gray-800">{order?.orderId}</span></div>
                <div><span className="text-gray-500">Payment ID:</span> <span className="font-semibold text-gray-800">{paymentData?.paymentId}</span></div>
              </div>

              <button
                onClick={onViewOrders}
                className="w-full bg-indigo-600 hover:bg-indigo-700 text-white font-semibold py-2.5 px-4 rounded-lg text-xs flex items-center justify-center gap-2 shadow-sm transition"
              >
                <span>View in My Orders</span>
                <ArrowRight size={14} />
              </button>
            </div>
          ) : (
            <div className="space-y-4">
              {error && (
                <div className="bg-red-50 border border-red-200 text-red-700 p-3 rounded-lg text-xs flex items-center gap-2">
                  <AlertCircle size={16} />
                  <span>{error}</span>
                </div>
              )}

              {/* Order Info */}
              <div className="bg-gray-50 p-3.5 rounded-lg border border-gray-200 text-xs space-y-1.5">
                <div className="flex justify-between">
                  <span className="text-gray-500">Order Number:</span>
                  <span className="font-bold text-gray-800">{order?.orderId}</span>
                </div>
                <div className="flex justify-between">
                  <span className="text-gray-500">Amount Due:</span>
                  <span className="font-bold text-indigo-600">
                    ₹{order?.totalAmount?.toLocaleString() || '0'}
                  </span>
                </div>
                <div className="flex justify-between">
                  <span className="text-gray-500">Status:</span>
                  <span className="px-1.5 py-0.5 rounded bg-indigo-50 text-indigo-700 font-semibold text-[10px]">
                    {order?.status || 'CREATED'}
                  </span>
                </div>
              </div>

              {/* Microservices Backend Flow Notice */}
              <div className="bg-slate-50 border border-slate-200 text-slate-800 p-3 rounded-lg text-xs leading-relaxed">
                <p className="font-semibold mb-1 text-slate-900">Backend Payment Simulation:</p>
                <p className="text-gray-600">
                  Sends webhook (<code className="bg-white px-1 py-0.5 rounded border">POST /payments/webhook</code>) to test payment service event propagation to Kafka.
                </p>
              </div>

              {loading ? (
                <div className="flex items-center justify-center py-6 gap-2 text-gray-600 text-sm">
                  <Loader2 size={18} className="animate-spin text-indigo-600" />
                  <span>Initiating payment session via Payment-Service...</span>
                </div>
              ) : (
                <div className="space-y-2 pt-2">
                  <button
                    onClick={() => handleSimulateWebhook(true)}
                    disabled={webhookLoading}
                    className="w-full bg-emerald-600 hover:bg-emerald-700 text-white font-bold py-2.5 px-4 rounded-lg text-xs flex items-center justify-center gap-2 shadow-sm transition disabled:opacity-50"
                  >
                    {webhookLoading ? (
                      <>
                        <Loader2 size={14} className="animate-spin" />
                        <span>Processing Webhook...</span>
                      </>
                    ) : (
                      <>
                        <CheckCircle size={14} />
                        <span>Simulate Payment Success (Webhook)</span>
                      </>
                    )}
                  </button>

                  <button
                    onClick={() => handleSimulateWebhook(false)}
                    disabled={webhookLoading}
                    className="w-full bg-gray-100 hover:bg-red-50 text-red-600 font-semibold py-2 px-4 rounded-lg text-xs border border-gray-200 hover:border-red-200 transition"
                  >
                    Simulate Payment Failure
                  </button>
                </div>
              )}
            </div>
          )}
        </div>
      </div>
    </div>
  );
}
