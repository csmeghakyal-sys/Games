import { Router, Request, Response } from 'express';
import bcrypt from 'bcryptjs';
import { v4 as uuid } from 'uuid';
import { db } from '../database.js';
import { signToken, authMiddleware } from '../middleware/auth.js';
import { User } from '../types.js';

const router = Router();

function sanitizeUser(user: User) {
  const { password_hash, face_descriptor, ...safe } = user as User & { password_hash?: string };
  return { ...safe, has_face_registered: !!face_descriptor };
}

router.post('/login', (req: Request, res: Response) => {
  const { email, password } = req.body;
  if (!email || !password) {
    return res.status(400).json({ error: 'Email and password are required' });
  }

  const user = db.prepare('SELECT * FROM users WHERE email = ? AND is_active = 1').get(email) as (User & { password_hash: string }) | undefined;
  if (!user || !bcrypt.compareSync(password, user.password_hash)) {
    return res.status(401).json({ error: 'Invalid credentials' });
  }

  const token = signToken({ userId: user.id, role: user.role });
  res.json({ token, user: sanitizeUser(user) });
});

router.get('/me', authMiddleware, (req: Request, res: Response) => {
  const user = db.prepare('SELECT * FROM users WHERE id = ?').get(req.user!.userId) as User | undefined;
  if (!user) return res.status(404).json({ error: 'User not found' });
  res.json(sanitizeUser(user));
});

router.put('/me', authMiddleware, (req: Request, res: Response) => {
  const { name, phone, avatar_url } = req.body;
  db.prepare(`
    UPDATE users SET name = COALESCE(?, name), phone = COALESCE(?, phone),
    avatar_url = COALESCE(?, avatar_url), updated_at = datetime('now')
    WHERE id = ?
  `).run(name ?? null, phone ?? null, avatar_url ?? null, req.user!.userId);

  const user = db.prepare('SELECT * FROM users WHERE id = ?').get(req.user!.userId) as User;
  res.json(sanitizeUser(user));
});

router.put('/me/face', authMiddleware, (req: Request, res: Response) => {
  const { descriptor } = req.body;
  if (!descriptor || !Array.isArray(descriptor)) {
    return res.status(400).json({ error: 'Face descriptor array is required' });
  }
  db.prepare(`UPDATE users SET face_descriptor = ?, updated_at = datetime('now') WHERE id = ?`)
    .run(JSON.stringify(descriptor), req.user!.userId);
  res.json({ message: 'Face registered successfully' });
});

router.post('/register', authMiddleware, (req: Request, res: Response) => {
  if (req.user?.role !== 'admin') {
    return res.status(403).json({ error: 'Admin access required' });
  }

  const { email, password, name, role, department, employee_id, phone } = req.body;
  if (!email || !password || !name) {
    return res.status(400).json({ error: 'Email, password, and name are required' });
  }

  const existing = db.prepare('SELECT id FROM users WHERE email = ?').get(email);
  if (existing) return res.status(409).json({ error: 'Email already exists' });

  const id = uuid();
  const password_hash = bcrypt.hashSync(password, 10);
  const userRole = role === 'admin' ? 'admin' : 'employee';

  db.prepare(`
    INSERT INTO users (id, email, password_hash, name, role, department, employee_id, phone)
    VALUES (?, ?, ?, ?, ?, ?, ?, ?)
  `).run(id, email, password_hash, name, userRole, department ?? null, employee_id ?? null, phone ?? null);

  const year = new Date().getFullYear();
  const leaveTypes = db.prepare('SELECT id, days_per_year FROM leave_types').all() as { id: string; days_per_year: number }[];
  const insertBalance = db.prepare(`
    INSERT INTO leave_balances (id, user_id, leave_type_id, total_days, used_days, year)
    VALUES (?, ?, ?, ?, 0, ?)
  `);
  for (const lt of leaveTypes) {
    insertBalance.run(uuid(), id, lt.id, lt.days_per_year, year);
  }

  const user = db.prepare('SELECT * FROM users WHERE id = ?').get(id) as User;
  res.status(201).json(sanitizeUser(user));
});

export default router;
