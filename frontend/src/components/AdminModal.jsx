import React, { useState } from 'react';
import {
  X,
  ShieldCheck,
  PlusCircle,
  Pencil,
  Trash2,
  PackagePlus,
  AlertCircle,
  CheckCircle,
  Loader2,
} from 'lucide-react';
import { useDialog } from '../hooks/useDialog';
import { api } from '../api/client';
import { CATEGORIES } from '../api/mockData';
import { useAuth } from '../context/AuthContext';

export default function AdminModal({
  onClose,
  onProductCreated,
  onOpenAuth,
  catalogProducts = [],
}) {
  const dialogRef = useDialog(onClose);
  const { isAdmin } = useAuth();
  const [activeTab, setActiveTab] = useState('create');
  const [loading, setLoading] = useState(false);
  const [error, setError] = useState('');
  const [success, setSuccess] = useState('');

  const [name, setName] = useState('');
  const [description, setDescription] = useState('');
  const [image, setImage] = useState('');
  const [price, setPrice] = useState('');
  const [category, setCategory] = useState('Electronics');
  const [quantity, setQuantity] = useState('50');
  const [active, setActive] = useState(true);

  const [targetProductId, setTargetProductId] = useState('');
  const [stockAmount, setStockAmount] = useState('');

  const switchTab = (tab) => {
    setActiveTab(tab);
    setError('');
    setSuccess('');
  };

  const handleSelectExistingProduct = (productId) => {
    setTargetProductId(productId);
    const found = catalogProducts.find((p) => p.productId === productId);
    if (found) {
      setName(found.name || '');
      setDescription(found.description || '');
      setImage(found.image || '');
      setPrice(found.price !== undefined && found.price !== null ? String(found.price) : '');
      setCategory(found.category || 'Electronics');
      setActive(found.active !== false);
    }
  };

  const handleSaveProduct = async (e) => {
    e.preventDefault();
    setLoading(true);
    setError('');
    setSuccess('');

    try {
      const parsedPrice = Number.parseFloat(price);
      if (!Number.isFinite(parsedPrice) || parsedPrice < 0.01) {
        throw new Error('Price must be at least 0.01.');
      }

      if (activeTab === 'edit') {
        if (!targetProductId.trim()) {
          throw new Error('Select or enter a Product ID to edit.');
        }
        const result = await api.admin.editProduct(targetProductId.trim(), {
          name: name.trim(),
          description: description.trim(),
          image: image.trim() || null,
          price: parsedPrice,
          category,
          active,
        });
        setSuccess(`Product ${result.productId || targetProductId} updated.`);
      } else {
        const parsedQuantity = Number.parseInt(quantity, 10);
        if (!Number.isInteger(parsedQuantity) || parsedQuantity < 0) {
          throw new Error('Initial stock must be zero or positive.');
        }
        const result = await api.admin.createProduct({
          name: name.trim(),
          description: description.trim(),
          image: image.trim() || null,
          price: parsedPrice,
          category,
          availableQuantity: parsedQuantity,
        });
        setSuccess(`Product created successfully (ID: ${result.productId}).`);
        setName('');
        setDescription('');
        setImage('');
        setPrice('');
        setQuantity('50');
      }

      if (onProductCreated) onProductCreated();
    } catch (err) {
      setError(err.message || 'Failed to save product.');
    } finally {
      setLoading(false);
    }
  };

  const handleDeleteProduct = async (e) => {
    e.preventDefault();
    if (!targetProductId.trim()) return;
    setLoading(true);
    setError('');
    setSuccess('');

    try {
      await api.admin.deleteProduct(targetProductId.trim());
      setSuccess(`Product ${targetProductId.trim()} deactivated.`);
      setTargetProductId('');
      if (onProductCreated) onProductCreated();
    } catch (err) {
      setError(err.message || 'Failed to deactivate product.');
    } finally {
      setLoading(false);
    }
  };

  const handleUpdateInventory = async (e) => {
    e.preventDefault();
    const parsedStock = Number.parseInt(stockAmount, 10);
    if (!targetProductId.trim() || !Number.isInteger(parsedStock) || parsedStock < 0) {
      setError('Enter a valid Product ID and non-negative stock quantity.');
      return;
    }

    setLoading(true);
    setError('');
    setSuccess('');

    try {
      await api.admin.updateInventory(targetProductId.trim(), parsedStock);
      setSuccess(`Stock for ${targetProductId.trim()} updated to ${parsedStock}.`);
    } catch (err) {
      setError(err.message || 'Failed to update inventory.');
    } finally {
      setLoading(false);
    }
  };

  return (
    <div
      ref={dialogRef}
      role="dialog"
      aria-modal="true"
      aria-label="Admin"
      tabIndex={-1}
      className="fixed inset-0 z-50 flex items-center justify-center p-4 bg-black/60 backdrop-blur-sm"
    >
      <div className="bg-white rounded-xl shadow-2xl max-w-lg w-full overflow-hidden relative flex flex-col">
        <div className="p-4 bg-purple-800 text-white flex items-center justify-between">
          <div className="flex items-center gap-2">
            <ShieldCheck size={20} />
            <h3 className="text-base font-semibold">Admin Catalog Console</h3>
          </div>
          <button
            type="button"
            aria-label="Close"
            onClick={onClose}
            className="p-1 hover:bg-white/20 rounded transition"
          >
            <X size={18} />
          </button>
        </div>

        <div className="flex border-b border-gray-200 bg-gray-50 text-xs font-semibold">
          {[
            { id: 'create', label: 'Create' },
            { id: 'edit', label: 'Edit' },
            { id: 'inventory', label: 'Stock' },
            { id: 'delete', label: 'Deactivate' },
          ].map((tab) => (
            <button
              key={tab.id}
              type="button"
              onClick={() => switchTab(tab.id)}
              className={`flex-1 py-2.5 text-center border-b-2 transition ${
                activeTab === tab.id
                  ? 'border-purple-600 text-purple-700 bg-white'
                  : 'border-transparent text-gray-500 hover:text-gray-700'
              }`}
            >
              {tab.label}
            </button>
          ))}
        </div>

        <div className="p-5 overflow-y-auto max-h-[75vh]">
          {!isAdmin && (
            <div className="mb-4 bg-amber-50 border border-amber-200 text-amber-900 p-3 rounded-lg text-xs flex items-center justify-between gap-2">
              <div>
                <span className="font-semibold block">Admin Role Required</span>
                <span className="text-gray-600">Sign in with an administrator account to manage catalog items.</span>
              </div>
              <button
                type="button"
                onClick={() => {
                  onClose();
                  if (onOpenAuth) onOpenAuth();
                }}
                className="bg-purple-700 hover:bg-purple-800 text-white font-semibold px-3 py-1.5 rounded-lg text-xs transition shadow-sm whitespace-nowrap"
              >
                Sign In
              </button>
            </div>
          )}

          {error && (
            <div
              role="alert"
              className="mb-4 bg-red-50 border border-red-200 text-red-700 p-2.5 rounded-lg text-xs flex items-center gap-2"
            >
              <AlertCircle size={15} className="shrink-0" />
              <span>{error}</span>
            </div>
          )}

          {success && (
            <div
              role="status"
              className="mb-4 bg-emerald-50 border border-emerald-200 text-emerald-700 p-2.5 rounded-lg text-xs flex items-center gap-2"
            >
              <CheckCircle size={15} className="shrink-0" />
              <span>{success}</span>
            </div>
          )}

          {(activeTab === 'create' || activeTab === 'edit') && (
            <form onSubmit={handleSaveProduct} className="space-y-3 text-xs">
              {activeTab === 'edit' && (
                <div className="space-y-2">
                  {catalogProducts.length > 0 && (
                    <div>
                      <label htmlFor="admin-product-select" className="block font-semibold text-gray-700 mb-1">
                        Select Existing Product
                      </label>
                      <select
                        id="admin-product-select"
                        value={targetProductId}
                        onChange={(e) => handleSelectExistingProduct(e.target.value)}
                        className="w-full border border-gray-300 rounded-lg p-2 focus:border-purple-600 outline-none"
                      >
                        <option value="">Choose a product...</option>
                        {catalogProducts.map((p) => (
                          <option key={p.productId} value={p.productId}>
                            {p.name} ({p.productId})
                          </option>
                        ))}
                      </select>
                    </div>
                  )}
                  <div>
                    <label htmlFor="admin-edit-id" className="block font-semibold text-gray-700 mb-1">
                      Product ID
                    </label>
                    <input
                      id="admin-edit-id"
                      type="text"
                      value={targetProductId}
                      onChange={(e) => setTargetProductId(e.target.value)}
                      placeholder="PRD-..."
                      required
                      className="w-full border border-gray-300 rounded-lg p-2 focus:border-purple-600 outline-none"
                    />
                  </div>
                </div>
              )}

              <div>
                <label htmlFor="admin-product-name" className="block font-semibold text-gray-700 mb-1">
                  Product Title
                </label>
                <input
                  id="admin-product-name"
                  type="text"
                  value={name}
                  onChange={(e) => setName(e.target.value)}
                  placeholder="e.g. Studio Wireless Headphones"
                  maxLength={200}
                  required
                  className="w-full border border-gray-300 rounded-lg p-2 focus:border-purple-600 outline-none"
                />
              </div>

              <div>
                <label htmlFor="admin-product-description" className="block font-semibold text-gray-700 mb-1">
                  Description
                </label>
                <textarea
                  id="admin-product-description"
                  value={description}
                  onChange={(e) => setDescription(e.target.value)}
                  placeholder="Product specifications and key details..."
                  rows={3}
                  maxLength={255}
                  required
                  className="w-full border border-gray-300 rounded-lg p-2 focus:border-purple-600 outline-none"
                />
              </div>

              <div>
                <label htmlFor="admin-product-image" className="block font-semibold text-gray-700 mb-1">
                  Image URL <span className="font-normal text-gray-400">(optional)</span>
                </label>
                <input
                  id="admin-product-image"
                  type="url"
                  value={image}
                  onChange={(e) => setImage(e.target.value)}
                  placeholder="https://example.com/product.jpg"
                  className="w-full border border-gray-300 rounded-lg p-2 focus:border-purple-600 outline-none"
                />
              </div>

              <div className={`grid gap-2 ${activeTab === 'create' ? 'grid-cols-3' : 'grid-cols-2'}`}>
                <div>
                  <label htmlFor="admin-product-price" className="block font-semibold text-gray-700 mb-1">
                    Price (₹)
                  </label>
                  <input
                    id="admin-product-price"
                    type="number"
                    min="0.01"
                    step="0.01"
                    value={price}
                    onChange={(e) => setPrice(e.target.value)}
                    placeholder="2499.00"
                    required
                    className="w-full border border-gray-300 rounded-lg p-2 focus:border-purple-600 outline-none"
                  />
                </div>

                <div>
                  <label htmlFor="admin-product-category" className="block font-semibold text-gray-700 mb-1">
                    Category
                  </label>
                  <select
                    id="admin-product-category"
                    value={category}
                    onChange={(e) => setCategory(e.target.value)}
                    className="w-full border border-gray-300 rounded-lg p-2 focus:border-purple-600 outline-none"
                  >
                    {CATEGORIES.filter((c) => c !== 'All').map((cat) => (
                      <option key={cat} value={cat}>
                        {cat}
                      </option>
                    ))}
                  </select>
                </div>

                {activeTab === 'create' && (
                  <div>
                    <label htmlFor="admin-product-stock" className="block font-semibold text-gray-700 mb-1">
                      Initial Stock
                    </label>
                    <input
                      id="admin-product-stock"
                      type="number"
                      min="0"
                      value={quantity}
                      onChange={(e) => setQuantity(e.target.value)}
                      placeholder="50"
                      required
                      className="w-full border border-gray-300 rounded-lg p-2 focus:border-purple-600 outline-none"
                    />
                  </div>
                )}
              </div>

              {activeTab === 'edit' && (
                <label className="flex items-center gap-2 pt-1 text-gray-700 font-medium cursor-pointer">
                  <input
                    type="checkbox"
                    checked={active}
                    onChange={(e) => setActive(e.target.checked)}
                    className="rounded border-gray-300 text-purple-700 focus:ring-purple-600"
                  />
                  <span>Product active in storefront</span>
                </label>
              )}

              <button
                type="submit"
                disabled={loading || !isAdmin}
                className="w-full mt-2 bg-purple-700 hover:bg-purple-800 text-white font-bold py-2.5 rounded-lg flex items-center justify-center gap-2 transition disabled:opacity-50"
              >
                {loading ? (
                  <Loader2 size={14} className="animate-spin" />
                ) : activeTab === 'edit' ? (
                  <Pencil size={14} />
                ) : (
                  <PlusCircle size={14} />
                )}
                <span>{activeTab === 'edit' ? 'Update Product' : 'Create Product'}</span>
              </button>
            </form>
          )}

          {activeTab === 'inventory' && (
            <form onSubmit={handleUpdateInventory} className="space-y-3 text-xs">
              <div>
                <label htmlFor="admin-inv-id" className="block font-semibold text-gray-700 mb-1">
                  Product ID
                </label>
                <input
                  id="admin-inv-id"
                  type="text"
                  value={targetProductId}
                  onChange={(e) => setTargetProductId(e.target.value)}
                  placeholder="PRD-..."
                  required
                  className="w-full border border-gray-300 rounded-lg p-2 focus:border-purple-600 outline-none"
                />
              </div>

              <div>
                <label htmlFor="admin-inv-qty" className="block font-semibold text-gray-700 mb-1">
                  Available Stock Count
                </label>
                <input
                  id="admin-inv-qty"
                  type="number"
                  min="0"
                  value={stockAmount}
                  onChange={(e) => setStockAmount(e.target.value)}
                  placeholder="100"
                  required
                  className="w-full border border-gray-300 rounded-lg p-2 focus:border-purple-600 outline-none"
                />
              </div>

              <button
                type="submit"
                disabled={loading || !isAdmin}
                className="w-full mt-2 bg-purple-700 hover:bg-purple-800 text-white font-bold py-2.5 rounded-lg flex items-center justify-center gap-2 transition disabled:opacity-50"
              >
                {loading ? <Loader2 size={14} className="animate-spin" /> : <PackagePlus size={14} />}
                <span>Update Stock</span>
              </button>
            </form>
          )}

          {activeTab === 'delete' && (
            <form onSubmit={handleDeleteProduct} className="space-y-3 text-xs">
              <div>
                <label htmlFor="admin-delete-id" className="block font-semibold text-gray-700 mb-1">
                  Product ID to Deactivate
                </label>
                <input
                  id="admin-delete-id"
                  type="text"
                  value={targetProductId}
                  onChange={(e) => setTargetProductId(e.target.value)}
                  placeholder="PRD-..."
                  required
                  className="w-full border border-gray-300 rounded-lg p-2 focus:border-red-600 outline-none"
                />
              </div>

              <button
                type="submit"
                disabled={loading || !isAdmin}
                className="w-full mt-2 bg-red-600 hover:bg-red-700 text-white font-bold py-2.5 rounded-lg flex items-center justify-center gap-2 transition disabled:opacity-50"
              >
                {loading ? <Loader2 size={14} className="animate-spin" /> : <Trash2 size={14} />}
                <span>Deactivate Product</span>
              </button>
            </form>
          )}
        </div>
      </div>
    </div>
  );
}
