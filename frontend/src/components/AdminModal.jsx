import React, { useState } from 'react';
import { X, ShieldCheck, PlusCircle, Trash2, PackagePlus, AlertCircle, CheckCircle, Loader2 } from 'lucide-react';
import { api } from '../api/client';
import { CATEGORIES } from '../api/mockData';
import { useAuth } from '../context/AuthContext';

export default function AdminModal({ onClose, onProductCreated, onOpenAuth }) {
  const { isAdmin } = useAuth();
  const [activeTab, setActiveTab] = useState('create');
  const [loading, setLoading] = useState(false);
  const [error, setError] = useState('');
  const [success, setSuccess] = useState('');

  // Form states
  const [name, setName] = useState('');
  const [description, setDescription] = useState('');
  const [price, setPrice] = useState('');
  const [category, setCategory] = useState('Electronics');
  const [quantity, setQuantity] = useState('50');

  // Inventory & Delete states
  const [targetProductId, setTargetProductId] = useState('');
  const [stockAmount, setStockAmount] = useState('');

  const handleCreateProduct = async (e) => {
    e.preventDefault();
    setLoading(true);
    setError('');
    setSuccess('');

    try {
      const payload = {
        name,
        description,
        price: parseFloat(price),
        category,
        availableQuantity: parseInt(quantity, 10),
      };

      const result = await api.admin.createProduct(payload);
      setSuccess(`Product created successfully! ID: ${result.productId || 'New Product'}`);
      setName('');
      setDescription('');
      setPrice('');

      if (onProductCreated) onProductCreated();
    } catch (err) {
      setError(err.message || 'Failed to create product in product-service.');
    } finally {
      setLoading(false);
    }
  };

  const handleDeleteProduct = async (e) => {
    e.preventDefault();
    if (!targetProductId) return;
    setLoading(true);
    setError('');
    setSuccess('');

    try {
      await api.admin.deleteProduct(targetProductId);
      setSuccess(`Product ${targetProductId} deleted.`);
      setTargetProductId('');
      if (onProductCreated) onProductCreated();
    } catch (err) {
      setError(err.message || 'Failed to delete product.');
    } finally {
      setLoading(false);
    }
  };

  const handleUpdateInventory = async (e) => {
    e.preventDefault();
    if (!targetProductId || !stockAmount) return;
    setLoading(true);
    setError('');
    setSuccess('');

    try {
      await api.admin.updateInventory(targetProductId, parseInt(stockAmount, 10));
      setSuccess(`Inventory for ${targetProductId} updated to ${stockAmount}.`);
    } catch (err) {
      setError(err.message || 'Failed to update inventory.');
    } finally {
      setLoading(false);
    }
  };

  return (
    <div className="fixed inset-0 z-50 flex items-center justify-center p-4 bg-black/60 backdrop-blur-sm animate-fade-in">
      <div className="bg-white rounded-lg shadow-2xl max-w-lg w-full overflow-hidden relative flex flex-col">
        {/* Header */}
        <div className="p-4 bg-purple-800 text-white flex items-center justify-between">
          <div className="flex items-center gap-2">
            <ShieldCheck size={20} />
            <h3 className="text-base font-semibold">Admin Service Console</h3>
          </div>
          <button onClick={onClose} className="p-1 hover:bg-white/20 rounded transition">
            <X size={18} />
          </button>
        </div>

        {/* Tabs */}
        <div className="flex border-b border-gray-200 bg-gray-50 text-xs font-semibold">
          <button
            onClick={() => { setActiveTab('create'); setError(''); setSuccess(''); }}
            className={`flex-1 py-2.5 text-center border-b-2 transition ${
              activeTab === 'create'
                ? 'border-purple-600 text-purple-700 bg-white'
                : 'border-transparent text-gray-500 hover:text-gray-700'
            }`}
          >
            Create Product
          </button>
          <button
            onClick={() => { setActiveTab('inventory'); setError(''); setSuccess(''); }}
            className={`flex-1 py-2.5 text-center border-b-2 transition ${
              activeTab === 'inventory'
                ? 'border-purple-600 text-purple-700 bg-white'
                : 'border-transparent text-gray-500 hover:text-gray-700'
            }`}
          >
            Update Stock
          </button>
          <button
            onClick={() => { setActiveTab('delete'); setError(''); setSuccess(''); }}
            className={`flex-1 py-2.5 text-center border-b-2 transition ${
              activeTab === 'delete'
                ? 'border-purple-600 text-purple-700 bg-white'
                : 'border-transparent text-gray-500 hover:text-gray-700'
            }`}
          >
            Delete Product
          </button>
        </div>

        {/* Body */}
        <div className="p-5 overflow-y-auto max-h-[75vh]">
          {!isAdmin && (
            <div className="mb-4 bg-amber-50 border border-amber-200 text-amber-900 p-3 rounded-lg text-xs flex items-center justify-between">
              <div>
                <span className="font-semibold block">Admin Role Required</span>
                <span className="text-gray-600">Backend /admin/** endpoints require a token with ADMIN role.</span>
              </div>
              <button
                type="button"
                onClick={() => {
                  onClose();
                  if (onOpenAuth) onOpenAuth();
                }}
                className="bg-purple-700 hover:bg-purple-800 text-white font-semibold px-3 py-1.5 rounded-lg text-xs transition shadow-sm whitespace-nowrap"
              >
                Sign In as Admin
              </button>
            </div>
          )}

          {error && (
            <div className="mb-4 bg-red-50 border border-red-200 text-red-700 p-2.5 rounded text-xs flex items-center gap-2">
              <AlertCircle size={15} />
              <span>{error}</span>
            </div>
          )}

          {success && (
            <div className="mb-4 bg-green-50 border border-green-200 text-green-700 p-2.5 rounded text-xs flex items-center gap-2">
              <CheckCircle size={15} />
              <span>{success}</span>
            </div>
          )}

          {activeTab === 'create' && (
            <form onSubmit={handleCreateProduct} className="space-y-3 text-xs">
              <div>
                <label className="block font-semibold text-gray-700 mb-1">Product Title</label>
                <input
                  type="text"
                  value={name}
                  onChange={(e) => setName(e.target.value)}
                  placeholder="e.g. OnePlus 12 5G"
                  required
                  className="w-full border border-gray-300 rounded p-2 focus:border-purple-600 outline-none"
                />
              </div>

              <div>
                <label className="block font-semibold text-gray-700 mb-1">Description</label>
                <textarea
                  value={description}
                  onChange={(e) => setDescription(e.target.value)}
                  placeholder="Product specifications and features..."
                  rows={3}
                  required
                  className="w-full border border-gray-300 rounded p-2 focus:border-purple-600 outline-none"
                />
              </div>

              <div className="grid grid-cols-3 gap-2">
                <div>
                  <label className="block font-semibold text-gray-700 mb-1">Price (₹)</label>
                  <input
                    type="number"
                    step="0.01"
                    value={price}
                    onChange={(e) => setPrice(e.target.value)}
                    placeholder="64999"
                    required
                    className="w-full border border-gray-300 rounded p-2 focus:border-purple-600 outline-none"
                  />
                </div>

                <div>
                  <label className="block font-semibold text-gray-700 mb-1">Category</label>
                  <select
                    value={category}
                    onChange={(e) => setCategory(e.target.value)}
                    className="w-full border border-gray-300 rounded p-2 focus:border-purple-600 outline-none"
                  >
                    {CATEGORIES.filter(c => c !== 'All').map((cat) => (
                      <option key={cat} value={cat}>{cat}</option>
                    ))}
                  </select>
                </div>

                <div>
                  <label className="block font-semibold text-gray-700 mb-1">Stock Qty</label>
                  <input
                    type="number"
                    value={quantity}
                    onChange={(e) => setQuantity(e.target.value)}
                    placeholder="50"
                    required
                    className="w-full border border-gray-300 rounded p-2 focus:border-purple-600 outline-none"
                  />
                </div>
              </div>

              <button
                type="submit"
                disabled={loading}
                className="w-full mt-2 bg-purple-700 hover:bg-purple-800 text-white font-bold py-2.5 rounded flex items-center justify-center gap-2 transition disabled:opacity-50"
              >
                {loading ? <Loader2 size={14} className="animate-spin" /> : <PlusCircle size={14} />}
                <span>Publish to Product-Service</span>
              </button>
            </form>
          )}

          {activeTab === 'inventory' && (
            <form onSubmit={handleUpdateInventory} className="space-y-3 text-xs">
              <div>
                <label className="block font-semibold text-gray-700 mb-1">Product ID</label>
                <input
                  type="text"
                  value={targetProductId}
                  onChange={(e) => setTargetProductId(e.target.value)}
                  placeholder="UUID or ID of the product"
                  required
                  className="w-full border border-gray-300 rounded p-2 focus:border-purple-600 outline-none"
                />
              </div>

              <div>
                <label className="block font-semibold text-gray-700 mb-1">New Stock Count</label>
                <input
                  type="number"
                  value={stockAmount}
                  onChange={(e) => setStockAmount(e.target.value)}
                  placeholder="100"
                  required
                  className="w-full border border-gray-300 rounded p-2 focus:border-purple-600 outline-none"
                />
              </div>

              <button
                type="submit"
                disabled={loading}
                className="w-full mt-2 bg-purple-700 hover:bg-purple-800 text-white font-bold py-2.5 rounded flex items-center justify-center gap-2 transition disabled:opacity-50"
              >
                {loading ? <Loader2 size={14} className="animate-spin" /> : <PackagePlus size={14} />}
                <span>Update Inventory Service</span>
              </button>
            </form>
          )}

          {activeTab === 'delete' && (
            <form onSubmit={handleDeleteProduct} className="space-y-3 text-xs">
              <div>
                <label className="block font-semibold text-gray-700 mb-1">Product ID to Delete</label>
                <input
                  type="text"
                  value={targetProductId}
                  onChange={(e) => setTargetProductId(e.target.value)}
                  placeholder="UUID or ID of the product"
                  required
                  className="w-full border border-gray-300 rounded p-2 focus:border-red-600 outline-none"
                />
              </div>

              <button
                type="submit"
                disabled={loading}
                className="w-full mt-2 bg-red-600 hover:bg-red-700 text-white font-bold py-2.5 rounded flex items-center justify-center gap-2 transition disabled:opacity-50"
              >
                {loading ? <Loader2 size={14} className="animate-spin" /> : <Trash2 size={14} />}
                <span>Delete from Catalog</span>
              </button>
            </form>
          )}
        </div>
      </div>
    </div>
  );
}
