import bcrypt from 'bcryptjs';
import { v4 as uuid } from 'uuid';
import { db, initDatabase } from './database.js';

initDatabase();

const leaveTypes = [
  { name: 'Annual Leave', days: 20, description: 'Paid annual vacation leave' },
  { name: 'Sick Leave', days: 10, description: 'Medical and health-related leave' },
  { name: 'Personal Leave', days: 5, description: 'Personal errands and emergencies' },
  { name: 'Work From Home', days: 24, description: 'Remote work days per year' },
];

for (const lt of leaveTypes) {
  const existing = db.prepare('SELECT id FROM leave_types WHERE name = ?').get(lt.name) as { id: string } | undefined;
  if (!existing) {
    db.prepare('INSERT INTO leave_types (id, name, days_per_year, description) VALUES (?, ?, ?, ?)')
      .run(uuid(), lt.name, lt.days, lt.description);
  }
}

function createUser(email: string, password: string, name: string, role: string, department: string, employeeId: string) {
  const existing = db.prepare('SELECT id FROM users WHERE email = ?').get(email) as { id: string } | undefined;
  if (existing) return existing;

  const id = uuid();
  const password_hash = bcrypt.hashSync(password, 10);
  db.prepare(`
    INSERT INTO users (id, email, password_hash, name, role, department, employee_id, phone)
    VALUES (?, ?, ?, ?, ?, ?, ?, ?)
  `).run(id, email, password_hash, name, role, department, employeeId, '+1-555-0100');

  const year = new Date().getFullYear();
  const types = db.prepare('SELECT id, days_per_year FROM leave_types').all() as { id: string; days_per_year: number }[];
  const insertBalance = db.prepare(`
    INSERT OR IGNORE INTO leave_balances (id, user_id, leave_type_id, total_days, used_days, year)
    VALUES (?, ?, ?, ?, 0, ?)
  `);
  for (const lt of types) {
    insertBalance.run(uuid(), id, lt.id, lt.days_per_year, year);
  }
  return { id };
}

createUser('admin@company.com', 'admin123', 'Sarah Admin', 'admin', 'HR', 'EMP001');
createUser('john.doe@company.com', 'employee123', 'John Doe', 'employee', 'Engineering', 'EMP002');
createUser('jane.smith@company.com', 'employee123', 'Jane Smith', 'employee', 'Marketing', 'EMP003');
createUser('mike.johnson@company.com', 'employee123', 'Mike Johnson', 'employee', 'Engineering', 'EMP004');
createUser('emily.davis@company.com', 'employee123', 'Emily Davis', 'employee', 'Finance', 'EMP005');
createUser('alex.wilson@company.com', 'employee123', 'Alex Wilson', 'employee', 'Design', 'EMP006');

console.log('Database seeded successfully!');
console.log('Admin login: admin@company.com / admin123');
console.log('Employee login: john.doe@company.com / employee123');
