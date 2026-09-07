#!/usr/bin/env node
/**
 * Comprehensive API integration test suite for AttendPro
 */
import { execSync } from 'child_process';
import { rmSync } from 'fs';
import path from 'path';
import { fileURLToPath } from 'url';

const __dirname = path.dirname(fileURLToPath(import.meta.url));
const dbPath = path.join(__dirname, '..', 'backend', 'data', 'attendance.db');

// Reset database for clean test run
try { rmSync(dbPath); } catch { /* ignore */ }
execSync('npm run seed', { cwd: path.join(__dirname, '..', 'backend'), stdio: 'inherit' });

const BASE = 'http://localhost:3001/api';
let passed = 0;
let failed = 0;
const failures = [];

function assert(condition, message) {
  if (condition) {
    passed++;
  } else {
    failed++;
    failures.push(message);
    console.error(`  FAIL: ${message}`);
  }
}

async function request(method, path, { token, body } = {}) {
  const headers = { 'Content-Type': 'application/json' };
  if (token) headers['Authorization'] = `Bearer ${token}`;
  const res = await fetch(`${BASE}${path}`, {
    method,
    headers,
    body: body ? JSON.stringify(body) : undefined,
  });
  let data;
  const text = await res.text();
  try {
    data = text ? JSON.parse(text) : null;
  } catch {
    data = { _raw: text };
  }
  return { status: res.status, data, ok: res.ok };
}

async function login(email, password) {
  const res = await request('POST', '/auth/login', { body: { email, password } });
  return res;
}

async function runTests() {
  console.log('=== AttendPro API Test Suite ===\n');

  // Health check
  console.log('1. Health check');
  const health = await request('GET', '/health');
  assert(health.ok && health.data.status === 'ok', 'Health endpoint should return ok');

  // Auth tests
  console.log('2. Authentication');
  const badLogin = await login('admin@company.com', 'wrong');
  assert(badLogin.status === 401, 'Invalid login should return 401');

  const adminLogin = await login('admin@company.com', 'admin123');
  assert(adminLogin.ok && adminLogin.data.token, 'Admin login should succeed');
  const adminToken = adminLogin.data.token;

  const empLogin = await login('john.doe@company.com', 'employee123');
  assert(empLogin.ok && empLogin.data.token, 'Employee login should succeed');
  const empToken = empLogin.data.token;
  const empUserId = empLogin.data.user.id;

  const me = await request('GET', '/auth/me', { token: empToken });
  assert(me.ok && me.data.email === 'john.doe@company.com', 'GET /auth/me should return user');
  assert(me.data.has_face_registered === false, 'New user should not have face registered');

  const noAuth = await request('GET', '/auth/me');
  assert(noAuth.status === 401, 'Unauthenticated request should return 401');

  // Face registration
  console.log('3. Face registration');
  const fakeDescriptor = Array.from({ length: 128 }, (_, i) => Math.random());
  const faceReg = await request('PUT', '/auth/me/face', { token: empToken, body: { descriptor: fakeDescriptor } });
  assert(faceReg.ok, 'Face registration should succeed');

  const meAfterFace = await request('GET', '/auth/me', { token: empToken });
  assert(meAfterFace.data.has_face_registered === true, 'User should have face registered after registration');

  const faceDescriptors = await request('GET', '/users/face-descriptors/all', { token: empToken });
  assert(faceDescriptors.ok && Array.isArray(faceDescriptors.data), 'Face descriptors endpoint should return array');
  assert(faceDescriptors.data.some(d => d.id === empUserId), 'Employee face should appear in descriptors');

  // Attendance tests
  console.log('4. Attendance');
  const checkIn = await request('POST', '/attendance/check-in', { token: empToken, body: {} });
  assert(checkIn.ok, `Check-in should succeed: ${JSON.stringify(checkIn.data)}`);
  assert(checkIn.data.check_in_method === 'manual', 'Manual check-in should have method "manual"');
  assert(checkIn.data.check_out === null, 'Check-in should not have check_out');

  const dupCheckIn = await request('POST', '/attendance/check-in', { token: empToken, body: {} });
  assert(dupCheckIn.status === 400, 'Duplicate check-in should fail');

  const today = await request('GET', '/attendance/today', { token: empToken });
  assert(today.ok && today.data !== null, 'Today attendance should exist');
  assert(today.data.status === 'present' || today.data.status === 'late', 'Status should be present or late');

  const checkOut = await request('POST', '/attendance/check-out', { token: empToken });
  assert(checkOut.ok && checkOut.data.check_out !== null, 'Check-out should succeed');

  const reCheckIn = await request('POST', '/attendance/check-in', { token: empToken, body: {} });
  assert(reCheckIn.status === 400, 'Second check-in same day after checkout should fail');

  const noCheckOut = await request('POST', '/attendance/check-out', { token: empToken });
  assert(noCheckOut.status === 400, 'Check-out without active check-in should fail');

  // Face check-in for another employee
  console.log('5. Face check-in');
  const janeLogin = await login('jane.smith@company.com', 'employee123');
  const janeToken = janeLogin.data.token;
  const janeId = janeLogin.data.user.id;

  const faceCheckIn = await request('POST', '/attendance/face-check-in', {
    token: janeToken,
    body: { userId: janeId, method: 'face' },
  });
  assert(faceCheckIn.ok, `Face check-in should succeed: ${JSON.stringify(faceCheckIn.data)}`);
  assert(faceCheckIn.data.attendance.check_in_method === 'face', 'Face check-in method should be face');

  const faceCheckInNoUser = await request('POST', '/attendance/face-check-in', { token: janeToken, body: {} });
  assert(faceCheckInNoUser.status === 400, 'Face check-in without userId should fail');

  // Employee cannot check in another employee
  const crossCheckIn = await request('POST', '/attendance/face-check-in', {
    token: janeToken,
    body: { userId: empUserId, method: 'face' },
  });
  assert(crossCheckIn.status === 403, 'Employee should not check in another employee');

  // Admin stats
  console.log('6. Admin dashboard');
  const stats = await request('GET', '/attendance/stats', { token: adminToken });
  assert(stats.ok, 'Admin stats should succeed');
  assert(typeof stats.data.totalEmployees === 'number', 'Stats should include totalEmployees');
  assert(stats.data.presentToday >= 2, 'At least 2 employees should be present today');

  const empStats = await request('GET', '/attendance/stats', { token: empToken });
  assert(empStats.status === 403, 'Employee should not access admin stats');

  const adminToday = await request('GET', '/attendance/today', { token: adminToken });
  assert(adminToday.ok && Array.isArray(adminToday.data), 'Admin today should return array');

  // Leave management
  console.log('7. Leave management');
  const leaveTypes = await request('GET', '/leaves/types', { token: empToken });
  assert(leaveTypes.ok && leaveTypes.data.length >= 4, 'Should have at least 4 leave types');

  const balances = await request('GET', '/leaves/balances', { token: empToken });
  assert(balances.ok && balances.data.length >= 4, 'Should have leave balances');

  const annualType = leaveTypes.data.find(t => t.name === 'Annual Leave');
  assert(annualType, 'Annual Leave type should exist');

  // Create leave request (use future weekday dates)
  const startDate = '2026-10-05'; // Monday
  const endDate = '2026-10-07';   // Wednesday = 3 business days

  const leaveReq = await request('POST', '/leaves/requests', {
    token: empToken,
    body: {
      leave_type_id: annualType.id,
      start_date: startDate,
      end_date: endDate,
      reason: 'Family vacation test',
    },
  });
  assert(leaveReq.ok, `Leave request should succeed: ${JSON.stringify(leaveReq.data)}`);
  assert(leaveReq.data.days === 3, `Leave days should be 3, got ${leaveReq.data.days}`);
  assert(leaveReq.data.status === 'pending', 'Leave should be pending');
  const leaveId = leaveReq.data.id;

  // Overlapping leave should fail
  const overlapReq = await request('POST', '/leaves/requests', {
    token: empToken,
    body: {
      leave_type_id: annualType.id,
      start_date: '2026-10-06',
      end_date: '2026-10-08',
      reason: 'Overlap test',
    },
  });
  assert(overlapReq.status === 400, 'Overlapping leave should fail');

  // Admin approve
  const approve = await request('PUT', `/leaves/requests/${leaveId}/review`, {
    token: adminToken,
    body: { status: 'approved', review_notes: 'Approved for testing' },
  });
  assert(approve.ok && approve.data.status === 'approved', 'Leave approval should succeed');

  const balancesAfter = await request('GET', '/leaves/balances', { token: empToken });
  const annualBalance = balancesAfter.data.find(b => b.leave_type_name === 'Annual Leave');
  assert(annualBalance.used_days === 3, `Used days should be 3, got ${annualBalance?.used_days}`);

  // Cancel approved leave
  const cancel = await request('PUT', `/leaves/requests/${leaveId}/cancel`, { token: empToken });
  assert(cancel.ok, 'Cancel leave should succeed');

  const balancesAfterCancel = await request('GET', '/leaves/balances', { token: empToken });
  const annualAfterCancel = balancesAfterCancel.data.find(b => b.leave_type_name === 'Annual Leave');
  assert(annualAfterCancel.used_days === 0, `Used days should be restored to 0, got ${annualAfterCancel?.used_days}`);

  // Employee management
  console.log('8. Employee management');
  const users = await request('GET', '/users', { token: adminToken });
  assert(users.ok && users.data.length >= 5, 'Should list employees');

  const empUsers = await request('GET', '/users', { token: empToken });
  assert(empUsers.status === 403, 'Employee should not list all users');

  const newEmp = await request('POST', '/auth/register', {
    token: adminToken,
    body: {
      name: 'Test Employee',
      email: 'test.employee@company.com',
      password: 'test123',
      department: 'QA',
      employee_id: 'EMP999',
      role: 'employee',
    },
  });
  assert(newEmp.status === 201, `Create employee should succeed: ${JSON.stringify(newEmp.data)}`);

  const newEmpBalances = await request('GET', '/leaves/balances', { token: adminToken, body: undefined });
  // Need to get balances for new user - admin can pass userId
  const newUserId = newEmp.data.id;
  const newBalances = await request('GET', `/leaves/balances?userId=${newUserId}`, { token: adminToken });
  assert(newBalances.ok && newBalances.data.length >= 4, 'New employee should have leave balances');

  // Deactivate employee
  const deactivate = await request('PUT', `/users/${newUserId}`, {
    token: adminToken,
    body: { is_active: 0 },
  });
  assert(deactivate.ok && deactivate.data.is_active === 0, 'Deactivate should set is_active to 0');

  // Attendance history
  console.log('9. Attendance history');
  const history = await request('GET', '/attendance/history', { token: empToken });
  assert(history.ok && Array.isArray(history.data), 'History should return array');
  assert(history.data.length >= 1, 'Should have at least 1 attendance record');

  // Admin can see all attendance history
  const adminHistory = await request('GET', '/attendance/history', { token: adminToken });
  assert(adminHistory.ok && adminHistory.data.length >= 2, 'Admin should see all employee attendance history');

  // Frontend static serving
  console.log('10. Static assets');
  const indexRes = await fetch('http://localhost:3001/');
  assert(indexRes.ok, 'Frontend index should be served');
  const indexHtml = await indexRes.text();
  assert(indexHtml.includes('AttendPro') || indexHtml.includes('root'), 'Index should contain app root');

  const modelsRes = await fetch('http://localhost:3001/models/tiny_face_detector_model.bin');
  assert(modelsRes.ok, 'Face model files should be served from /models');

  // API 404
  console.log('11. Error handling');
  const api404 = await request('GET', '/nonexistent', { token: adminToken });
  assert(api404.status === 404, 'Unknown API route should return 404');
  assert(api404.data.error === 'API endpoint not found', '404 should include error message');

  console.log('\n=== Results ===');
  console.log(`Passed: ${passed}`);
  console.log(`Failed: ${failed}`);
  if (failures.length) {
    console.log('\nFailures:');
    failures.forEach(f => console.log(`  - ${f}`));
    process.exit(1);
  }
  console.log('\nAll tests passed!');
}

runTests().catch(err => {
  console.error('Test suite error:', err);
  process.exit(1);
});
