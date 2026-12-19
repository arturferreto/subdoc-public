import type { Substitution } from '@/domain/models/substitution';
import { makeSubstitution } from '@/test-utils/catalog';
import { makeMe } from '@/test-utils/fixtures';

import { noticeOf } from '../LeaveCancelSheet';

jest.mock('@/firebase', () => ({}));

const lesson = (overrides: Partial<Substitution>) =>
  makeSubstitution({ requesterId: 'u-carla', requesterName: 'Carla Teste', ...overrides });

const LESSONS = [
  lesson({ id: 'sub-1', status: 'PENDING_SUBSTITUTE' }),
  lesson({
    id: 'sub-2',
    status: 'CONFIRMED',
    substituteId: 'u-bruno',
    substituteName: 'Bruno Teste',
  }),
  lesson({ id: 'sub-3', status: 'COMPLETED', substituteId: 'u-ana', substituteName: 'Ana Teste' }),
  lesson({
    id: 'sub-4',
    status: 'WAITING_CONFIRMATION',
    substituteId: 'u-ju',
    substituteName: 'Juliana Teste',
  }),
];

describe('who a cancel notifies (C-37)', () => {
  it('tells the substitutes of the open lessons and the ADMINs for one without a substitute', () => {
    expect(noticeOf(LESSONS, makeMe({ id: 'u-carla' }))).toBe(
      'Bruno Teste, Juliana Teste e a Direção de Ensino (pela aula sem substituto) receberão um aviso.',
    );
  });

  it('tells the requester when an ADMIN cancels, never the ADMIN', () => {
    expect(noticeOf(LESSONS, makeMe({ id: 'u-bruno', role: 'ADMIN' }))).toBe(
      'Juliana Teste, Carla Teste e a Direção de Ensino (pela aula sem substituto) receberão um aviso.',
    );
  });

  it('speaks of one when one is told, and of nobody when nobody is', () => {
    expect(noticeOf([LESSONS[0]!], makeMe({ id: 'u-carla' }))).toBe(
      'A Direção de Ensino (pela aula sem substituto) receberá um aviso.',
    );
    expect(noticeOf([LESSONS[2]!], makeMe({ id: 'u-carla' }))).toBeNull();
  });
});
