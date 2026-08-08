import { useEffect, useState } from 'react';
import { format, parseISO, subDays } from 'date-fns';
import { LogIn, LogOut, Filter } from 'lucide-react';
import { api } from '../api';
import { useAuth } from '../context/AuthContext';
import { Attendance } from '../types';

export default function AttendancePage() {
  const { user } = useAuth();
  const [records, setRecords] = useState<Attendance[]>([]);
  const [todayRecord, setTodayRecord] = useState<Attendance | null>(null);
  const [loading, setLoading] = useState(false);
  const [message, setMessage] = useState('');
  const [startDate, setStartDate] = useState(format(subDays(new Date(), 30), 'yyyy-MM-dd'));
  const [endDate, setEndDate] = useState(format(new Date(), 'yyyy-MM-dd'));

  const loadData = async () => {
    const [history, today] = await Promise.all([
      api.attendance.history({ startDate, endDate }),
      api.attendance.today(),
    ]);
    setRecords(history);
    if (today && !Array.isArray(today)) setTodayRecord(today);
    else setTodayRecord(null);
  };

  useEffect(() => { loadData().catch(console.error); }, [startDate, endDate]);

  const handleCheckIn = async () => {
    setLoading(true);
    setMessage('');
    try {
      await api.attendance.checkIn();
      setMessage('Checked in successfully!');
      await loadData();
    } catch (err) {
      setMessage(err instanceof Error ? err.message : 'Check-in failed');
    } finally {
      setLoading(false);
    }
  };

  const handleCheckOut = async () => {
    setLoading(true);
    setMessage('');
    try {
      await api.attendance.checkOut();
      setMessage('Checked out successfully!');
      await loadData();
    } catch (err) {
      setMessage(err instanceof Error ? err.message : 'Check-out failed');
    } finally {
      setLoading(false);
    }
  };

  const isCheckedIn = todayRecord && !todayRecord.check_out;
  const isCheckedOut = todayRecord?.check_out;

  return (
    <div className="space-y-6">
      <div>
        <h1 className="text-2xl font-bold text-gray-900">Attendance</h1>
        <p className="text-gray-500">Track your daily attendance</p>
      </div>

      {user?.role === 'employee' && (
        <div className="card">
          <h2 className="text-lg font-semibold mb-4">Quick Actions</h2>
          {message && (
            <div className={`mb-4 p-3 rounded-lg text-sm ${
              message.includes('success') ? 'bg-green-50 text-green-700 border border-green-200' : 'bg-red-50 text-red-700 border border-red-200'
            }`}>
              {message}
            </div>
          )}
          <div className="flex flex-wrap gap-3">
            <button
              className="btn-primary"
              onClick={handleCheckIn}
              disabled={loading || !!isCheckedIn || !!isCheckedOut}
            >
              <LogIn className="w-4 h-4" /> Check In
            </button>
            <button
              className="btn-secondary"
              onClick={handleCheckOut}
              disabled={loading || !isCheckedIn}
            >
              <LogOut className="w-4 h-4" /> Check Out
            </button>
          </div>
          <p className="text-sm text-gray-500 mt-3">
            Tip: Use Face Check-In for automatic attendance via facial recognition.
          </p>
        </div>
      )}

      <div className="card">
        <div className="flex flex-wrap items-center justify-between gap-4 mb-4">
          <h2 className="text-lg font-semibold">Attendance History</h2>
          <div className="flex items-center gap-2">
            <Filter className="w-4 h-4 text-gray-400" />
            <input type="date" className="input w-auto" value={startDate} onChange={e => setStartDate(e.target.value)} />
            <span className="text-gray-400">to</span>
            <input type="date" className="input w-auto" value={endDate} onChange={e => setEndDate(e.target.value)} />
          </div>
        </div>

        <div className="overflow-x-auto">
          <table className="w-full text-sm">
            <thead>
              <tr className="border-b border-gray-200">
                <th className="text-left py-3 px-2 font-medium text-gray-500">Date</th>
                {user?.role === 'admin' && <th className="text-left py-3 px-2 font-medium text-gray-500">Employee</th>}
                <th className="text-left py-3 px-2 font-medium text-gray-500">Department</th>
                <th className="text-left py-3 px-2 font-medium text-gray-500">Check In</th>
                <th className="text-left py-3 px-2 font-medium text-gray-500">Check Out</th>
                <th className="text-left py-3 px-2 font-medium text-gray-500">Method</th>
                <th className="text-left py-3 px-2 font-medium text-gray-500">Status</th>
              </tr>
            </thead>
            <tbody>
              {records.map(a => (
                <tr key={a.id} className="border-b border-gray-100 hover:bg-gray-50">
                  <td className="py-3 px-2">{format(parseISO(a.check_in), 'MMM d, yyyy')}</td>
                  {user?.role === 'admin' && <td className="py-3 px-2 font-medium">{a.name}</td>}
                  <td className="py-3 px-2 text-gray-500">{a.department || '—'}</td>
                  <td className="py-3 px-2">{format(parseISO(a.check_in), 'hh:mm a')}</td>
                  <td className="py-3 px-2">{a.check_out ? format(parseISO(a.check_out), 'hh:mm a') : '—'}</td>
                  <td className="py-3 px-2">
                    <span className="px-2 py-0.5 bg-blue-50 text-blue-700 rounded text-xs">{a.check_in_method}</span>
                  </td>
                  <td className="py-3 px-2">
                    <span className={`px-2 py-0.5 rounded-full text-xs font-medium ${
                      a.status === 'present' ? 'bg-green-100 text-green-700' :
                      a.status === 'late' ? 'bg-yellow-100 text-yellow-700' :
                      'bg-gray-100 text-gray-700'
                    }`}>
                      {a.status}
                    </span>
                  </td>
                </tr>
              ))}
              {records.length === 0 && (
                <tr><td colSpan={7} className="py-8 text-center text-gray-500">No records found</td></tr>
              )}
            </tbody>
          </table>
        </div>
      </div>
    </div>
  );
}
