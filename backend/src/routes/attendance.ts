import { Router, Request, Response } from 'express';
import { v4 as uuid } from 'uuid';
import { db } from '../database.js';
import { authMiddleware, adminOnly } from '../middleware/auth.js';
import { Attendance } from '../types.js';
import { localToday } from '../utils/date.js';

const router = Router();
const WORK_START_HOUR = 9;
const LATE_THRESHOLD_MINUTES = 15;

function getAttendanceStatus(checkIn: Date): 'present' | 'late' {
  const workStart = new Date(checkIn);
  workStart.setHours(WORK_START_HOUR, LATE_THRESHOLD_MINUTES, 0, 0);
  return checkIn > workStart ? 'late' : 'present';
}

router.post('/check-in', authMiddleware, (req: Request, res: Response) => {
  const userId = req.user!.userId;
  const today = localToday();

  const existing = db.prepare(`
    SELECT * FROM attendance WHERE user_id = ? AND date(check_in) = ?
  `).get(userId, today) as Attendance | undefined;

  if (existing) {
    if (!existing.check_out) {
      return res.status(400).json({ error: 'Already checked in today', attendance: existing });
    }
    return res.status(400).json({ error: 'Attendance already recorded for today', attendance: existing });
  }

  const onLeave = db.prepare(`
    SELECT id FROM leave_requests
    WHERE user_id = ? AND status = 'approved'
    AND date(?) BETWEEN date(start_date) AND date(end_date)
  `).get(userId, today);

  if (onLeave) {
    return res.status(400).json({ error: 'You are on approved leave today' });
  }

  const now = new Date();
  const id = uuid();
  const status = getAttendanceStatus(now);
  const method = req.body.method || 'manual';

  db.prepare(`
    INSERT INTO attendance (id, user_id, check_in, status, check_in_method)
    VALUES (?, ?, ?, ?, ?)
  `).run(id, userId, now.toISOString(), status, method);

  const attendance = db.prepare('SELECT * FROM attendance WHERE id = ?').get(id);
  res.status(201).json(attendance);
});

router.post('/check-out', authMiddleware, (req: Request, res: Response) => {
  const userId = req.user!.userId;
  const today = localToday();

  const record = db.prepare(`
    SELECT * FROM attendance WHERE user_id = ? AND date(check_in) = ? AND check_out IS NULL
  `).get(userId, today) as Attendance | undefined;

  if (!record) {
    return res.status(400).json({ error: 'No active check-in found for today' });
  }

  const now = new Date();
  db.prepare('UPDATE attendance SET check_out = ? WHERE id = ?').run(now.toISOString(), record.id);

  const attendance = db.prepare('SELECT * FROM attendance WHERE id = ?').get(record.id);
  res.json(attendance);
});

router.post('/face-check-in', authMiddleware, (req: Request, res: Response) => {
  const { userId, method } = req.body;
  if (!userId) return res.status(400).json({ error: 'User ID is required' });

  if (req.user!.role !== 'admin' && userId !== req.user!.userId) {
    return res.status(403).json({ error: 'You can only check in yourself' });
  }

  const targetUser = db.prepare('SELECT id FROM users WHERE id = ? AND is_active = 1').get(userId);
  if (!targetUser) return res.status(404).json({ error: 'Employee not found or inactive' });

  const today = localToday();
  const existing = db.prepare(`
    SELECT * FROM attendance WHERE user_id = ? AND date(check_in) = ?
  `).get(userId, today) as Attendance | undefined;

  if (existing) {
    return res.status(400).json({ error: 'Attendance already recorded for today', attendance: existing });
  }

  const onLeave = db.prepare(`
    SELECT id FROM leave_requests
    WHERE user_id = ? AND status = 'approved'
    AND date(?) BETWEEN date(start_date) AND date(end_date)
  `).get(userId, today);

  if (onLeave) {
    return res.status(400).json({ error: 'Employee is on approved leave today' });
  }

  const now = new Date();
  const id = uuid();
  const status = getAttendanceStatus(now);

  db.prepare(`
    INSERT INTO attendance (id, user_id, check_in, status, check_in_method)
    VALUES (?, ?, ?, ?, ?)
  `).run(id, userId, now.toISOString(), status, method || 'face');

  const user = db.prepare('SELECT id, name, employee_id FROM users WHERE id = ?').get(userId);
  const attendance = db.prepare('SELECT * FROM attendance WHERE id = ?').get(id);
  res.status(201).json({ attendance, user });
});

router.get('/today', authMiddleware, (req: Request, res: Response) => {
  const today = localToday();
  const queryUserId = req.query.userId as string | undefined;

  if (req.user!.role === 'admin' && !queryUserId) {
    const records = db.prepare(`
      SELECT a.*, u.name, u.employee_id, u.department
      FROM attendance a JOIN users u ON a.user_id = u.id
      WHERE date(a.check_in) = ?
      ORDER BY a.check_in DESC
    `).all(today);
    return res.json(records);
  }

  const targetUserId = req.user!.role === 'admin' && queryUserId ? queryUserId : req.user!.userId;
  const record = db.prepare(`
    SELECT * FROM attendance WHERE user_id = ? AND date(check_in) = ?
    ORDER BY check_in DESC LIMIT 1
  `).get(targetUserId, today);
  res.json(record || null);
});

router.get('/history', authMiddleware, (req: Request, res: Response) => {
  const { startDate, endDate, userId } = req.query;

  if (req.user!.role === 'admin' && !userId) {
    let query = `
      SELECT a.*, u.name, u.employee_id, u.department
      FROM attendance a JOIN users u ON a.user_id = u.id
      WHERE 1=1
    `;
    const params: string[] = [];
    if (startDate) { query += ' AND date(a.check_in) >= ?'; params.push(startDate as string); }
    if (endDate) { query += ' AND date(a.check_in) <= ?'; params.push(endDate as string); }
    query += ' ORDER BY a.check_in DESC LIMIT 100';
    return res.json(db.prepare(query).all(...params));
  }

  const targetUserId = req.user!.role === 'admin' && userId ? userId as string : req.user!.userId;

  let query = `
    SELECT a.*, u.name, u.employee_id, u.department
    FROM attendance a JOIN users u ON a.user_id = u.id
    WHERE a.user_id = ?
  `;
  const params: string[] = [targetUserId as string];

  if (startDate) {
    query += ' AND date(a.check_in) >= ?';
    params.push(startDate as string);
  }
  if (endDate) {
    query += ' AND date(a.check_in) <= ?';
    params.push(endDate as string);
  }
  query += ' ORDER BY a.check_in DESC LIMIT 100';

  const records = db.prepare(query).all(...params);
  res.json(records);
});

router.get('/stats', authMiddleware, adminOnly, (_req: Request, res: Response) => {
  const today = localToday();
  const totalEmployees = db.prepare('SELECT COUNT(*) as count FROM users WHERE role = ? AND is_active = 1').get('employee') as { count: number };
  const presentToday = db.prepare(`
    SELECT COUNT(DISTINCT user_id) as count FROM attendance WHERE date(check_in) = ?
  `).get(today) as { count: number };
  const lateToday = db.prepare(`
    SELECT COUNT(*) as count FROM attendance WHERE date(check_in) = ? AND status = 'late'
  `).get(today) as { count: number };
  const onLeaveToday = db.prepare(`
    SELECT COUNT(DISTINCT user_id) as count FROM leave_requests
    WHERE status = 'approved' AND date(?) BETWEEN date(start_date) AND date(end_date)
  `).get(today) as { count: number };
  const pendingLeaves = db.prepare(`
    SELECT COUNT(*) as count FROM leave_requests WHERE status = 'pending'
  `).get() as { count: number };

  const weeklyData = db.prepare(`
    SELECT date(check_in) as date, COUNT(DISTINCT user_id) as count
    FROM attendance
    WHERE date(check_in) >= date('now', '-6 days')
    GROUP BY date(check_in)
    ORDER BY date
  `).all();

  res.json({
    totalEmployees: totalEmployees.count,
    presentToday: presentToday.count,
    lateToday: lateToday.count,
    onLeaveToday: onLeaveToday.count,
    absentToday: Math.max(0, totalEmployees.count - presentToday.count - onLeaveToday.count),
    pendingLeaves: pendingLeaves.count,
    weeklyAttendance: weeklyData,
  });
});

export default router;
