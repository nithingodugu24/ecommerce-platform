import React, { useEffect, useState, useCallback } from 'react';
import {
  Search,
  RefreshCw,
  Shield,
  ShieldOff,
  UserCheck,
  UserX,
  AlertCircle,
  CheckCircle,
  Loader2,
  ChevronLeft,
  ChevronRight,
} from 'lucide-react';
import { api } from '../../api/client';
import { useAuth } from '../../context/AuthContext';
import { formatDateTime, USER_ROLE_STYLES, USER_STATUS_STYLES } from './adminUtils';

export default function AdminUsersTab({ refreshSignal }) {
  const { user: currentUser } = useAuth();
  const [users, setUsers] = useState([]);
  const [page, setPage] = useState(0);
  const [totalPages, setTotalPages] = useState(1);
  const [totalElements, setTotalElements] = useState(0);

  const [searchInput, setSearchInput] = useState('');
  const [searchQuery, setSearchQuery] = useState('');
  const [roleFilter, setRoleFilter] = useState('');
  const [statusFilter, setStatusFilter] = useState('');

  const [loading, setLoading] = useState(true);
  const [error, setError] = useState('');
  const [feedback, setFeedback] = useState('');
  const [busyUserId, setBusyUserId] = useState(null);
  const [pendingAction, setPendingAction] = useState(null); // { userId, type: 'status'|'role', nextValue, email }

  useEffect(() => {
    const timer = setTimeout(() => {
      setSearchQuery(searchInput.trim());
      setPage(0);
    }, 300);
    return () => clearTimeout(timer);
  }, [searchInput]);

  const loadUsers = useCallback(async () => {
    setLoading(true);
    setError('');
    try {
      const res = await api.admin.getUsers({
        page,
        size: 15,
        search: searchQuery,
        role: roleFilter,
        status: statusFilter,
      });
      setUsers(res?.content || []);
      setTotalPages(Math.max(1, res?.totalPages || 1));
      setTotalElements(res?.totalElements ?? 0);
    } catch (err) {
      setError(err.message || 'Failed to load users.');
    } finally {
      setLoading(false);
    }
  }, [page, searchQuery, roleFilter, statusFilter]);

  useEffect(() => {
    loadUsers();
  }, [loadUsers, refreshSignal]);

  const executeAction = async () => {
    if (!pendingAction) return;
    const { userId, type, nextValue, email } = pendingAction;
    setBusyUserId(userId);
    setError('');
    setFeedback('');

    try {
      const updated =
        type === 'status'
          ? await api.admin.updateUserStatus(userId, nextValue)
          : await api.admin.updateUserRole(userId, nextValue);

      setUsers((prev) => prev.map((u) => (u.userId === userId ? updated : u)));
      setFeedback(
        type === 'status'
          ? `Account ${email} is now ${updated.status}.`
          : `Role for ${email} updated to ${updated.role}.`
      );
      setPendingAction(null);
    } catch (err) {
      setError(err.message || 'Failed to update user.');
    } finally {
      setBusyUserId(null);
    }
  };

  return (
    <div className="space-y-4">
      <div className="flex flex-wrap items-center justify-between gap-3">
        <div>
          <h2 className="text-lg font-bold text-slate-900">User Management</h2>
          <p className="text-xs text-slate-500">
            Search accounts, enable or disable user access, and manage administrator privileges.
          </p>
        </div>
        <button
          type="button"
          onClick={loadUsers}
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

      {pendingAction && (
        <div className="bg-amber-50 border border-amber-300 text-amber-900 px-4 py-3 rounded-xl text-xs flex flex-wrap items-center justify-between gap-3">
          <span>
            Confirm changing{' '}
            <strong>{pendingAction.email}</strong>{' '}
            {pendingAction.type === 'status'
              ? `status to ${pendingAction.nextValue}`
              : `role to ${pendingAction.nextValue}`}
            ?
          </span>
          <div className="flex items-center gap-2">
            <button
              type="button"
              onClick={() => setPendingAction(null)}
              className="px-3 py-1 rounded-lg border border-amber-300 bg-white text-amber-900 hover:bg-amber-100 font-semibold"
            >
              Cancel
            </button>
            <button
              type="button"
              disabled={busyUserId === pendingAction.userId}
              onClick={executeAction}
              className="px-3 py-1 rounded-lg bg-amber-700 hover:bg-amber-800 text-white font-semibold disabled:opacity-50"
            >
              {busyUserId === pendingAction.userId ? 'Applying...' : 'Confirm'}
            </button>
          </div>
        </div>
      )}

      <div className="bg-white rounded-xl border border-slate-200 p-4 shadow-sm space-y-3">
        <div className="flex flex-wrap items-center gap-2">
          <div className="relative flex-1 min-w-[200px] max-w-xs">
            <Search size={14} className="absolute left-3 top-1/2 -translate-y-1/2 text-slate-400" />
            <input
              type="text"
              aria-label="Search users by email"
              value={searchInput}
              onChange={(e) => setSearchInput(e.target.value)}
              placeholder="Search by email..."
              className="w-full pl-9 pr-3 py-1.5 text-xs border border-slate-300 rounded-lg focus:outline-none focus:border-indigo-500"
            />
          </div>

          <select
            aria-label="Filter by role"
            value={roleFilter}
            onChange={(e) => {
              setRoleFilter(e.target.value);
              setPage(0);
            }}
            className="text-xs border border-slate-300 rounded-lg px-2.5 py-1.5 bg-white focus:outline-none focus:border-indigo-500"
          >
            <option value="">All Roles</option>
            <option value="ADMIN">Admin</option>
            <option value="USER">User</option>
          </select>

          <select
            aria-label="Filter by account status"
            value={statusFilter}
            onChange={(e) => {
              setStatusFilter(e.target.value);
              setPage(0);
            }}
            className="text-xs border border-slate-300 rounded-lg px-2.5 py-1.5 bg-white focus:outline-none focus:border-indigo-500"
          >
            <option value="">All Statuses</option>
            <option value="ACTIVE">Active</option>
            <option value="DISABLED">Disabled</option>
          </select>
        </div>

        <div className="overflow-x-auto">
          <table className="w-full text-left border-collapse text-xs">
            <thead>
              <tr className="border-b border-slate-200 text-[11px] uppercase tracking-wider text-slate-500 bg-slate-50">
                <th className="py-2.5 px-3 font-semibold">User</th>
                <th className="py-2.5 px-3 font-semibold">Role</th>
                <th className="py-2.5 px-3 font-semibold">Status</th>
                <th className="py-2.5 px-3 font-semibold">Joined</th>
                <th className="py-2.5 px-3 font-semibold text-right">Actions</th>
              </tr>
            </thead>
            <tbody className="divide-y divide-slate-100">
              {loading ? (
                <tr>
                  <td colSpan={5} className="py-12 text-center text-slate-400">
                    <Loader2 size={20} className="animate-spin mx-auto mb-1 text-indigo-600" />
                    Loading users...
                  </td>
                </tr>
              ) : users.length === 0 ? (
                <tr>
                  <td colSpan={5} className="py-12 text-center text-slate-400">
                    No users match the current filters.
                  </td>
                </tr>
              ) : (
                users.map((u) => {
                  const isSelf = currentUser?.userId && String(currentUser.userId) === String(u.userId);
                  const nextStatus = u.status === 'ACTIVE' ? 'DISABLED' : 'ACTIVE';
                  const nextRole = u.role === 'ADMIN' ? 'USER' : 'ADMIN';

                  return (
                    <tr key={u.userId} className="hover:bg-slate-50/80 transition">
                      <td className="py-2.5 px-3">
                        <div className="flex items-center gap-2">
                          <span className="font-semibold text-slate-900">{u.email}</span>
                          {isSelf && (
                            <span className="px-1.5 py-0.5 text-[10px] font-bold bg-indigo-50 text-indigo-700 rounded">
                              You
                            </span>
                          )}
                        </div>
                        <p className="text-[11px] font-mono text-slate-500">{u.userId}</p>
                      </td>
                      <td className="py-2.5 px-3">
                        <span
                          className={`inline-block px-2 py-0.5 text-[10px] font-bold rounded-full border ${
                            USER_ROLE_STYLES[u.role] || 'bg-slate-100 text-slate-700'
                          }`}
                        >
                          {u.role}
                        </span>
                      </td>
                      <td className="py-2.5 px-3">
                        <span
                          className={`inline-block px-2 py-0.5 text-[10px] font-bold rounded-full border ${
                            USER_STATUS_STYLES[u.status] || 'bg-slate-100 text-slate-700'
                          }`}
                        >
                          {u.status}
                        </span>
                      </td>
                      <td className="py-2.5 px-3 text-slate-500 whitespace-nowrap">
                        {formatDateTime(u.createdAt)}
                      </td>
                      <td className="py-2.5 px-3 text-right whitespace-nowrap">
                        <div className="inline-flex items-center gap-1.5">
                          <button
                            type="button"
                            disabled={isSelf || busyUserId === u.userId}
                            onClick={() =>
                              setPendingAction({
                                userId: u.userId,
                                email: u.email,
                                type: 'role',
                                nextValue: nextRole,
                              })
                            }
                            className="inline-flex items-center gap-1 px-2.5 py-1 rounded-lg border border-purple-200 text-purple-700 hover:bg-purple-50 font-medium disabled:opacity-40 transition"
                            title={isSelf ? 'Cannot change your own role' : `Set role to ${nextRole}`}
                          >
                            {u.role === 'ADMIN' ? <ShieldOff size={12} /> : <Shield size={12} />}
                            <span>{u.role === 'ADMIN' ? 'Make User' : 'Make Admin'}</span>
                          </button>

                          <button
                            type="button"
                            disabled={isSelf || busyUserId === u.userId}
                            onClick={() =>
                              setPendingAction({
                                userId: u.userId,
                                email: u.email,
                                type: 'status',
                                nextValue: nextStatus,
                              })
                            }
                            className={`inline-flex items-center gap-1 px-2.5 py-1 rounded-lg border font-medium disabled:opacity-40 transition ${
                              u.status === 'ACTIVE'
                                ? 'border-rose-200 text-rose-700 hover:bg-rose-50'
                                : 'border-emerald-200 text-emerald-700 hover:bg-emerald-50'
                            }`}
                            title={isSelf ? 'Cannot disable your own account' : `${nextStatus === 'DISABLED' ? 'Disable' : 'Enable'} user`}
                          >
                            {u.status === 'ACTIVE' ? <UserX size={12} /> : <UserCheck size={12} />}
                            <span>{u.status === 'ACTIVE' ? 'Disable' : 'Enable'}</span>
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
            Showing {users.length} of {totalElements} users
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
