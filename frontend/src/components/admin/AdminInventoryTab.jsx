import React, { useEffect, useState, useCallback } from 'react';
import {
  Search,
  RefreshCw,
  AlertTriangle,
  AlertCircle,
  CheckCircle,
  Loader2,
  ChevronLeft,
  ChevronRight,
  Boxes,
  Save,
} from 'lucide-react';
import { api } from '../../api/client';
import { INVENTORY_STATUS_STYLES } from './adminUtils';

export default function AdminInventoryTab({ refreshSignal }) {
  const [items, setItems] = useState([]);
  const [summary, setSummary] = useState(null);
  const [productMap, setProductMap] = useState({});
  const [page, setPage] = useState(0);
  const [totalPages, setTotalPages] = useState(1);
  const [totalElements, setTotalElements] = useState(0);

  const [searchInput, setSearchInput] = useState('');
  const [searchQuery, setSearchQuery] = useState('');
  const [statusFilter, setStatusFilter] = useState('');
  const [lowStockOnly, setLowStockOnly] = useState(false);
  const [threshold, setThreshold] = useState(10);

  const [draftStock, setDraftStock] = useState({});
  const [savingId, setSavingId] = useState(null);
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState('');
  const [feedback, setFeedback] = useState('');

  useEffect(() => {
    const timer = setTimeout(() => {
      setSearchQuery(searchInput.trim());
      setPage(0);
    }, 300);
    return () => clearTimeout(timer);
  }, [searchInput]);

  const loadInventory = useCallback(async () => {
    setLoading(true);
    setError('');
    try {
      const [listRes, summaryRes, productsRes] = await Promise.allSettled([
        api.admin.getInventoryList({
          page,
          size: 15,
          search: searchQuery,
          status: statusFilter,
          lowStockOnly,
          threshold,
        }),
        api.admin.getInventorySummary(threshold),
        api.admin.getProducts({ page: 0, size: 200 }),
      ]);

      if (listRes.status === 'fulfilled') {
        const content = listRes.value?.content || [];
        setItems(content);
        setTotalPages(Math.max(1, listRes.value?.totalPages || 1));
        setTotalElements(listRes.value?.totalElements ?? 0);
        setDraftStock((prev) => {
          const next = { ...prev };
          content.forEach((inv) => {
            next[inv.productId] = String(inv.availableQuantity ?? 0);
          });
          return next;
        });
      } else {
        throw listRes.reason;
      }

      if (summaryRes.status === 'fulfilled') {
        setSummary(summaryRes.value);
      }

      if (productsRes.status === 'fulfilled') {
        const map = {};
        (productsRes.value?.content || []).forEach((p) => {
          map[p.productId] = p;
        });
        setProductMap(map);
      }
    } catch (err) {
      setError(err.message || 'Failed to load inventory records.');
    } finally {
      setLoading(false);
    }
  }, [page, searchQuery, statusFilter, lowStockOnly, threshold]);

  useEffect(() => {
    loadInventory();
  }, [loadInventory, refreshSignal]);

  const handleSaveStock = async (productId, explicitValue = null) => {
    const raw = explicitValue !== null ? explicitValue : draftStock[productId];
    const parsed = Number.parseInt(raw, 10);
    if (!Number.isInteger(parsed) || parsed < 0) {
      setError('Stock quantity must be a non-negative whole number.');
      return;
    }

    setSavingId(productId);
    setError('');
    setFeedback('');
    try {
      const updated = await api.admin.updateInventory(productId, parsed);
      setItems((prev) =>
        prev.map((item) =>
          item.productId === productId
            ? {
                ...item,
                availableQuantity: updated.availableQuantity,
                reservedQuantity: updated.reservedQuantity,
                status: updated.status,
              }
            : item
        )
      );
      setDraftStock((prev) => ({ ...prev, [productId]: String(updated.availableQuantity) }));
      setFeedback(`Stock for ${productId} updated to ${updated.availableQuantity} units.`);
      // Refresh summary counts silently
      api.admin.getInventorySummary(threshold).then(setSummary).catch(() => {});
    } catch (err) {
      setError(err.message || `Failed to update stock for ${productId}.`);
    } finally {
      setSavingId(null);
    }
  };

  const adjustDraft = (productId, delta, currentVal) => {
    const base = Number.parseInt(draftStock[productId] ?? currentVal ?? 0, 10);
    const next = Math.max(0, (Number.isInteger(base) ? base : 0) + delta);
    setDraftStock((prev) => ({ ...prev, [productId]: String(next) }));
  };

  const getHealthBadge = (inv) => {
    if (inv.status === 'INACTIVE') {
      return { label: 'Inactive', cls: 'bg-slate-100 text-slate-500' };
    }
    if ((inv.availableQuantity ?? 0) === 0) {
      return { label: 'Out of Stock', cls: 'bg-red-100 text-red-700' };
    }
    if ((inv.availableQuantity ?? 0) <= threshold) {
      return { label: 'Low Stock', cls: 'bg-amber-100 text-amber-800' };
    }
    return { label: 'In Stock', cls: 'bg-emerald-100 text-emerald-700' };
  };

  return (
    <div className="space-y-4">
      <div className="flex flex-wrap items-center justify-between gap-3">
        <div>
          <h2 className="text-lg font-bold text-slate-900">Inventory Management</h2>
          <p className="text-xs text-slate-500">
            Monitor available and reserved stock across SKUs, spot low-stock items, and restock inline.
          </p>
        </div>
        <button
          type="button"
          onClick={loadInventory}
          disabled={loading}
          className="inline-flex items-center gap-1.5 px-3 py-1.5 text-xs font-medium rounded-lg border border-slate-200 bg-white text-slate-700 hover:bg-slate-50 transition"
        >
          <RefreshCw size={13} className={loading ? 'animate-spin' : ''} />
          <span>Refresh</span>
        </button>
      </div>

      {summary && (
        <div className="grid grid-cols-2 sm:grid-cols-5 gap-3 text-xs">
          <div className="bg-white rounded-xl border border-slate-200 p-3.5 shadow-sm">
            <span className="text-[11px] text-slate-500 block">Active SKUs</span>
            <span className="text-xl font-bold text-slate-900">{summary.activeSkus}</span>
            <span className="block text-[10px] text-slate-400">{summary.inactiveSkus} inactive</span>
          </div>
          <div className="bg-white rounded-xl border border-slate-200 p-3.5 shadow-sm">
            <span className="text-[11px] text-slate-500 block">Available Units</span>
            <span className="text-xl font-bold text-indigo-700">
              {(summary.totalAvailableUnits ?? 0).toLocaleString('en-IN')}
            </span>
          </div>
          <div className="bg-white rounded-xl border border-slate-200 p-3.5 shadow-sm">
            <span className="text-[11px] text-slate-500 block">Reserved Units</span>
            <span className="text-xl font-bold text-slate-800">
              {(summary.totalReservedUnits ?? 0).toLocaleString('en-IN')}
            </span>
          </div>
          <div className="bg-white rounded-xl border border-amber-200 bg-amber-50/40 p-3.5 shadow-sm">
            <span className="text-[11px] text-amber-700 block">Low Stock (≤ {threshold})</span>
            <span className="text-xl font-bold text-amber-800">{summary.lowStockCount}</span>
          </div>
          <div className="bg-white rounded-xl border border-red-200 bg-red-50/40 p-3.5 shadow-sm">
            <span className="text-[11px] text-red-700 block">Out of Stock</span>
            <span className="text-xl font-bold text-red-700">{summary.outOfStockCount}</span>
          </div>
        </div>
      )}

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
        <div className="flex flex-wrap items-center justify-between gap-3">
          <div className="flex flex-wrap items-center gap-2">
            <div className="relative w-60">
              <Search size={14} className="absolute left-3 top-1/2 -translate-y-1/2 text-slate-400" />
              <input
                type="text"
                aria-label="Search inventory by Product ID"
                value={searchInput}
                onChange={(e) => setSearchInput(e.target.value)}
                placeholder="Filter by Product ID..."
                className="w-full pl-9 pr-3 py-1.5 text-xs border border-slate-300 rounded-lg focus:outline-none focus:border-indigo-500"
              />
            </div>

            <select
              aria-label="Filter inventory status"
              value={statusFilter}
              onChange={(e) => {
                setStatusFilter(e.target.value);
                setPage(0);
              }}
              className="text-xs border border-slate-300 rounded-lg px-2.5 py-1.5 bg-white focus:outline-none focus:border-indigo-500"
            >
              <option value="">All Statuses</option>
              <option value="ACTIVE">Active</option>
              <option value="INACTIVE">Inactive</option>
            </select>

            <label className="inline-flex items-center gap-1.5 text-xs font-medium text-slate-700 bg-slate-50 border border-slate-200 px-2.5 py-1.5 rounded-lg cursor-pointer">
              <input
                type="checkbox"
                checked={lowStockOnly}
                onChange={(e) => {
                  setLowStockOnly(e.target.checked);
                  setPage(0);
                }}
                className="rounded border-slate-300 text-amber-600 focus:ring-amber-500"
              />
              <AlertTriangle size={12} className="text-amber-600" />
              <span>Low stock only</span>
            </label>
          </div>

          <div className="flex items-center gap-1.5 text-xs text-slate-600">
            <span>Low-stock threshold:</span>
            <select
              aria-label="Low stock threshold"
              value={threshold}
              onChange={(e) => {
                setThreshold(Number(e.target.value));
                setPage(0);
              }}
              className="border border-slate-300 rounded-lg px-2 py-1 text-xs bg-white"
            >
              <option value={5}>≤ 5</option>
              <option value={10}>≤ 10</option>
              <option value={25}>≤ 25</option>
              <option value={50}>≤ 50</option>
            </select>
          </div>
        </div>

        <div className="overflow-x-auto">
          <table className="w-full text-left border-collapse text-xs">
            <thead>
              <tr className="border-b border-slate-200 text-[11px] uppercase tracking-wider text-slate-500 bg-slate-50">
                <th className="py-2.5 px-3 font-semibold">Product / SKU</th>
                <th className="py-2.5 px-3 font-semibold">Status</th>
                <th className="py-2.5 px-3 font-semibold">Health</th>
                <th className="py-2.5 px-3 font-semibold">Available</th>
                <th className="py-2.5 px-3 font-semibold">Reserved</th>
                <th className="py-2.5 px-3 font-semibold text-right">Adjust Stock</th>
              </tr>
            </thead>
            <tbody className="divide-y divide-slate-100">
              {loading ? (
                <tr>
                  <td colSpan={6} className="py-12 text-center text-slate-400">
                    <Loader2 size={20} className="animate-spin mx-auto mb-1 text-indigo-600" />
                    Loading inventory...
                  </td>
                </tr>
              ) : items.length === 0 ? (
                <tr>
                  <td colSpan={6} className="py-12 text-center text-slate-400">
                    <Boxes size={28} className="mx-auto mb-1 text-slate-300" />
                    No inventory records match the current filters.
                  </td>
                </tr>
              ) : (
                items.map((inv) => {
                  const product = productMap[inv.productId];
                  const health = getHealthBadge(inv);
                  const draftVal = draftStock[inv.productId] ?? String(inv.availableQuantity ?? 0);
                  const isDirty = Number.parseInt(draftVal, 10) !== inv.availableQuantity;

                  return (
                    <tr key={inv.productId} className="hover:bg-slate-50/80 transition">
                      <td className="py-2.5 px-3">
                        <p className="font-semibold text-slate-900">
                          {product?.name || inv.productId}
                        </p>
                        <p className="text-[11px] font-mono text-slate-500">
                          {inv.productId}
                          {product?.category ? ` · ${product.category}` : ''}
                        </p>
                      </td>
                      <td className="py-2.5 px-3">
                        <span
                          className={`inline-block px-2 py-0.5 text-[10px] font-bold rounded-full border ${
                            INVENTORY_STATUS_STYLES[inv.status] || 'bg-slate-100 text-slate-600'
                          }`}
                        >
                          {inv.status}
                        </span>
                      </td>
                      <td className="py-2.5 px-3">
                        <span className={`inline-block px-2 py-0.5 text-[10px] font-bold rounded-full ${health.cls}`}>
                          {health.label}
                        </span>
                      </td>
                      <td className="py-2.5 px-3 font-bold text-slate-900">
                        {inv.availableQuantity}
                      </td>
                      <td className="py-2.5 px-3 text-slate-600">{inv.reservedQuantity ?? 0}</td>
                      <td className="py-2.5 px-3 text-right whitespace-nowrap">
                        <div className="inline-flex items-center gap-1.5">
                          <button
                            type="button"
                            onClick={() => adjustDraft(inv.productId, 10, inv.availableQuantity)}
                            className="px-2 py-1 rounded border border-slate-200 text-slate-700 hover:bg-slate-100 text-[11px] font-semibold"
                            title="Add 10 units to draft"
                          >
                            +10
                          </button>
                          <button
                            type="button"
                            onClick={() => adjustDraft(inv.productId, 50, inv.availableQuantity)}
                            className="px-2 py-1 rounded border border-slate-200 text-slate-700 hover:bg-slate-100 text-[11px] font-semibold"
                            title="Add 50 units to draft"
                          >
                            +50
                          </button>
                          <input
                            type="number"
                            min="0"
                            aria-label={`Stock quantity for ${inv.productId}`}
                            value={draftVal}
                            onChange={(e) =>
                              setDraftStock((prev) => ({
                                ...prev,
                                [inv.productId]: e.target.value,
                              }))
                            }
                            className="w-20 px-2 py-1 border border-slate-300 rounded-lg text-xs text-right font-mono focus:outline-none focus:border-indigo-500"
                          />
                          <button
                            type="button"
                            disabled={savingId === inv.productId || !isDirty}
                            onClick={() => handleSaveStock(inv.productId)}
                            className="inline-flex items-center gap-1 px-2.5 py-1 rounded-lg bg-indigo-600 hover:bg-indigo-700 text-white font-semibold disabled:opacity-40 transition"
                          >
                            {savingId === inv.productId ? (
                              <Loader2 size={12} className="animate-spin" />
                            ) : (
                              <Save size={12} />
                            )}
                            <span>Save</span>
                          </button>
                        </div>
                      </td>
                    </tr>
                  );
                })
              )}
            </tbody>
          </table>
        </div>

        <div className="flex items-center justify-between pt-2 border-t border-slate-100 text-xs text-slate-500">
          <span>
            Showing {items.length} of {totalElements} SKUs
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
    </div>
  );
}
