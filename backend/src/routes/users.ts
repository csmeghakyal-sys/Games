import { Router, Request, Response } from 'express';
import { db } from '../database.js';
import { authMiddleware, adminOnly } from '../middleware/auth.js';
import { User } from '../types.js';

const router = Router();

function sanitizeUser(user: User) {
  const { password_hash, face_descriptor, ...safe } = user as User & { password_hash?: string };
  return { ...safe, has_face_registered: !!face_descriptor };
}

router.get('/', authMiddleware, adminOnly, (_req: Request, res: Response) => {
  const users = db.prepare('SELECT * FROM users ORDER BY name').all() as User[];
  res.json(users.map(sanitizeUser));
});

router.get('/face-descriptors/all', authMiddleware, (_req: Request, res: Response) => {
  const users = db.prepare(`
    SELECT id, name, employee_id, face_descriptor FROM users
    WHERE is_active = 1 AND face_descriptor IS NOT NULL
  `).all() as { id: string; name: string; employee_id: string | null; face_descriptor: string }[];

  const descriptors = users.map(u => ({
    id: u.id,
    name: u.name,
    employee_id: u.employee_id,
    descriptor: JSON.parse(u.face_descriptor),
  }));
  res.json(descriptors);
});

router.get('/:id', authMiddleware, (req: Request, res: Response) => {
  if (req.user!.role !== 'admin' && req.user!.userId !== req.params.id) {
    return res.status(403).json({ error: 'Access denied' });
  }
  const user = db.prepare('SELECT * FROM users WHERE id = ?').get(req.params.id) as User | undefined;
  if (!user) return res.status(404).json({ error: 'User not found' });
  res.json(sanitizeUser(user));
});

router.put('/:id', authMiddleware, adminOnly, (req: Request, res: Response) => {
  const { name, department, employee_id, phone, is_active, role } = req.body;
  db.prepare(`
    UPDATE users SET
      name = COALESCE(?, name),
      department = COALESCE(?, department),
      employee_id = COALESCE(?, employee_id),
      phone = COALESCE(?, phone),
      is_active = COALESCE(?, is_active),
      role = COALESCE(?, role),
      updated_at = datetime('now')
    WHERE id = ?
  `).run(
    name ?? null, department ?? null, employee_id ?? null,
    phone ?? null, is_active ?? null, role ?? null, req.params.id
  );
  const user = db.prepare('SELECT * FROM users WHERE id = ?').get(req.params.id) as User;
  res.json(sanitizeUser(user));
});

export default router;
