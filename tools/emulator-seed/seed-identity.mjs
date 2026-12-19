#!/usr/bin/env node

import { host, projectId, put } from './emulator.mjs';

const domain = process.env.SEED_EMAIL_DOMAIN ?? 'school.example';

const users = [
  { id: 'seed-admin', name: 'Admin Seed', email: `admin@${domain}`, role: 'ADMIN', active: true },
  { id: 'seed-teacher', name: 'Teacher Seed', email: `teacher@${domain}`, role: 'TEACHER', active: true },
  { id: 'seed-teacher-2', name: 'Second Teacher Seed', email: `teacher2@${domain}`, role: 'TEACHER', active: true },
  { id: 'seed-inactive', name: 'Inactive Seed', email: `inactive@${domain}`, role: 'TEACHER', active: false },
];

const created = new Date();
for (const user of users) {
  const canSubstitute = user.active && user.role === 'TEACHER';
  await put(`users/${user.id}`, {
    name: user.name,
    email: user.email,
    role: user.role,
    is_active: user.active,
    firebase_uid: null,
    photo_url: null,
    created_by_id: user.role === 'ADMIN' ? null : 'seed-admin',
    created_at: created,
    updated_at: created,
    updated_by_id: user.role === 'ADMIN' ? null : 'seed-admin',
    last_login_at: null,
    version: 1,
    active_schedule_count: 0,
  });
  await put(`teacher_directory/${user.id}`, {
    name: user.name,
    email: user.email,
    photo_url: null,
    is_active: user.active,
    can_substitute: canSubstitute,
    has_schedule: false,
  });
  await put(`user_authorizations/${user.email}`, { user_id: user.id, created_at: created });
}
await put('system/admin_stats', { active_admin_count: 1 });

console.log(`Seeded ${projectId} on ${host}:`);
for (const user of users) {
  console.log(`  ${user.email}  ${user.role}${user.active ? '' : ' (inactive)'}`);
}
