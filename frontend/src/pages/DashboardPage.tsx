import { useEffect, useState } from 'react';
import { Users, UserCheck, Clock, CalendarOff, AlertCircle } from 'lucide-react';
import { BarChart, Bar, XAxis, YAxis, CartesianGrid, Tooltip, ResponsiveContainer } from 'recharts';
import { format, parseISO } from 'date-fns';
import { api } from '../api';
import { useAuth } from '../context/AuthContext';
import { Attendance, DashboardStats, LeaveBalance } from '../types';

function StatCard({ icon: Icon, label, value, color }: {
  icon: typeof Users; label: string; value: number | string; color: string;
}) {
  return (
    <div className="card flex items-center gap-4">
      <div className={`w-12 h-12 rounded-xl flex items-center justify-center ${color}`}>
        <Icon className="w-6 h-6 text-white" />
      </div>
      <div>
        <p className="text-sm text-gray-500">{label}</p>
        <p className="text-2xl font-bold text-gray-900">{value}</p>
      </div>
    </div>
  );
}

export default function DashboardPage() {
  const { user } = useAuth();
  const [stats, setStats] = useState<DashboardStats | null>(null);
  const [todayAttendance, setTodayAttendance] = useState<Attendance | null>(null);
  const [balances, setBalances] = useState<LeaveBalance[]>([]);
  const [recentAttendance, setRecentAttendance] = useState<Attendance[]>([]);
  const [teamToday, setTeamToday] = useState<Attendance[]>([]);

  useEffect(() => {
    if (user?.role === 'admin') {
      api.attendance.stats().then(setStats).catch(console.error);
      api.attendance.today().then(data => {
        if (Array.isArray(data)) setTeamToday(data);
      }).catch(console.error);
    } else {
      api.attendance.today().then(data => {
        if (data && !Array.isArray(data)) setTodayAttendance(data);
      }).catch(console.error);
    }
    api.leaves.balances().then(setBalances).catch(console.error);
    api.attendance.history().then(data => setRecentAttendance(data.slice(0, 5))).catch(console.error);
  }, [user]);

  const chartData = stats?.weeklyAttendance.map(d => ({
    date: format(parseISO(d.date.includes('T') ? d.date : `${d.date}T12:00:00`), 'EEE'),
    count: d.count,
  })) ?? [];

  return (
    <div className="space-y-6">
      <div>
        <h1 className="text-2xl font-bold text-gray-900">Dashboard</h1>
        <p className="text-gray-500">Welcome back, {user?.name}</p>
      </div>

      {user?.role === 'admin' && stats && (
        <div className="grid grid-cols-1 sm:grid-cols-2 lg:grid-cols-3 xl:grid-cols-6 gap-4">
          <StatCard icon={Users} label="Total Employees" value={stats.totalEmployees} color="bg-blue-500" />
          <StatCard icon={UserCheck} label="Present Today" value={stats.presentToday} color="bg-green-500" />
          <StatCard icon={Clock} label="Late Today" value={stats.lateToday} color="bg-yellow-500" />
          <StatCard icon={CalendarOff} label="On Leave" value={stats.onLeaveToday} color="bg-purple-500" />
          <StatCard icon={AlertCircle} label="Absent" value={stats.absentToday} color="bg-red-500" />
          <StatCard icon={CalendarOff} label="Pending Leaves" value={stats.pendingLeaves} color="bg-orange-500" />
        </div>
      )}

      <div className="grid grid-cols-1 lg:grid-cols-3 gap-6">
        <div className="card lg:col-span-1">
          <h2 className="text-lg font-semibold mb-4">
            {user?.role === 'admin' ? "Today's Team Attendance" : "Today's Status"}
          </h2>
          {user?.role === 'admin' ? (
            teamToday.length > 0 ? (
              <div className="space-y-2 max-h-48 overflow-y-auto">
                {teamToday.map(a => (
                  <div key={a.id} className="flex items-center justify-between text-sm py-1 border-b border-gray-50">
                    <span className="font-medium">{a.name}</span>
                    <span className="text-gray-500">{format(parseISO(a.check_in), 'hh:mm a')}</span>
                  </div>
                ))}
              </div>
            ) : (
              <p className="text-gray-500 text-sm">No check-ins yet today</p>
            )
          ) : todayAttendance ? (
            <div className="space-y-3">
              <div className="flex justify-between">
                <span className="text-gray-500">Check In</span>
                <span className="font-medium">{format(parseISO(todayAttendance.check_in), 'hh:mm a')}</span>
              </div>
              <div className="flex justify-between">
                <span className="text-gray-500">Check Out</span>
                <span className="font-medium">
                  {todayAttendance.check_out ? format(parseISO(todayAttendance.check_out), 'hh:mm a') : '—'}
                </span>
              </div>
              <div className="flex justify-between">
                <span className="text-gray-500">Status</span>
                <span className={`px-2 py-0.5 rounded-full text-xs font-medium ${
                  todayAttendance.status === 'present' ? 'bg-green-100 text-green-700' :
                  todayAttendance.status === 'late' ? 'bg-yellow-100 text-yellow-700' :
                  'bg-gray-100 text-gray-700'
                }`}>
                  {todayAttendance.status}
                </span>
              </div>
            </div>
          ) : (
            <p className="text-gray-500 text-sm">Not checked in yet today</p>
          )}
        </div>

        <div className="card lg:col-span-1">
          <h2 className="text-lg font-semibold mb-4">Leave Balances</h2>
          <div className="space-y-3">
            {balances.map(b => (
              <div key={b.id}>
                <div className="flex justify-between text-sm mb-1">
                  <span className="text-gray-600">{b.leave_type_name}</span>
                  <span className="font-medium">{b.total_days - b.used_days} / {b.total_days}</span>
                </div>
                <div className="w-full bg-gray-200 rounded-full h-2">
                  <div
                    className="bg-primary-500 h-2 rounded-full transition-all"
                    style={{ width: `${((b.total_days - b.used_days) / b.total_days) * 100}%` }}
                  />
                </div>
              </div>
            ))}
          </div>
        </div>

        {user?.role === 'admin' && stats && (
          <div className="card lg:col-span-1">
            <h2 className="text-lg font-semibold mb-4">Weekly Attendance</h2>
            <ResponsiveContainer width="100%" height={180}>
              <BarChart data={chartData}>
                <CartesianGrid strokeDasharray="3 3" stroke="#f0f0f0" />
                <XAxis dataKey="date" tick={{ fontSize: 12 }} />
                <YAxis tick={{ fontSize: 12 }} />
                <Tooltip />
                <Bar dataKey="count" fill="#3b82f6" radius={[4, 4, 0, 0]} />
              </BarChart>
            </ResponsiveContainer>
          </div>
        )}
      </div>

      <div className="card">
        <h2 className="text-lg font-semibold mb-4">Recent Attendance</h2>
        <div className="overflow-x-auto">
          <table className="w-full text-sm">
            <thead>
              <tr className="border-b border-gray-200">
                <th className="text-left py-3 px-2 font-medium text-gray-500">Date</th>
                {user?.role === 'admin' && <th className="text-left py-3 px-2 font-medium text-gray-500">Employee</th>}
                <th className="text-left py-3 px-2 font-medium text-gray-500">Check In</th>
                <th className="text-left py-3 px-2 font-medium text-gray-500">Check Out</th>
                <th className="text-left py-3 px-2 font-medium text-gray-500">Status</th>
              </tr>
            </thead>
            <tbody>
              {recentAttendance.map(a => (
                <tr key={a.id} className="border-b border-gray-100">
                  <td className="py-3 px-2">{format(parseISO(a.check_in), 'MMM d, yyyy')}</td>
                  {user?.role === 'admin' && <td className="py-3 px-2">{a.name}</td>}
                  <td className="py-3 px-2">{format(parseISO(a.check_in), 'hh:mm a')}</td>
                  <td className="py-3 px-2">{a.check_out ? format(parseISO(a.check_out), 'hh:mm a') : '—'}</td>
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
              {recentAttendance.length === 0 && (
                <tr><td colSpan={5} className="py-8 text-center text-gray-500">No attendance records yet</td></tr>
              )}
            </tbody>
          </table>
        </div>
      </div>
    </div>
  );
}
