export type UserRole = 'admin' | 'employee';

export interface User {
  id: string;
  email: string;
  name: string;
  role: UserRole;
  department: string | null;
  employee_id: string | null;
  phone: string | null;
  avatar_url: string | null;
  face_descriptor: string | null;
  is_active: number;
  created_at: string;
  updated_at: string;
}

export interface Attendance {
  id: string;
  user_id: string;
  check_in: string;
  check_out: string | null;
  status: 'present' | 'late' | 'half_day' | 'absent';
  check_in_method: string;
  notes: string | null;
  created_at: string;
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
}

export interface AuthPayload {
  userId: string;
  role: UserRole;
}

declare global {
  namespace Express {
    interface Request {
      user?: AuthPayload;
    }
  }
}
