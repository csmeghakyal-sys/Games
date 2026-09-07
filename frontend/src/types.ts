export interface User {
  id: string;
  email: string;
  name: string;
  role: 'admin' | 'employee';
  department: string | null;
  employee_id: string | null;
  phone: string | null;
  avatar_url: string | null;
  has_face_registered: boolean;
  is_active: number;
  created_at: string;
}

export interface Attendance {
  id: string;
  user_id: string;
  check_in: string;
  check_out: string | null;
  status: 'present' | 'late' | 'half_day' | 'absent';
  check_in_method: string;
  notes: string | null;
  name?: string;
  employee_id?: string;
  department?: string;
}

export interface LeaveType {
  id: string;
  name: string;
  days_per_year: number;
  description: string | null;
}

export interface LeaveBalance {
  id: string;
  user_id: string;
  leave_type_id: string;
  total_days: number;
  used_days: number;
  year: number;
  leave_type_name: string;
  description: string | null;
}

export interface LeaveRequest {
  id: string;
  user_id: string;
  leave_type_id: string;
  start_date: string;
  end_date: string;
  days: number;
  reason: string;
  status: 'pending' | 'approved' | 'rejected' | 'cancelled';
  reviewed_by: string | null;
  review_notes: string | null;
  reviewed_at: string | null;
  created_at: string;
  leave_type_name?: string;
  employee_name?: string;
  employee_id?: string;
}

export interface DashboardStats {
  totalEmployees: number;
  presentToday: number;
  lateToday: number;
  onLeaveToday: number;
  absentToday: number;
  pendingLeaves: number;
  weeklyAttendance: { date: string; count: number }[];
}

export interface FaceDescriptor {
  id: string;
  name: string;
  employee_id: string | null;
  descriptor: number[];
}
