import React, { useEffect, useState, useCallback } from 'react';
import {
  Search,
  PlusCircle,
  Pencil,
  Trash2,
  RefreshCw,
  AlertCircle,
  CheckCircle,
  Loader2,
  ChevronLeft,
  ChevronRight,
  X,
} from 'lucide-react';
import { api } from '../../api/client';
import { CATEGORIES } from '../../api/mockData';
import { formatCurrency } from './adminUtils';
import { FALLBACK_PRODUCT_IMAGE } from '../../utils/placeholderImage';

const EMPTY_FORM = {
  productId: '',
  name: '',
  description: '',
  image: '',
  price: '',
  category: 'Electronics',
  quantity: '50',
  active: true,
};

export default function AdminProductsTab({ onCatalogMutated, refreshSignal }) {
  const [products, setProducts] = useState([]);
  const [page, setPage] = useState(0);
  const [totalPages, setTotalPages] = useState(1);
  const [totalElements, setTotalElements] = useState(0);

  const [searchInput, setSearchInput] = useState('');
  const [searchQuery, setSearchQuery] = useState('');
  const [categoryFilter, setCategoryFilter] = useState('All');
  const [activeFilter, setActiveFilter] = useState('');

  const [loading, setLoading] = useState(true);
  const [error, setError] = useState('');
  const [feedback, setFeedback] = useState('');

  const [formMode, setFormMode] = useState(null); // null | 'create' | 'edit'
  const [form, setForm] = useState(EMPTY_FORM);
  const [saving, setSaving] = useState(false);
  const [confirmDeactivateId, setConfirmDeactivateId] = useState(null);
  const [deactivatingId, setDeactivatingId] = useState(null);

  useEffect(() => {
    const timer = setTimeout(() => {
      setSearchQuery(searchInput.trim());
      setPage(0);
    }, 300);
    return () => clearTimeout(timer);
  }, [searchInput]);

  const loadProducts = useCallback(async () => {
    setLoading(true);
    setError('');
    try {
      const res = await api.admin.getProducts({
        page,
        size: 15,
        category: categoryFilter,
        search: searchQuery,
        active: activeFilter === '' ? null : activeFilter === 'true',
      });
      setProducts(res?.content || []);
      setTotalPages(Math.max(1, res?.totalPages || 1));
      setTotalElements(res?.totalElements ?? 0);
    } catch (err) {
      setError(err.message || 'Failed to load catalog products.');
    } finally {
      setLoading(false);
    }
  }, [page, categoryFilter, searchQuery, activeFilter]);

  useEffect(() => {
    loadProducts();
  }, [loadProducts, refreshSignal]);

  const openCreate = () => {
    setForm(EMPTY_FORM);
    setFormMode('create');
    setError('');
    setFeedback('');
  };

  const openEdit = (product) => {
    setForm({
      productId: product.productId,
      name: product.name || '',
      description: product.description || '',
      image: product.image || '',
      price: product.price !== undefined && product.price !== null ? String(product.price) : '',
      category: product.category || 'Electronics',
      quantity: '50',
      active: product.active !== false,
    });
    setFormMode('edit');
    setError('');
    setFeedback('');
  };

  const handleSave = async (e) => {
    e.preventDefault();
    setSaving(true);
    setError('');
    setFeedback('');

    try {
      const parsedPrice = Number.parseFloat(form.price);
      if (!Number.isFinite(parsedPrice) || parsedPrice < 0.01) {
        throw new Error('Price must be at least 0.01.');
      }

      if (formMode === 'edit') {
        const updated = await api.admin.editProduct(form.productId, {
          name: form.name.trim(),
          description: form.description.trim(),
          image: form.image.trim() || null,
          price: parsedPrice,
          category: form.category,
          active: form.active,
        });
        setFeedback(`Product ${updated.productId || form.productId} updated.`);
      } else {
        const parsedQty = Number.parseInt(form.quantity, 10);
        if (!Number.isInteger(parsedQty) || parsedQty < 0) {
          throw new Error('Initial stock must be zero or positive.');
        }
        const created = await api.admin.createProduct({
          name: form.name.trim(),
          description: form.description.trim(),
          image: form.image.trim() || null,
          price: parsedPrice,
          category: form.category,
          availableQuantity: parsedQty,
        });
        setFeedback(`Product created (ID: ${created.productId}).`);
      }

      setFormMode(null);
      await loadProducts();
      if (onCatalogMutated) onCatalogMutated();
    } catch (err) {
      setError(err.message || 'Failed to save product.');
    } finally {
      setSaving(false);
    }
  };

  const handleDeactivate = async (productId) => {
    setDeactivatingId(productId);
    setError('');
    setFeedback('');
    try {
      await api.admin.deleteProduct(productId);
      setFeedback(`Product ${productId} deactivated.`);
      setConfirmDeactivateId(null);
      await loadProducts();
      if (onCatalogMutated) onCatalogMutated();
    } catch (err) {
      setError(err.message || 'Failed to deactivate product.');
    } finally {
      setDeactivatingId(null);
    }
  };

  return (
    <div className="space-y-4">
      <div className="flex flex-wrap items-center justify-between gap-3">
        <div>
          <h2 className="text-lg font-bold text-slate-900">Product Catalog</h2>
          <p className="text-xs text-slate-500">
            Create, edit, filter, and deactivate products across the storefront.
          </p>
        </div>
        <div className="flex items-center gap-2">
          <button
            type="button"
            onClick={loadProducts}
            disabled={loading}
            className="inline-flex items-center gap-1.5 px-3 py-1.5 text-xs font-medium rounded-lg border border-slate-200 bg-white text-slate-700 hover:bg-slate-50 transition"
          >
            <RefreshCw size={13} className={loading ? 'animate-spin' : ''} />
            <span>Refresh</span>
          </button>
          <button
            type="button"
            onClick={openCreate}
            className="inline-flex items-center gap-1.5 px-3.5 py-1.5 text-xs font-semibold rounded-lg bg-indigo-600 hover:bg-indigo-700 text-white shadow-sm transition"
          >
            <PlusCircle size={14} />
            <span>New Product</span>
          </button>
        </div>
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
        <div className="flex flex-wrap items-center gap-2">
          <div className="relative flex-1 min-w-[200px] max-w-xs">
            <Search size={14} className="absolute left-3 top-1/2 -translate-y-1/2 text-slate-400" />
            <input
              type="text"
              aria-label="Search products"
              value={searchInput}
              onChange={(e) => setSearchInput(e.target.value)}
              placeholder="Search by name or Product ID..."
              className="w-full pl-9 pr-3 py-1.5 text-xs border border-slate-300 rounded-lg focus:outline-none focus:border-indigo-500"
            />
          </div>

          <select
            aria-label="Filter by category"
            value={categoryFilter}
            onChange={(e) => {
              setCategoryFilter(e.target.value);
              setPage(0);
            }}
            className="text-xs border border-slate-300 rounded-lg px-2.5 py-1.5 bg-white focus:outline-none focus:border-indigo-500"
          >
            {CATEGORIES.map((cat) => (
              <option key={cat} value={cat}>
                {cat === 'All' ? 'All Categories' : cat}
              </option>
            ))}
          </select>

          <select
            aria-label="Filter by product status"
            value={activeFilter}
            onChange={(e) => {
              setActiveFilter(e.target.value);
              setPage(0);
            }}
            className="text-xs border border-slate-300 rounded-lg px-2.5 py-1.5 bg-white focus:outline-none focus:border-indigo-500"
          >
            <option value="">All Statuses</option>
            <option value="true">Active</option>
            <option value="false">Inactive</option>
          </select>
        </div>

        <div className="overflow-x-auto">
          <table className="w-full text-left border-collapse text-xs">
            <thead>
              <tr className="border-b border-slate-200 text-[11px] uppercase tracking-wider text-slate-500 bg-slate-50">
                <th className="py-2.5 px-3 font-semibold">Product</th>
                <th className="py-2.5 px-3 font-semibold">Category</th>
                <th className="py-2.5 px-3 font-semibold">Price</th>
                <th className="py-2.5 px-3 font-semibold">Status</th>
                <th className="py-2.5 px-3 font-semibold text-right">Actions</th>
              </tr>
            </thead>
            <tbody className="divide-y divide-slate-100">
              {loading ? (
                <tr>
                  <td colSpan={5} className="py-12 text-center text-slate-400">
                    <Loader2 size={20} className="animate-spin mx-auto mb-1 text-indigo-600" />
                    Loading catalog...
                  </td>
                </tr>
              ) : products.length === 0 ? (
                <tr>
                  <td colSpan={5} className="py-12 text-center text-slate-400">
                    No products match the current filters.
                  </td>
                </tr>
              ) : (
                products.map((product) => (
                  <tr key={product.productId} className="hover:bg-slate-50/80 transition">
                    <td className="py-2.5 px-3">
                      <div className="flex items-center gap-3">
                        <img
                          src={product.image || FALLBACK_PRODUCT_IMAGE}
                          alt={product.name}
                          onError={(e) => {
                            e.currentTarget.src = FALLBACK_PRODUCT_IMAGE;
                          }}
                          className="w-10 h-10 rounded-lg object-cover border border-slate-200 shrink-0 bg-slate-100"
                        />
                        <div className="min-w-0">
                          <p className="font-semibold text-slate-900 truncate max-w-[240px]">
                            {product.name}
                          </p>
                          <p className="text-[11px] font-mono text-slate-500">{product.productId}</p>
                        </div>
                      </div>
                    </td>
                    <td className="py-2.5 px-3 text-slate-700">{product.category}</td>
                    <td className="py-2.5 px-3 font-semibold text-slate-900">
                      {formatCurrency(product.price)}
                    </td>
                    <td className="py-2.5 px-3">
                      <span
                        className={`inline-block px-2 py-0.5 text-[10px] font-bold rounded-full border ${
                          product.active !== false
                            ? 'bg-emerald-50 text-emerald-700 border-emerald-200'
                            : 'bg-slate-100 text-slate-500 border-slate-200'
                        }`}
                      >
                        {product.active !== false ? 'ACTIVE' : 'INACTIVE'}
                      </span>
                    </td>
                    <td className="py-2.5 px-3 text-right whitespace-nowrap">
                      <div className="inline-flex items-center gap-1.5">
                        <button
                          type="button"
                          disabled={product.active === false}
                          onClick={() => openEdit(product)}
                          className="inline-flex items-center gap-1 px-2.5 py-1 rounded-lg border border-slate-200 text-slate-700 hover:bg-slate-100 font-medium disabled:opacity-40 transition"
                        >
                          <Pencil size={12} />
                          <span>Edit</span>
                        </button>
                        {product.active !== false && (
                          confirmDeactivateId === product.productId ? (
                            <div className="inline-flex items-center gap-1">
                              <button
                                type="button"
                                disabled={deactivatingId === product.productId}
                                onClick={() => handleDeactivate(product.productId)}
                                className="px-2 py-1 rounded-lg bg-rose-600 hover:bg-rose-700 text-white font-semibold disabled:opacity-50"
                              >
                                {deactivatingId === product.productId ? '...' : 'Confirm'}
                              </button>
                              <button
                                type="button"
                                onClick={() => setConfirmDeactivateId(null)}
                                className="px-2 py-1 rounded-lg border border-slate-200 text-slate-600 hover:bg-slate-100"
                              >
                                No
                              </button>
                            </div>
                          ) : (
                            <button
                              type="button"
                              onClick={() => setConfirmDeactivateId(product.productId)}
                              className="inline-flex items-center gap-1 px-2.5 py-1 rounded-lg border border-rose-200 text-rose-700 hover:bg-rose-50 font-medium transition"
                            >
                              <Trash2 size={12} />
                              <span>Deactivate</span>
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
            Showing {products.length} of {totalElements} products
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

      {formMode && (
        <div
          role="dialog"
          aria-modal="true"
          aria-label={formMode === 'edit' ? 'Edit Product' : 'Create Product'}
          className="fixed inset-0 z-50 flex items-center justify-center p-4 bg-black/50 backdrop-blur-sm"
        >
          <div className="bg-white rounded-2xl shadow-2xl max-w-lg w-full overflow-hidden">
            <div className="px-5 py-4 bg-slate-900 text-white flex items-center justify-between">
              <h3 className="text-sm font-bold">
                {formMode === 'edit' ? `Edit Product (${form.productId})` : 'Create New Product'}
              </h3>
              <button
                type="button"
                aria-label="Close product form"
                onClick={() => setFormMode(null)}
                className="p-1 rounded-lg hover:bg-white/10 transition"
              >
                <X size={18} />
              </button>
            </div>

            <form onSubmit={handleSave} className="p-5 space-y-3 text-xs">
              <div>
                <label htmlFor="admin-product-name" className="block font-semibold text-slate-700 mb-1">
                  Product Title
                </label>
                <input
                  id="admin-product-name"
                  type="text"
                  value={form.name}
                  onChange={(e) => setForm((f) => ({ ...f, name: e.target.value }))}
                  placeholder="e.g. Studio Wireless Headphones"
                  maxLength={200}
                  required
                  className="w-full border border-slate-300 rounded-lg p-2 focus:border-indigo-600 outline-none"
                />
              </div>

              <div>
                <label htmlFor="admin-product-description" className="block font-semibold text-slate-700 mb-1">
                  Description
                </label>
                <textarea
                  id="admin-product-description"
                  value={form.description}
                  onChange={(e) => setForm((f) => ({ ...f, description: e.target.value }))}
                  placeholder="Product specifications and key details..."
                  rows={3}
                  maxLength={255}
                  required
                  className="w-full border border-slate-300 rounded-lg p-2 focus:border-indigo-600 outline-none"
                />
              </div>

              <div>
                <label htmlFor="admin-product-image" className="block font-semibold text-slate-700 mb-1">
                  Image URL <span className="font-normal text-slate-400">(optional)</span>
                </label>
                <input
                  id="admin-product-image"
                  type="url"
                  value={form.image}
                  onChange={(e) => setForm((f) => ({ ...f, image: e.target.value }))}
                  placeholder="https://example.com/product.jpg"
                  className="w-full border border-slate-300 rounded-lg p-2 focus:border-indigo-600 outline-none"
                />
              </div>

              <div className={`grid gap-2 ${formMode === 'create' ? 'grid-cols-3' : 'grid-cols-2'}`}>
                <div>
                  <label htmlFor="admin-product-price" className="block font-semibold text-slate-700 mb-1">
                    Price (₹)
                  </label>
                  <input
                    id="admin-product-price"
                    type="number"
                    min="0.01"
                    step="0.01"
                    value={form.price}
                    onChange={(e) => setForm((f) => ({ ...f, price: e.target.value }))}
                    placeholder="2499.00"
                    required
                    className="w-full border border-slate-300 rounded-lg p-2 focus:border-indigo-600 outline-none"
                  />
                </div>

                <div>
                  <label htmlFor="admin-product-category" className="block font-semibold text-slate-700 mb-1">
                    Category
                  </label>
                  <select
                    id="admin-product-category"
                    value={form.category}
                    onChange={(e) => setForm((f) => ({ ...f, category: e.target.value }))}
                    className="w-full border border-slate-300 rounded-lg p-2 focus:border-indigo-600 outline-none"
                  >
                    {CATEGORIES.filter((c) => c !== 'All').map((cat) => (
                      <option key={cat} value={cat}>
                        {cat}
                      </option>
                    ))}
                  </select>
                </div>

                {formMode === 'create' && (
                  <div>
                    <label htmlFor="admin-product-stock" className="block font-semibold text-slate-700 mb-1">
                      Initial Stock
                    </label>
                    <input
                      id="admin-product-stock"
                      type="number"
                      min="0"
                      value={form.quantity}
                      onChange={(e) => setForm((f) => ({ ...f, quantity: e.target.value }))}
                      placeholder="50"
                      required
                      className="w-full border border-slate-300 rounded-lg p-2 focus:border-indigo-600 outline-none"
                    />
                  </div>
                )}
              </div>

              {formMode === 'edit' && (
                <label className="flex items-center gap-2 pt-1 text-slate-700 font-medium cursor-pointer">
                  <input
                    type="checkbox"
                    checked={form.active}
                    onChange={(e) => setForm((f) => ({ ...f, active: e.target.checked }))}
                    className="rounded border-slate-300 text-indigo-600 focus:ring-indigo-500"
                  />
                  <span>Product active in storefront</span>
                </label>
              )}

              <div className="pt-2 flex items-center justify-end gap-2">
                <button
                  type="button"
                  onClick={() => setFormMode(null)}
                  className="px-4 py-2 rounded-lg border border-slate-300 text-slate-700 hover:bg-slate-50 font-semibold"
                >
                  Cancel
                </button>
                <button
                  type="submit"
                  disabled={saving}
                  className="inline-flex items-center gap-1.5 px-4 py-2 rounded-lg bg-indigo-600 hover:bg-indigo-700 text-white font-semibold disabled:opacity-50"
                >
                  {saving && <Loader2 size={13} className="animate-spin" />}
                  <span>{formMode === 'edit' ? 'Update Product' : 'Create Product'}</span>
                </button>
              </div>
            </form>
          </div>
        </div>
      )}
    </div>
  );
}
