import { useDialog } from '../hooks/useDialog';
import React, { useState } from 'react';
import { X, Lock, Mail, Loader2, AlertCircle, CheckCircle } from 'lucide-react';
import { useAuth } from '../context/AuthContext';

export default function AuthModal({ onClose }) {
  const dialogRef = useDialog(onClose);
  const { login, register } = useAuth();
  const [isRegister, setIsRegister] = useState(false);
  const [email, setEmail] = useState('');
  const [password, setPassword] = useState('');
  const [loading, setLoading] = useState(false);
  const [error, setError] = useState('');
  const [successMsg, setSuccessMsg] = useState('');

  const handleSubmit = async (e) => {
    e.preventDefault();
    setError('');
    setSuccessMsg('');
    setLoading(true);

    try {
      if (isRegister) {
        if (password.length < 8) {
          throw new Error('Password must be at least 8 characters long.');
        }
        await register(email, password);
        setSuccessMsg('Account created successfully! Please sign in with your credentials.');
        setIsRegister(false);
      } else {
        await login(email, password);
        onClose();
      }
    } catch (err) {
      setError(err.message || 'Authentication failed. Please verify the API Gateway is running on port 8080.');
    } finally {
      setLoading(false);
    }
  };

  const handleQuickFill = (demoEmail, demoPass) => {
    setEmail(demoEmail);
    setPassword(demoPass);
    setError('');
  };

  return (
    <div ref={dialogRef} role="dialog" aria-modal="true" aria-label="Auth" tabIndex={-1} className="fixed inset-0 z-50 flex items-center justify-center p-4 bg-black/60 backdrop-blur-sm animate-fade-in">
      <div className="bg-white rounded-xl shadow-2xl max-w-md w-full overflow-hidden relative flex flex-col">
        {/* Top brand header */}
        <div className="bg-slate-900 p-6 text-white relative border-b border-slate-800">
          <button aria-label="Close"
            onClick={onClose}
            className="absolute top-4 right-4 p-1 hover:bg-white/10 rounded-lg transition"
          >
            <X size={18} />
          </button>

          <h2 className="text-xl font-bold">
            {isRegister ? 'Create an Account' : 'Sign In'}
          </h2>
          <p className="text-xs text-slate-400 mt-1">
            {isRegister
              ? 'Enter your email and password to create an account.'
              : 'Sign in to access your orders and checkout.'}
          </p>
        </div>

        {/* Form Body */}
        <div className="p-6">
          {error && (
            <div className="mb-4 bg-red-50 border border-red-200 text-red-700 p-2.5 rounded-lg text-xs flex items-center gap-2">
              <AlertCircle size={15} />
              <span>{error}</span>
            </div>
          )}

          {successMsg && (
            <div className="mb-4 bg-emerald-50 border border-emerald-200 text-emerald-700 p-2.5 rounded-lg text-xs flex items-center gap-2">
              <CheckCircle size={15} />
              <span>{successMsg}</span>
            </div>
          )}

          <form onSubmit={handleSubmit} className="space-y-4">
            <div>
              <label htmlFor="auth-email" className="block text-xs font-semibold text-gray-700 mb-1">Email Address</label>
              <div className="relative">
                <Mail size={16} className="absolute left-3 top-1/2 -translate-y-1/2 text-gray-400" />
                <input
                  id="auth-email" type="email"
                  value={email}
                  onChange={(e) => setEmail(e.target.value)}
                  placeholder="name@example.com"
                  required
                  className="w-full pl-9 pr-3 py-2 text-xs border border-gray-300 rounded-lg focus:border-indigo-500 focus:ring-1 focus:ring-indigo-500 outline-none"
                />
              </div>
            </div>

            <div>
              <label className="block text-xs font-semibold text-gray-700 mb-1">
                Password {isRegister && <span className="text-gray-400 font-normal">(min 8 characters)</span>}
              </label>
              <div className="relative">
                <Lock size={16} className="absolute left-3 top-1/2 -translate-y-1/2 text-gray-400" />
                <input
                  id="auth-password" type="password"
                  value={password}
                  onChange={(e) => setPassword(e.target.value)}
                  placeholder="••••••••"
                  required
                  className="w-full pl-9 pr-3 py-2 text-xs border border-gray-300 rounded-lg focus:border-indigo-500 focus:ring-1 focus:ring-indigo-500 outline-none"
                />
              </div>
            </div>

            <button
              type="submit"
              disabled={loading}
              className="w-full bg-indigo-600 hover:bg-indigo-700 text-white font-semibold py-2.5 px-4 rounded-lg text-xs flex items-center justify-center gap-2 shadow-sm transition disabled:opacity-50"
            >
              {loading ? (
                <>
                  <Loader2 size={14} className="animate-spin" />
                  <span>Connecting via API Gateway (port 8080)...</span>
                </>
              ) : (
                <span>{isRegister ? 'Create Account' : 'Sign In'}</span>
              )}
            </button>
          </form>

          {/* Quick Demo Pre-fills */}
          <div className="mt-5 pt-4 border-t border-gray-100">
            <span className="text-[11px] font-semibold text-gray-500 block mb-2">Demo Credentials:</span>
            <div className="flex gap-2">
              <button
                type="button"
                onClick={() => handleQuickFill('admin@gmail.com', 'admin123')}
                className="flex-1 bg-purple-50 text-purple-700 hover:bg-purple-100 border border-purple-200 text-[11px] font-medium py-1.5 px-2 rounded-lg transition"
              >
                Admin User
              </button>
              <button
                type="button"
                onClick={() => handleQuickFill('user@gmail.com', 'password123')}
                className="flex-1 bg-indigo-50 text-indigo-700 hover:bg-indigo-100 border border-indigo-200 text-[11px] font-medium py-1.5 px-2 rounded-lg transition"
              >
                Customer User
              </button>
            </div>
          </div>

          {/* Toggle between Login and Register */}
          <div className="mt-4 text-center text-xs text-gray-600">
            {isRegister ? (
              <p>
                Already have an account?{' '}
                <button
                  type="button"
                  onClick={() => { setIsRegister(false); setError(''); }}
                  className="text-indigo-600 font-semibold hover:underline"
                >
                  Sign In
                </button>
              </p>
            ) : (
              <p>
                Don't have an account?{' '}
                <button
                  type="button"
                  onClick={() => { setIsRegister(true); setError(''); }}
                  className="text-indigo-600 font-semibold hover:underline"
                >
                  Create one
                </button>
              </p>
            )}
          </div>
        </div>
      </div>
    </div>
  );
}
