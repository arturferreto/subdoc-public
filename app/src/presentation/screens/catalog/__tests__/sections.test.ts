import { makeClass, makeCourse, makeOffering, makeSubject } from '@/test-utils/catalog';

import { classSections, courseSections, subjectSections } from '../sections';

const noFilter = { query: '', showInactive: false };
const all = { query: '', showInactive: true };

describe('courseSections (ADM-04)', () => {
  const courses = [
    makeCourse({ id: 'b', name: 'Curso Beta', acronym: 'BETA' }),
    makeCourse({ id: 'a', name: 'Curso Álfa', acronym: 'ALFA' }),
    makeCourse({ id: 'z', name: 'Curso Zeta', acronym: 'ZETA', isActive: false }),
  ];
  const classes = [
    makeClass({ id: 'k1', courseId: 'a' }),
    makeClass({ id: 'k2', courseId: 'a' }),
    makeClass({ id: 'k3', courseId: 'a', isActive: false }),
    makeClass({ id: 'k4', courseId: 'b' }),
  ];

  it('sorts by name and counts only active classes', () => {
    const [section] = courseSections(courses, classes, noFilter);

    expect(section?.rows).toEqual([
      { id: 'a', title: 'Curso Álfa', subtitle: 'ALFA · 2 turmas', inactive: false },
      { id: 'b', title: 'Curso Beta', subtitle: 'BETA · 1 turma', inactive: false },
    ]);
  });

  it('shows inactive courses only when asked, without classes', () => {
    const [section] = courseSections(courses, classes, all);

    expect(section?.rows.at(-1)).toEqual({
      id: 'z',
      title: 'Curso Zeta',
      subtitle: 'ZETA · sem turmas ativas',
      inactive: true,
    });
  });

  it('filters by name or acronym ignoring case and accents', () => {
    expect(
      courseSections(courses, classes, { query: 'alfa', showInactive: false })[0]?.rows,
    ).toHaveLength(1);
    expect(
      courseSections(courses, classes, { query: 'bet', showInactive: false })[0]?.rows[0]?.id,
    ).toBe('b');
  });
});

describe('classSections (ADM-05)', () => {
  it('groups by course in alphabetical order', () => {
    const sections = classSections(
      [
        makeClass({ id: 'k2', courseId: 'b', courseName: 'Curso Beta', name: '2º Ano' }),
        makeClass({ id: 'k1', courseId: 'b', courseName: 'Curso Beta', name: '1º Ano' }),
        makeClass({
          id: 'k3',
          courseId: 'a',
          courseName: 'Curso Alfa',
          name: '3º Semestre',
          semester: 2,
        }),
      ],
      [],
      noFilter,
    );

    expect(sections.map((section) => section.title)).toEqual(['Curso Alfa', 'Curso Beta']);
    expect(sections[0]?.rows[0]?.subtitle).toBe('2026 · 2º semestre · nenhuma disciplina ofertada');
    expect(sections[1]?.rows.map((row) => row.title)).toEqual(['1º Ano', '2º Ano']);
  });

  it('lists the newest year first for classes with the same name', () => {
    const sections = classSections(
      [
        makeClass({ id: 'old', name: 'Turma A', year: 2025, isActive: false }),
        makeClass({ id: 'new', name: 'Turma A', year: 2026 }),
      ],
      [],
      all,
    );
    expect(sections[0]?.rows.map((row) => row.id)).toEqual(['new', 'old']);
  });

  it('matches the course name in the filter', () => {
    const sections = classSections(
      [
        makeClass({ id: 'k1', courseName: 'Curso Alfa' }),
        makeClass({ id: 'k2', courseId: 'b', courseName: 'Curso Beta' }),
      ],
      [],
      { query: 'beta', showInactive: false },
    );
    expect(sections.flatMap((section) => section.rows.map((row) => row.id))).toEqual(['k2']);
  });
});

describe('subjectSections (ADM-06)', () => {
  it('lists active subjects by name, inactive ones on demand', () => {
    const subjects = [
      makeSubject({ id: 's2', name: 'Química' }),
      makeSubject({ id: 's1', name: 'Física' }),
      makeSubject({ id: 's3', name: 'Desenho', isActive: false }),
    ];
    expect(subjectSections(subjects, [], noFilter)[0]?.rows.map((row) => row.id)).toEqual([
      's1',
      's2',
    ]);
    expect(subjectSections(subjects, [], all)[0]?.rows.map((row) => row.id)).toEqual([
      's3',
      's1',
      's2',
    ]);
  });
});

describe('offering counts (A2)', () => {
  const offerings = [
    makeOffering({ id: 'k1__s1', classId: 'k1', subjectId: 's1' }),
    makeOffering({ id: 'k1__s2', classId: 'k1', subjectId: 's2' }),
    makeOffering({ id: 'k2__s1', classId: 'k2', subjectId: 's1' }),
    makeOffering({ id: 'k2__s2', classId: 'k2', subjectId: 's2', isActive: false }),
  ];

  it('counts the active offerings of each class', () => {
    const [section] = classSections(
      [makeClass({ id: 'k1', name: 'A' }), makeClass({ id: 'k2', name: 'B', semester: 1 })],
      offerings,
      noFilter,
    );
    expect(section?.rows.map((row) => row.subtitle)).toEqual([
      '2026 · 2 disciplinas ofertadas',
      '2026 · 1º semestre · 1 disciplina ofertada',
    ]);
  });

  it('says in how many classes a subject is offered', () => {
    const [section] = subjectSections(
      [
        makeSubject({ id: 's1', name: 'A' }),
        makeSubject({ id: 's2', name: 'B' }),
        makeSubject({ id: 's3', name: 'C' }),
      ],
      offerings,
      noFilter,
    );
    expect(section?.rows.map((row) => row.subtitle)).toEqual([
      'Ofertada em 2 turmas',
      'Ofertada em 1 turma',
      'Sem ofertas',
    ]);
  });
});
