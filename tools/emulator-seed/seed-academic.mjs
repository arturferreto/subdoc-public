#!/usr/bin/env node

import { audit, host, normalize, projectId, put, uniqueKeyPath, update } from './emulator.mjs';

const ADMIN = 'seed-admin';
const at = new Date();

const courses = [
  { id: 'seed-course-inf', name: 'Técnico em Informática', acronym: 'INF', active: true },
  { id: 'seed-course-adm', name: 'Técnico em Administração', acronym: 'ADM', active: true },
  { id: 'seed-course-mat', name: 'Licenciatura em Matemática', acronym: 'MAT', active: true },
  { id: 'seed-course-tur', name: 'Técnico em Turismo', acronym: 'TUR', active: false },
];

const classes = [
  { id: 'seed-class-inf-1', course: 'seed-course-inf', name: '1º Ano', year: 2026, semester: null, active: true },
  { id: 'seed-class-inf-2', course: 'seed-course-inf', name: '2º Ano', year: 2026, semester: null, active: true },
  { id: 'seed-class-inf-3', course: 'seed-course-inf', name: '3º Ano', year: 2026, semester: null, active: true },
  { id: 'seed-class-adm-1', course: 'seed-course-adm', name: '1º Ano', year: 2026, semester: null, active: true },
  { id: 'seed-class-adm-2', course: 'seed-course-adm', name: '2º Ano', year: 2026, semester: null, active: true },
  { id: 'seed-class-mat-a', course: 'seed-course-mat', name: 'Turma A', year: 2026, semester: 2, active: true },
  { id: 'seed-class-mat-a-old', course: 'seed-course-mat', name: 'Turma A', year: 2025, semester: 2, active: false },
  { id: 'seed-class-tur-1', course: 'seed-course-tur', name: '1º Ano', year: 2024, semester: null, active: false },
];

const subjects = [
  ['seed-subject-mat', 'Matemática'],
  ['seed-subject-fis', 'Física'],
  ['seed-subject-qui', 'Química'],
  ['seed-subject-por', 'Língua Portuguesa'],
  ['seed-subject-his', 'História'],
  ['seed-subject-prog', 'Programação I'],
  ['seed-subject-bd', 'Banco de Dados'],
  ['seed-subject-redes', 'Redes de Computadores'],
  ['seed-subject-gp', 'Gestão de Pessoas'],
  ['seed-subject-calc', 'Cálculo I'],
  ['seed-subject-alg', 'Álgebra Linear'],
].map(([id, name]) => ({ id, name, active: true }));
subjects.push({ id: 'seed-subject-dt', name: 'Desenho Técnico', active: false });

const offerings = [
  ['seed-class-inf-1', 'seed-subject-mat', true],
  ['seed-class-inf-1', 'seed-subject-fis', true],
  ['seed-class-inf-1', 'seed-subject-prog', true],
  ['seed-class-inf-1', 'seed-subject-por', true],
  ['seed-class-inf-2', 'seed-subject-mat', true],
  ['seed-class-inf-2', 'seed-subject-fis', true],
  ['seed-class-inf-2', 'seed-subject-bd', true],
  ['seed-class-inf-3', 'seed-subject-redes', true],
  ['seed-class-inf-3', 'seed-subject-bd', false],
  ['seed-class-adm-1', 'seed-subject-gp', true],
  ['seed-class-adm-1', 'seed-subject-mat', true],
  ['seed-class-adm-1', 'seed-subject-por', true],
  ['seed-class-adm-2', 'seed-subject-gp', true],
  ['seed-class-adm-2', 'seed-subject-his', true],
  ['seed-class-mat-a', 'seed-subject-calc', true],
  ['seed-class-mat-a', 'seed-subject-alg', true],
].map(([classId, subjectId, active]) => ({ id: `${classId}__${subjectId}`, classId, subjectId, active }));

const timeSlots = [
  ['seed-slot-m1', '1º período', 'MORNING', '07:30', '08:20', 1, true],
  ['seed-slot-m2', '2º período', 'MORNING', '08:20', '09:10', 2, true],
  ['seed-slot-m3', '3º período', 'MORNING', '09:10', '10:00', 3, true],
  ['seed-slot-m4', '4º período', 'MORNING', '10:20', '11:10', 4, true],
  ['seed-slot-m5', '5º período', 'MORNING', '11:10', '12:00', 5, true],
  ['seed-slot-m4-old', '4º período', 'MORNING', '10:15', '11:05', 4, false],
  ['seed-slot-a1', '1º período', 'AFTERNOON', '13:30', '14:20', 1, true],
  ['seed-slot-a2', '2º período', 'AFTERNOON', '14:20', '15:10', 2, true],
  ['seed-slot-a3', '3º período', 'AFTERNOON', '15:30', '16:20', 3, true],
  ['seed-slot-a4', '4º período', 'AFTERNOON', '16:20', '17:10', 4, true],
  ['seed-slot-e1', '1º período', 'EVENING', '19:00', '19:50', 1, true],
  ['seed-slot-e2', '2º período', 'EVENING', '19:50', '20:40', 2, true],
  ['seed-slot-e3', '3º período', 'EVENING', '20:50', '21:40', 3, true],
  ['seed-slot-e4', '4º período', 'EVENING', '21:40', '22:30', 4, true],
].map(([id, name, shift, start, end, order, active]) => ({ id, name, shift, start, end, order, active }));

const terms = [
  { year: 2026, semester: 1, start: '2026-02-23', end: '2026-07-10', active: true },
  { year: 2026, semester: 2, start: '2026-07-27', end: '2026-12-18', active: true },
];

const events = [
  { id: 'seed-event-recess', type: 'RECESS', start: '2026-07-13', end: '2026-07-24', description: 'Recesso de inverno', follows: null, active: true },
  { id: 'seed-event-saturday', type: 'SCHOOL_SATURDAY', start: '2026-10-24', end: '2026-10-24', description: 'Sábado letivo', follows: 'MONDAY', active: true },
  { id: 'seed-event-holiday-1', type: 'HOLIDAY', start: '2026-11-02', end: '2026-11-02', description: 'Feriado', follows: null, active: true },
  { id: 'seed-event-saturday-off', type: 'SCHOOL_SATURDAY', start: '2026-11-07', end: '2026-11-07', description: 'Sábado letivo cancelado', follows: 'FRIDAY', active: false },
  { id: 'seed-event-holiday-2', type: 'HOLIDAY', start: '2026-11-20', end: '2026-11-20', description: 'Feriado', follows: null, active: true },
  { id: 'seed-event-holiday-3', type: 'HOLIDAY', start: '2026-12-25', end: '2026-12-25', description: 'Feriado', follows: null, active: true },
];

const lessons = [
  ['seed-lesson-1', 'seed-teacher', 'seed-class-inf-1__seed-subject-mat', 'seed-slot-m1', 'MONDAY', null, null, true],
  ['seed-lesson-2', 'seed-teacher', 'seed-class-inf-1__seed-subject-mat', 'seed-slot-m2', 'MONDAY', null, null, true],
  ['seed-lesson-3', 'seed-teacher-2', 'seed-class-inf-1__seed-subject-fis', 'seed-slot-m3', 'MONDAY', null, null, true],
  ['seed-lesson-4', 'seed-teacher-2', 'seed-class-inf-2__seed-subject-fis', 'seed-slot-m1', 'MONDAY', null, null, true],
  ['seed-lesson-5', 'seed-teacher', 'seed-class-inf-2__seed-subject-mat', 'seed-slot-m1', 'TUESDAY', null, null, true],
  ['seed-lesson-6', 'seed-teacher-2', 'seed-class-inf-1__seed-subject-prog', 'seed-slot-m2', 'TUESDAY', null, null, true],
  ['seed-lesson-7', 'seed-teacher-2', 'seed-class-inf-1__seed-subject-prog', 'seed-slot-m3', 'TUESDAY', null, null, true],
  ['seed-lesson-8', 'seed-teacher', 'seed-class-adm-1__seed-subject-mat', 'seed-slot-m3', 'WEDNESDAY', null, null, true],
  ['seed-lesson-9', 'seed-admin', 'seed-class-mat-a__seed-subject-calc', 'seed-slot-e1', 'WEDNESDAY', null, null, true],
  ['seed-lesson-10', 'seed-admin', 'seed-class-mat-a__seed-subject-calc', 'seed-slot-e2', 'WEDNESDAY', null, null, true],
  ['seed-lesson-11', 'seed-teacher-2', 'seed-class-inf-2__seed-subject-bd', 'seed-slot-m4', 'THURSDAY', '2026-08-01', '2026-12-18', true],
  ['seed-lesson-12', 'seed-teacher', 'seed-class-inf-1__seed-subject-mat', 'seed-slot-m4', 'FRIDAY', null, null, false],
  ['seed-lesson-13', 'seed-inactive', 'seed-class-adm-2__seed-subject-his', 'seed-slot-m1', 'FRIDAY', null, null, true],
].map(([id, teacher, offering, slot, weekday, from, until, active]) => ({ id, teacher, offering, slot, weekday, from, until, active }));

const seedUsers = {
  'seed-admin': { role: 'ADMIN', active: true },
  'seed-teacher': { role: 'TEACHER', active: true },
  'seed-teacher-2': { role: 'TEACHER', active: true },
  'seed-inactive': { role: 'TEACHER', active: false },
};

async function putKey(kind, value, ownerId) {
  await put(uniqueKeyPath(kind, value), { kind, value, owner_id: ownerId });
}

const courseNames = new Map(courses.map((course) => [course.id, course.name]));

for (const course of courses) {
  await put(`courses/${course.id}`, {
    name: course.name,
    acronym: course.acronym,
    ...audit(course.active, at, ADMIN),
  });
  await putKey('course_acronym', normalize(course.acronym), course.id);
}

for (const schoolClass of classes) {
  await put(`classes/${schoolClass.id}`, {
    course_id: schoolClass.course,
    course_name: courseNames.get(schoolClass.course),
    name: schoolClass.name,
    year: schoolClass.year,
    semester: schoolClass.semester,
    ...audit(schoolClass.active, at, ADMIN),
  });
  const key = `${schoolClass.course}|${schoolClass.year}|${normalize(schoolClass.name)}`;
  await putKey('class_name', key, schoolClass.id);
}

for (const subject of subjects) {
  await put(`subjects/${subject.id}`, { name: subject.name, ...audit(subject.active, at, ADMIN) });
  await putKey('subject_name', normalize(subject.name), subject.id);
}

const classById = new Map(classes.map((schoolClass) => [schoolClass.id, schoolClass]));
const subjectById = new Map(subjects.map((subject) => [subject.id, subject]));
const offeringById = new Map(offerings.map((offering) => [offering.id, offering]));

for (const offering of offerings) {
  const schoolClass = classById.get(offering.classId);
  await put(`subject_offerings/${offering.id}`, {
    class_id: offering.classId,
    subject_id: offering.subjectId,
    course_id: schoolClass.course,
    class_name: schoolClass.name,
    subject_name: subjectById.get(offering.subjectId).name,
    ...audit(offering.active, at, ADMIN),
  });
}

for (const slot of timeSlots) {
  await put(`time_slots/${slot.id}`, {
    name: slot.name,
    shift: slot.shift,
    start_time: slot.start,
    end_time: slot.end,
    order: slot.order,
    in_timetable: lessons.some((lesson) => lesson.slot === slot.id),
    ...audit(slot.active, at, ADMIN),
  });
  await putKey('time_slot', `${slot.shift}|${slot.start}|${slot.end}`, slot.id);
}

for (const term of terms) {
  await put(`academic_terms/${term.year}_${term.semester}`, {
    year: term.year,
    semester: term.semester,
    start_date: term.start,
    end_date: term.end,
    ...audit(term.active, at, ADMIN),
  });
}

for (const event of events) {
  await put(`calendar_events/${event.id}`, {
    type: event.type,
    start_date: event.start,
    end_date: event.end,
    description: event.description,
    follows_weekday: event.follows,
    ...audit(event.active, at, ADMIN),
  });
}

const slotById = new Map(timeSlots.map((slot) => [slot.id, slot]));
const locks = new Map();
const lessonCounts = new Map(Object.keys(seedUsers).map((id) => [id, 0]));
for (const lesson of lessons) {
  const offering = offeringById.get(lesson.offering);
  const schoolClass = classById.get(offering.classId);
  const slot = slotById.get(lesson.slot);
  await put(`teaching_schedules/${lesson.id}`, {
    teacher_id: lesson.teacher,
    subject_offering_id: lesson.offering,
    time_slot_id: lesson.slot,
    weekday: lesson.weekday,
    valid_from: lesson.from,
    valid_until: lesson.until,
    class_id: offering.classId,
    course_id: schoolClass.course,
    subject_id: offering.subjectId,
    start_time: slot.start,
    end_time: slot.end,
    ...audit(lesson.active, at, ADMIN),
  });
  if (!lesson.active) continue;
  lessonCounts.set(lesson.teacher, lessonCounts.get(lesson.teacher) + 1);
  const entry = {
    teaching_schedule_id: lesson.id,
    teacher_id: lesson.teacher,
    start_time: slot.start,
    end_time: slot.end,
    valid_from: lesson.from,
    valid_until: lesson.until,
  };
  for (const lockId of [`teacher_${lesson.teacher}_${lesson.weekday}`, `class_${offering.classId}_${lesson.weekday}`]) {
    locks.set(lockId, [...(locks.get(lockId) ?? []), entry]);
  }
}
for (const [lockId, entries] of locks) {
  await put(`grid_locks/${lockId}`, { entries });
}
for (const [userId, count] of lessonCounts) {
  const user = seedUsers[userId];
  await update(`users/${userId}`, { active_schedule_count: count });
  await update(`teacher_directory/${userId}`, {
    has_schedule: count > 0,
    can_substitute: user.active && (user.role === 'TEACHER' || count > 0),
  });
}

const inactive = (items) => items.filter((item) => !item.active).length;
console.log(`Seeded ${projectId} on ${host}:`);
console.log(`  ${courses.length} courses (${inactive(courses)} inactive)`);
console.log(`  ${classes.length} classes (${inactive(classes)} inactive)`);
console.log(`  ${subjects.length} subjects (${inactive(subjects)} inactive)`);
console.log(`  ${offerings.length} subject offerings (${inactive(offerings)} inactive)`);
console.log(`  ${timeSlots.length} time slots (${inactive(timeSlots)} inactive)`);
console.log(`  ${terms.length} academic terms`);
console.log(`  ${events.length} calendar events (${inactive(events)} inactive)`);
console.log(`  ${lessons.length} timetable lessons (${inactive(lessons)} inactive), ${locks.size} grid locks`);
