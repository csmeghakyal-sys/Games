const API_BASE = '/api';

function getToken(): string | null {
  return localStorage.getItem('token');
}

async function request<T>(endpoint: string, options: RequestInit = {}): Promise<T> {
  const token = getToken();
  const headers: Record<string, string> = {
    'Content-Type': 'application/json',
    ...(options.headers as Record<string, string>),
  };
  if (token) headers['Authorization'] = `Bearer ${token}`;

  const res = await fetch(`${API_BASE}${endpoint}`, { ...options, headers });
  const text = await res.text();
  let data: T & { error?: string };
  try {
    data = text ? JSON.parse(text) : {};
  } catch {
    throw new Error(res.ok ? 'Invalid response from server' : `Request failed (${res.status})`);
  }

  if (!res.ok) {
    throw new Error(data.error || 'Request failed');
  }
  return data;
}

export const api = {
  auth: {
    login: (email: string, password: string) =>
      request<{ token: string; user: import('./types').User }>('/auth/login', {
        method: 'POST',
        body: JSON.stringify({ email, password }),
      }),
    me: () => request<import('./types').User>('/auth/me'),
    registerFace: (descriptor: number[]) =>
      request('/auth/me/face', { method: 'PUT', body: JSON.stringify({ descriptor }) }),
    registerUser: (data: Record<string, string>) =>
      request('/auth/register', { method: 'POST', body: JSON.stringify(data) }),
  },
  users: {
    list: () => request<import('./types').User[]>('/users'),
    get: (id: string) => request<import('./types').User>(`/users/${id}`),
    update: (id: string, data: Record<string, unknown>) =>
      request(`/users/${id}`, { method: 'PUT', body: JSON.stringify(data) }),
    faceDescriptors: () => request<import('./types').FaceDescriptor[]>('/users/face-descriptors/all'),
  },
  attendance: {
    checkIn: () => request('/attendance/check-in', { method: 'POST' }),
    checkOut: () => request('/attendance/check-out', { method: 'POST' }),
    faceCheckIn: (userId: string) =>
      request('/attendance/face-check-in', { method: 'POST', body: JSON.stringify({ userId }) }),
    today: (userId?: string) =>
      request<import('./types').Attendance | import('./types').Attendance[] | null>(
        `/attendance/today${userId ? `?userId=${userId}` : ''}`
      ),
    history: (params?: { startDate?: string; endDate?: string; userId?: string }) => {
      const query = new URLSearchParams(params as Record<string, string>).toString();
      return request<import('./types').Attendance[]>(`/attendance/history?${query}`);
    },
    stats: () => request<import('./types').DashboardStats>('/attendance/stats'),
  },
  leaves: {
    types: () => request<import('./types').LeaveType[]>('/leaves/types'),
    balances: (userId?: string) =>
      request<import('./types').LeaveBalance[]>(`/leaves/balances${userId ? `?userId=${userId}` : ''}`),
    requests: (params?: { status?: string; userId?: string }) => {
      const query = new URLSearchParams(params as Record<string, string>).toString();
      return request<import('./types').LeaveRequest[]>(`/leaves/requests?${query}`);
    },
    createRequest: (data: { leave_type_id: string; start_date: string; end_date: string; reason: string }) =>
      request('/leaves/requests', { method: 'POST', body: JSON.stringify(data) }),
    review: (id: string, status: string, review_notes?: string) =>
      request(`/leaves/requests/${id}/review`, {
        method: 'PUT',
        body: JSON.stringify({ status, review_notes }),
      }),
    cancel: (id: string) => request(`/leaves/requests/${id}/cancel`, { method: 'PUT' }),
  },
};
