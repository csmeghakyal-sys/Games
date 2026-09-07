import { useEffect, useState } from 'react';
import { format, parseISO } from 'date-fns';
import { Check, X } from 'lucide-react';
import { api } from '../api';
import { LeaveRequest } from '../types';
import { formatDate } from '../utils/date';

export default function LeaveApprovalsPage() {
  const [requests, setRequests] = useState<LeaveRequest[]>([]);
  const [filter, setFilter] = useState('pending');
  const [reviewing, setReviewing] = useState<string | null>(null);
  const [notes, setNotes] = useState('');

  const loadRequests = async () => {
    const data = await api.leaves.requests(filter ? { status: filter } : undefined);
    setRequests(data);
  };

  useEffect(() => { loadRequests().catch(console.error); }, [filter]);

  const handleReview = async (id: string, status: 'approved' | 'rejected') => {
    try {
      await api.leaves.review(id, status, notes || undefined);
      setReviewing(null);
      setNotes('');
      await loadRequests();
    } catch (err) {
      alert(err instanceof Error ? err.message : 'Review failed');
    }
  };

  const statusColor = (status: string) => {
    switch (status) {
      case 'approved': return 'bg-green-100 text-green-700';
      case 'rejected': return 'bg-red-100 text-red-700';
      case 'pending': return 'bg-yellow-100 text-yellow-700';
      default: return 'bg-gray-100 text-gray-700';
    }
  };

  return (
    <div className="space-y-6">
      <div>
        <h1 className="text-2xl font-bold text-gray-900">Leave Approvals</h1>
        <p className="text-gray-500">Review and manage employee leave requests</p>
      </div>

      <div className="flex gap-2">
        {['pending', 'approved', 'rejected', ''].map(s => (
          <button
            key={s || 'all'}
            className={`px-4 py-2 rounded-lg text-sm font-medium transition-colors ${
              filter === s ? 'bg-primary-600 text-white' : 'bg-white text-gray-600 border border-gray-200 hover:bg-gray-50'
            }`}
            onClick={() => setFilter(s)}
          >
            {s ? s.charAt(0).toUpperCase() + s.slice(1) : 'All'}
          </button>
        ))}
      </div>

      <div className="space-y-4">
        {requests.map(r => (
          <div key={r.id} className="card">
            <div className="flex flex-wrap items-start justify-between gap-4">
              <div>
                <div className="flex items-center gap-3 mb-2">
                  <h3 className="font-semibold text-gray-900">{r.employee_name}</h3>
                  <span className="text-sm text-gray-500">{r.employee_id}</span>
                  <span className={`px-2 py-0.5 rounded-full text-xs font-medium ${statusColor(r.status)}`}>
                    {r.status}
                  </span>
                </div>
                <p className="text-sm text-gray-600">
                  <span className="font-medium">{r.leave_type_name}</span> &middot; {r.days} day{r.days > 1 ? 's' : ''}
                </p>
                <p className="text-sm text-gray-500 mt-1">
                  {formatDate(r.start_date, 'MMM d')} — {formatDate(r.end_date, 'MMM d, yyyy')}
                </p>
                <p className="text-sm text-gray-600 mt-2 bg-gray-50 p-3 rounded-lg">{r.reason}</p>
                {r.review_notes && (
                  <p className="text-sm text-gray-500 mt-2">Review notes: {r.review_notes}</p>
                )}
              </div>

              {r.status === 'pending' && (
                <div className="flex gap-2">
                  {reviewing === r.id ? (
                    <div className="space-y-2 w-64">
                      <textarea
                        className="input text-sm"
                        rows={2}
                        placeholder="Optional review notes..."
                        value={notes}
                        onChange={e => setNotes(e.target.value)}
                      />
                      <div className="flex gap-2">
                        <button className="btn-success flex-1 text-xs py-1.5" onClick={() => handleReview(r.id, 'approved')}>
                          <Check className="w-3 h-3" /> Approve
                        </button>
                        <button className="btn-danger flex-1 text-xs py-1.5" onClick={() => handleReview(r.id, 'rejected')}>
                          <X className="w-3 h-3" /> Reject
                        </button>
                      </div>
                    </div>
                  ) : (
                    <button className="btn-primary text-sm" onClick={() => setReviewing(r.id)}>
                      Review
                    </button>
                  )}
                </div>
              )}
            </div>
            <p className="text-xs text-gray-400 mt-3">
              Submitted {format(parseISO(r.created_at), 'MMM d, yyyy hh:mm a')}
            </p>
          </div>
        ))}
        {requests.length === 0 && (
          <div className="card text-center py-12 text-gray-500">
            No {filter || ''} leave requests found
          </div>
        )}
      </div>
    </div>
  );
}
