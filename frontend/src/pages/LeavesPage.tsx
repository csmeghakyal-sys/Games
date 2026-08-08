import { useEffect, useState } from 'react';
import { format, parseISO } from 'date-fns';
import { Plus, X } from 'lucide-react';
import { api } from '../api';
import { LeaveBalance, LeaveRequest, LeaveType } from '../types';

export default function LeavesPage() {
  const [balances, setBalances] = useState<LeaveBalance[]>([]);
  const [requests, setRequests] = useState<LeaveRequest[]>([]);
  const [types, setTypes] = useState<LeaveType[]>([]);
  const [showForm, setShowForm] = useState(false);
  const [form, setForm] = useState({ leave_type_id: '', start_date: '', end_date: '', reason: '' });
  const [error, setError] = useState('');
  const [loading, setLoading] = useState(false);

  const loadData = async () => {
    const [b, r, t] = await Promise.all([
      api.leaves.balances(),
      api.leaves.requests(),
      api.leaves.types(),
    ]);
    setBalances(b);
    setRequests(r);
    setTypes(t);
  };

  useEffect(() => { loadData().catch(console.error); }, []);

  const handleSubmit = async (e: React.FormEvent) => {
    e.preventDefault();
    setError('');
    setLoading(true);
    try {
      await api.leaves.createRequest(form);
      setShowForm(false);
      setForm({ leave_type_id: '', start_date: '', end_date: '', reason: '' });
      await loadData();
    } catch (err) {
      setError(err instanceof Error ? err.message : 'Failed to submit request');
    } finally {
      setLoading(false);
    }
  };

  const handleCancel = async (id: string) => {
    if (!confirm('Are you sure you want to cancel this leave request?')) return;
    try {
      await api.leaves.cancel(id);
      await loadData();
    } catch (err) {
      alert(err instanceof Error ? err.message : 'Failed to cancel');
    }
  };

  const statusColor = (status: string) => {
    switch (status) {
      case 'approved': return 'bg-green-100 text-green-700';
      case 'rejected': return 'bg-red-100 text-red-700';
      case 'pending': return 'bg-yellow-100 text-yellow-700';
      case 'cancelled': return 'bg-gray-100 text-gray-700';
      default: return 'bg-gray-100 text-gray-700';
    }
  };

  return (
    <div className="space-y-6">
      <div className="flex items-center justify-between">
        <div>
          <h1 className="text-2xl font-bold text-gray-900">Leave Management</h1>
          <p className="text-gray-500">Manage your leave requests and balances</p>
        </div>
        <button className="btn-primary" onClick={() => setShowForm(true)}>
          <Plus className="w-4 h-4" /> Request Leave
        </button>
      </div>

      <div className="grid grid-cols-1 sm:grid-cols-2 lg:grid-cols-4 gap-4">
        {balances.map(b => (
          <div key={b.id} className="card">
            <h3 className="text-sm font-medium text-gray-500">{b.leave_type_name}</h3>
            <p className="text-3xl font-bold text-gray-900 mt-1">{b.total_days - b.used_days}</p>
            <p className="text-xs text-gray-400 mt-1">of {b.total_days} days remaining</p>
            <div className="w-full bg-gray-200 rounded-full h-1.5 mt-3">
              <div
                className="bg-primary-500 h-1.5 rounded-full"
                style={{ width: `${((b.total_days - b.used_days) / b.total_days) * 100}%` }}
              />
            </div>
          </div>
        ))}
      </div>

      {showForm && (
        <div className="fixed inset-0 bg-black/50 z-50 flex items-center justify-center p-4">
          <div className="bg-white rounded-xl shadow-xl w-full max-w-md p-6">
            <div className="flex items-center justify-between mb-4">
              <h2 className="text-lg font-semibold">New Leave Request</h2>
              <button onClick={() => setShowForm(false)} className="p-1 hover:bg-gray-100 rounded">
                <X className="w-5 h-5" />
              </button>
            </div>

            {error && (
              <div className="mb-4 p-3 bg-red-50 text-red-700 rounded-lg text-sm">{error}</div>
            )}

            <form onSubmit={handleSubmit} className="space-y-4">
              <div>
                <label className="label">Leave Type</label>
                <select
                  className="input"
                  value={form.leave_type_id}
                  onChange={e => setForm({ ...form, leave_type_id: e.target.value })}
                  required
                >
                  <option value="">Select type</option>
                  {types.map(t => (
                    <option key={t.id} value={t.id}>{t.name}</option>
                  ))}
                </select>
              </div>
              <div className="grid grid-cols-2 gap-3">
                <div>
                  <label className="label">Start Date</label>
                  <input type="date" className="input" value={form.start_date}
                    onChange={e => setForm({ ...form, start_date: e.target.value })} required />
                </div>
                <div>
                  <label className="label">End Date</label>
                  <input type="date" className="input" value={form.end_date}
                    onChange={e => setForm({ ...form, end_date: e.target.value })} required />
                </div>
              </div>
              <div>
                <label className="label">Reason</label>
                <textarea className="input" rows={3} value={form.reason}
                  onChange={e => setForm({ ...form, reason: e.target.value })} required
                  placeholder="Please provide a reason for your leave request" />
              </div>
              <div className="flex gap-3 pt-2">
                <button type="button" className="btn-secondary flex-1" onClick={() => setShowForm(false)}>Cancel</button>
                <button type="submit" className="btn-primary flex-1" disabled={loading}>
                  {loading ? 'Submitting...' : 'Submit Request'}
                </button>
              </div>
            </form>
          </div>
        </div>
      )}

      <div className="card">
        <h2 className="text-lg font-semibold mb-4">My Leave Requests</h2>
        <div className="overflow-x-auto">
          <table className="w-full text-sm">
            <thead>
              <tr className="border-b border-gray-200">
                <th className="text-left py-3 px-2 font-medium text-gray-500">Type</th>
                <th className="text-left py-3 px-2 font-medium text-gray-500">From</th>
                <th className="text-left py-3 px-2 font-medium text-gray-500">To</th>
                <th className="text-left py-3 px-2 font-medium text-gray-500">Days</th>
                <th className="text-left py-3 px-2 font-medium text-gray-500">Reason</th>
                <th className="text-left py-3 px-2 font-medium text-gray-500">Status</th>
                <th className="text-left py-3 px-2 font-medium text-gray-500">Actions</th>
              </tr>
            </thead>
            <tbody>
              {requests.map(r => (
                <tr key={r.id} className="border-b border-gray-100">
                  <td className="py-3 px-2 font-medium">{r.leave_type_name}</td>
                  <td className="py-3 px-2">{format(parseISO(r.start_date), 'MMM d, yyyy')}</td>
                  <td className="py-3 px-2">{format(parseISO(r.end_date), 'MMM d, yyyy')}</td>
                  <td className="py-3 px-2">{r.days}</td>
                  <td className="py-3 px-2 max-w-[200px] truncate">{r.reason}</td>
                  <td className="py-3 px-2">
                    <span className={`px-2 py-0.5 rounded-full text-xs font-medium ${statusColor(r.status)}`}>
                      {r.status}
                    </span>
                  </td>
                  <td className="py-3 px-2">
                    {['pending', 'approved'].includes(r.status) && (
                      <button className="text-red-600 hover:text-red-800 text-xs font-medium" onClick={() => handleCancel(r.id)}>
                        Cancel
                      </button>
                    )}
                  </td>
                </tr>
              ))}
              {requests.length === 0 && (
                <tr><td colSpan={7} className="py-8 text-center text-gray-500">No leave requests yet</td></tr>
              )}
            </tbody>
          </table>
        </div>
      </div>
    </div>
  );
}
