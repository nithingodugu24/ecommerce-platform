import { useDialog } from '../hooks/useDialog';
import React, { useState, useEffect } from 'react';
import { api } from '../api/client';
export default function PaymentModal({order,onClose,onViewOrders}) {
  const dialogRef = useDialog(onClose);
 const [session,setSession]=useState(null),[status,setStatus]=useState(order.status),[error,setError]=useState(''),[busy,setBusy]=useState(false);
 const start=async()=>{setBusy(true);setError('');try{setSession(await api.payments.pay(order.orderId));}catch(e){setError(e.message);}finally{setBusy(false);}};
 useEffect(()=>{let active=true;const poll=async()=>{try{const current=await api.orders.getById(order.orderId);if(active)setStatus(current.status);}catch(e){if(active)setError(e.message);}};poll();const timer=setInterval(poll,3000);return()=>{active=false;clearInterval(timer);};},[order.orderId]);
 return <div ref={dialogRef} role="dialog" aria-modal="true" aria-label="Payment" tabIndex={-1} className="fixed inset-0 z-50 flex items-center justify-center bg-black/60 p-4"><section className="bg-white rounded-xl p-6 w-full max-w-md space-y-4">
 <button aria-label="Close payment" onClick={onClose} className="float-right">Close</button><h2 className="font-bold text-lg">Pay for your order</h2>
 <p>Order {order.orderId}</p><p>Amount: INR {Number(order.totalAmount).toLocaleString('en-IN')}</p><p role="status">Order status: {status}</p>
 {error&&<p role="alert" className="text-red-700">{error}</p>}
 {status==='PENDING'&&!session&&<button disabled={busy} onClick={start} className="bg-indigo-600 text-white px-4 py-2 rounded">{busy?'Preparing payment...':'Prepare secure checkout'}</button>}
 {session?.gatewayUrl&&status==='PENDING'&&<a href={session.gatewayUrl} target="_blank" rel="noopener noreferrer" className="block bg-indigo-600 text-white px-4 py-2 rounded">Open Stripe test checkout</a>}
 <p className="text-sm text-gray-600">Test payments only. Your order updates after the provider confirms payment. Returning from checkout alone does not confirm it.</p>
 <button onClick={onViewOrders} className="border px-4 py-2 rounded">View orders</button>
 </section></div>;
}
