# AttendPro - Attendance Management System

A full-featured attendance management application with facial recognition and leave management capabilities.

## Features

- **Facial Recognition Check-In** — Browser-based face detection and matching using face-api.js
- **Attendance Tracking** — Manual and face-based check-in/check-out with late detection
- **Leave Management** — Request, approve/reject, and track leave balances
- **Admin Dashboard** — Real-time stats, weekly attendance charts, employee management
- **Role-Based Access** — Separate admin and employee views and permissions
- **Employee Management** — Add, activate/deactivate employees with leave balance setup

## Tech Stack

- **Frontend**: React 18, TypeScript, Vite, Tailwind CSS, face-api.js, Recharts
- **Backend**: Node.js, Express, TypeScript, SQLite (better-sqlite3)
- **Auth**: JWT-based authentication with bcrypt password hashing

## Quick Start

```bash
# Install dependencies, download face models, and seed database
npm run setup

# Development (run in separate terminals)
npm run dev:backend    # API server on http://localhost:3001
npm run dev:frontend   # Frontend on http://localhost:5173

# Production
npm run build
npm start              # Serves API + built frontend on http://localhost:3001
```

## Demo Credentials

| Role     | Email                  | Password     |
|----------|------------------------|--------------|
| Admin    | admin@company.com      | admin123     |
| Employee | john.doe@company.com   | employee123  |

## Usage

1. **Login** with demo credentials
2. **Register your face** in Profile (requires camera access)
3. **Check in** via Face Check-In page or manual attendance
4. **Request leave** from Leave Management
5. **Admin**: Review leave requests, manage employees, view dashboard stats

## API Endpoints

| Method | Endpoint                          | Description              |
|--------|-----------------------------------|--------------------------|
| POST   | /api/auth/login                   | User login               |
| GET    | /api/auth/me                      | Current user profile     |
| PUT    | /api/auth/me/face                 | Register face descriptor |
| POST   | /api/attendance/check-in          | Manual check-in          |
| POST   | /api/attendance/face-check-in     | Face-based check-in      |
| GET    | /api/attendance/stats             | Dashboard statistics     |
| GET    | /api/leaves/balances              | Leave balances           |
| POST   | /api/leaves/requests              | Create leave request     |
| PUT    | /api/leaves/requests/:id/review   | Approve/reject leave     |

## Project Structure

```
├── backend/
│   ├── src/
│   │   ├── routes/        # API route handlers
│   │   ├── middleware/     # Auth middleware
│   │   ├── database.ts    # SQLite setup
│   │   ├── seed.ts        # Demo data seeder
│   │   └── index.ts       # Server entry point
│   └── data/              # SQLite database (auto-created)
├── frontend/
│   ├── src/
│   │   ├── pages/         # Page components
│   │   ├── components/    # Shared components
│   │   ├── context/       # React context (auth)
│   │   └── utils/         # Face recognition utilities
│   └── public/models/     # face-api.js model files
└── scripts/
    └── download-models.js # Downloads face recognition models
```

## Leave Types

- Annual Leave (20 days/year)
- Sick Leave (10 days/year)
- Personal Leave (5 days/year)
- Work From Home (24 days/year)

## License

MIT
