#!/usr/bin/env node

import { host, projectId, put } from '../../tools/emulator-seed/emulator.mjs';

const authHost = process.env.FIREBASE_AUTH_EMULATOR_HOST ?? '127.0.0.1:9099';
const api = process.env.E2E_API_URL ?? 'http://127.0.0.1:8080';
const domain = 'school.example';
const flow = (process.argv[2] ?? '').replace(/^\d+-/, '').replace(/\.yaml$/, '');

for (const address of [`http://${host}`, `http://${authHost}`, api]) {
  if (!['127.0.0.1', 'localhost', '[::1]'].includes(new URL(address).hostname)) {
    console.error(`Refusing ${address}: the E2E seed only talks to this machine.`);
    process.exit(1);
  }
}

const people = [
  { id: 'e2e-admin', name: 'Dora Diretora', email: `admin@${domain}`, role: 'ADMIN' },
  { id: 'e2e-admin2', name: 'Davi Diretor', email: `admin2@${domain}`, role: 'ADMIN' },
  { id: 'e2e-ana', name: 'Ana Lima', email: `ana@${domain}`, role: 'TEACHER' },
  { id: 'e2e-bia', name: 'Bia Reis', email: `bia@${domain}`, role: 'TEACHER' },
  { id: 'e2e-caio', name: 'Caio Souza', email: `caio@${domain}`, role: 'TEACHER' },
];

const requests = {
  'accept-on-behalf': ['anaWithBia'],
  decline: ['anaWithBia'],
  'history-filter': ['anaWithBia', 'caioAlone'],
  'deactivate-cascade': ['anaWithBia'],
};

function nextWeekday() {
  const today = new Intl.DateTimeFormat('en-CA', { timeZone: 'America/Sao_Paulo' }).format(
    new Date(),
  );
  const day = new Date(`${today}T12:00:00Z`);
  do {
    day.setUTCDate(day.getUTCDate() + 1);
  } while (day.getUTCDay() === 0 || day.getUTCDay() === 6);
  return day.toISOString().slice(0, 10);
}

async function send(url, init) {
  const response = await fetch(url, init);
  const text = await response.text();
  if (!response.ok) {
    throw new Error(`${init.method} ${url}: ${response.status} ${text}`);
  }
  return text ? JSON.parse(text) : null;
}

function call(token, method, path, body) {
  return send(`${api}${path}`, {
    method,
    headers: { Authorization: `Bearer ${token}`, 'Content-Type': 'application/json' },
    body: body === undefined ? undefined : JSON.stringify(body),
  });
}

async function signIn(email) {
  const auth = `http://${authHost}`;
  const googleIdToken = JSON.stringify({ sub: `emulator-${email}`, email, email_verified: true });
  const session = await send(
    `${auth}/identitytoolkit.googleapis.com/v1/accounts:signInWithIdp?key=e2e`,
    {
      method: 'POST',
      headers: { 'Content-Type': 'application/json' },
      body: JSON.stringify({
        postBody: `id_token=${encodeURIComponent(googleIdToken)}&providerId=google.com`,
        requestUri: 'http://localhost',
        returnSecureToken: true,
      }),
    },
  );
  await call(session.idToken, 'POST', '/v1/session');
  const refreshed = await send(`${auth}/securetoken.googleapis.com/v1/token?key=e2e`, {
    method: 'POST',
    headers: { 'Content-Type': 'application/x-www-form-urlencoded' },
    body: `grant_type=refresh_token&refresh_token=${encodeURIComponent(session.refreshToken)}`,
  });
  return refreshed.id_token;
}

for (let attempt = 1; ; attempt++) {
  const wipe = await fetch(
    `http://${host}/emulator/v1/projects/${projectId}/databases/(default)/documents`,
    { method: 'DELETE' },
  );
  if (wipe.ok) break;
  if (wipe.status !== 499 || attempt === 5) {
    throw new Error(`The Firestore wipe answered ${wipe.status} ${await wipe.text()}`);
  }
  await new Promise((resolve) => setTimeout(resolve, 500));
}
await send(`http://${authHost}/emulator/v1/projects/${projectId}/accounts`, { method: 'DELETE' });

const created = new Date();
for (const person of people) {
  const admin = person.role === 'ADMIN';
  await put(`users/${person.id}`, {
    name: person.name,
    email: person.email,
    role: person.role,
    is_active: true,
    firebase_uid: null,
    photo_url: null,
    created_by_id: admin ? null : 'e2e-admin',
    created_at: created,
    updated_at: created,
    updated_by_id: admin ? null : 'e2e-admin',
    last_login_at: null,
    version: 1,
    active_schedule_count: 0,
  });
  await put(`teacher_directory/${person.id}`, {
    name: person.name,
    email: person.email,
    photo_url: null,
    is_active: true,
    can_substitute: !admin,
    has_schedule: false,
  });
  await put(`user_authorizations/${person.email}`, { user_id: person.id, created_at: created });
}
await put('system/admin_stats', {
  active_admin_count: people.filter((p) => p.role === 'ADMIN').length,
});

const admin = await signIn(`admin@${domain}`);
const post = async (path, body) => (await call(admin, 'POST', path, body)).id;
const course = await post('/v1/courses', { name: 'Técnico em Informática', acronym: 'INF' });
const schoolClass = await post('/v1/classes', {
  course_id: course,
  name: '1º Ano',
  year: created.getFullYear(),
});
const physics = await post('/v1/subject-offerings', {
  class_id: schoolClass,
  subject_id: await post('/v1/subjects', { name: 'Física' }),
});
const math = await post('/v1/subject-offerings', {
  class_id: schoolClass,
  subject_id: await post('/v1/subjects', { name: 'Matemática' }),
});
const first = await post('/v1/time-slots', {
  name: '1º período',
  shift: 'MORNING',
  start_time: '07:30',
  end_time: '08:20',
  order: 1,
});
const second = await post('/v1/time-slots', {
  name: '2º período',
  shift: 'MORNING',
  start_time: '08:20',
  end_time: '09:10',
  order: 2,
});
for (const weekday of ['MONDAY', 'TUESDAY', 'WEDNESDAY', 'THURSDAY', 'FRIDAY']) {
  for (const [teacher, offering, slot] of [
    ['e2e-ana', physics, first],
    ['e2e-caio', math, second],
  ]) {
    await call(admin, 'POST', '/v1/teaching-schedules', {
      teacher_id: teacher,
      subject_offering_id: offering,
      time_slot_id: slot,
      weekday,
    });
  }
}

const date = nextWeekday();
const made = {
  anaWithBia: async () =>
    call(await signIn(`ana@${domain}`), 'POST', '/v1/substitutions', {
      subject_offering_id: physics,
      substitution_date: date,
      time_slot_ids: [first],
      justification: 'Consulta médica',
      substitution_type: 'ACTIVITY_APPLICATION',
      has_activity_declaration: true,
      substitute_teacher_id: 'e2e-bia',
    }),
  caioAlone: async () =>
    call(await signIn(`caio@${domain}`), 'POST', '/v1/substitutions', {
      subject_offering_id: math,
      substitution_date: date,
      time_slot_ids: [second],
      justification: 'Banca de TCC',
      substitution_type: 'ACTIVITY_APPLICATION',
      has_activity_declaration: true,
    }),
};
for (const request of requests[flow] ?? []) {
  await made[request]();
}

console.log(
  `Seeded ${projectId} for "${flow || 'no flow'}": ${people.length} people, the campus, ` +
    `${(requests[flow] ?? []).length} request(s) on ${date}.`,
);
