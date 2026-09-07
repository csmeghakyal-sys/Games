import { Router, Request, Response } from 'express';
import { v4 as uuid } from 'uuid';
import { db } from '../database.js';
import { authMiddleware, adminOnly } from '../middleware/auth.js';

const router = Router();

function countBusinessDays(start: string, end: string): number {
  const [sy, sm, sd] = start.split('-').map(Number);
  const [ey, em, ed] = end.split('-').map(Number);
  const startDate = new Date(sy, sm - 1, sd);
  const endDate = new Date(ey, em - 1, ed);
  if (endDate < startDate) return 0;
  let count = 0;
  const current = new Date(startDate);
  while (current <= endDate) {
    const day = current.getDay();
    if (day !== 0 && day !== 6) count++;
    current.setDate(current.getDate() + 1);
  }
  return count;
}

router.get('/types', authMiddleware, (_req: Request, res: Response) => {
  const types = db.prepare('SELECT * FROM leave_types ORDER BY name').all();
  res.json(types);
});

router.get('/balances', authMiddleware, (req: Request, res: Response) => {
  const userId = req.user!.role === 'admin' && req.query.userId
    ? req.query.userId
    : req.user!.userId;
  const year = new Date().getFullYear();

  const balances = db.prepare(`
    SELECT lb.*, lt.name as leave_type_name, lt.description
    FROM leave_balances lb
    JOIN leave_types lt ON lb.leave_type_id = lt.id
    WHERE lb.user_id = ? AND lb.year = ?
  `).all(userId, year);
  res.json(balances);
});

router.get('/requests', authMiddleware, (req: Request, res: Response) => {
  const { status, userId } = req.query;

  if (req.user!.role === 'admin') {
    let query = `
      SELECT lr.*, u.name as employee_name, u.employee_id, lt.name as leave_type_name
      FROM leave_requests lr
      JOIN users u ON lr.user_id = u.id
      JOIN leave_types lt ON lr.leave_type_id = lt.id
      WHERE 1=1
    `;
    const params: string[] = [];
    if (status) { query += ' AND lr.status = ?'; params.push(status as string); }
    if (userId) { query += ' AND lr.user_id = ?'; params.push(userId as string); }
    query += ' ORDER BY lr.created_at DESC';
    return res.json(db.prepare(query).all(...params));
  }

  let query = `
    SELECT lr.*, lt.name as leave_type_name
    FROM leave_requests lr
    JOIN leave_types lt ON lr.leave_type_id = lt.id
    WHERE lr.user_id = ?
  `;
  const params: string[] = [req.user!.userId];
  if (status) { query += ' AND lr.status = ?'; params.push(status as string); }
  query += ' ORDER BY lr.created_at DESC';
  res.json(db.prepare(query).all(...params));
});

router.post('/requests', authMiddleware, (req: Request, res: Response) => {
  const { leave_type_id, start_date, end_date, reason } = req.body;
  if (!leave_type_id || !start_date || !end_date || !reason) {
    return res.status(400).json({ error: 'All fields are required' });
  }

  const days = countBusinessDays(start_date, end_date);
  if (days <= 0) {
    return res.status(400).json({ error: 'Invalid date range' });
  }

  if (end_date < start_date) {
    return res.status(400).json({ error: 'End date must be on or after start date' });
  }

  const year = new Date().getFullYear();
  const balance = db.prepare(`
    SELECT * FROM leave_balances WHERE user_id = ? AND leave_type_id = ? AND year = ?
  `).get(req.user!.userId, leave_type_id, year) as { total_days: number; used_days: number } | undefined;

  if (!balance) return res.status(400).json({ error: 'Leave balance not found' });
  if (balance.total_days - balance.used_days < days) {
    return res.status(400).json({ error: 'Insufficient leave balance' });
  }

  const overlapping = db.prepare(`
    SELECT id FROM leave_requests
    WHERE user_id = ? AND status IN ('pending', 'approved')
    AND NOT (date(end_date) < date(?) OR date(start_date) > date(?))
  `).get(req.user!.userId, start_date, end_date);

  if (overlapping) {
    return res.status(400).json({ error: 'Overlapping leave request exists' });
  }

  const id = uuid();
  db.prepare(`
    INSERT INTO leave_requests (id, user_id, leave_type_id, start_date, end_date, days, reason)
    VALUES (?, ?, ?, ?, ?, ?, ?)
  `).run(id, req.user!.userId, leave_type_id, start_date, end_date, days, reason);

  const request = db.prepare(`
    SELECT lr.*, lt.name as leave_type_name FROM leave_requests lr
    JOIN leave_types lt ON lr.leave_type_id = lt.id WHERE lr.id = ?
  `).get(id);
  res.status(201).json(request);
});

router.put('/requests/:id/review', authMiddleware, adminOnly, (req: Request, res: Response) => {
  const { status, review_notes } = req.body;
  if (!['approved', 'rejected'].includes(status)) {
    return res.status(400).json({ error: 'Status must be approved or rejected' });
  }

  const request = db.prepare('SELECT * FROM leave_requests WHERE id = ?').get(req.params.id) as {
    id: string; user_id: string; leave_type_id: string; days: number; status: string;
  } | undefined;

  if (!request) return res.status(404).json({ error: 'Leave request not found' });
  if (request.status !== 'pending') {
    return res.status(400).json({ error: 'Request already reviewed' });
  }

  db.prepare(`
    UPDATE leave_requests SET status = ?, reviewed_by = ?, review_notes = ?, reviewed_at = datetime('now')
    WHERE id = ?
  `).run(status, req.user!.userId, review_notes ?? null, req.params.id);

  if (status === 'approved') {
    const year = new Date().getFullYear();
    db.prepare(`
      UPDATE leave_balances SET used_days = used_days + ?
      WHERE user_id = ? AND leave_type_id = ? AND year = ?
    `).run(request.days, request.user_id, request.leave_type_id, year);
  }

  const updated = db.prepare(`
    SELECT lr.*, u.name as employee_name, lt.name as leave_type_name
    FROM leave_requests lr
    JOIN users u ON lr.user_id = u.id
    JOIN leave_types lt ON lr.leave_type_id = lt.id
    WHERE lr.id = ?
  `).get(req.params.id);
  res.json(updated);
});

router.put('/requests/:id/cancel', authMiddleware, (req: Request, res: Response) => {
  const request = db.prepare('SELECT * FROM leave_requests WHERE id = ?').get(req.params.id) as {
    user_id: string; status: string; days: number; leave_type_id: string;
  } | undefined;

  if (!request) return res.status(404).json({ error: 'Leave request not found' });
  if (request.user_id !== req.user!.userId && req.user!.role !== 'admin') {
    return res.status(403).json({ error: 'Access denied' });
  }
  if (!['pending', 'approved'].includes(request.status)) {
    return res.status(400).json({ error: 'Cannot cancel this request' });
  }

  if (request.status === 'approved') {
    const year = new Date().getFullYear();
    db.prepare(`
      UPDATE leave_balances SET used_days = used_days - ?
      WHERE user_id = ? AND leave_type_id = ? AND year = ?
    `).run(request.days, request.user_id, request.leave_type_id, year);
  }

  db.prepare(`UPDATE leave_requests SET status = 'cancelled' WHERE id = ?`).run(req.params.id);
  res.json({ message: 'Leave request cancelled' });
});

export default router;
