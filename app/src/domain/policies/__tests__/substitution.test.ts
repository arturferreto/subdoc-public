import { readFileSync } from 'fs';
import { join } from 'path';

import type { Role, SubstitutionStatus, SubstitutionType } from '@/domain/enums';

import {
  allowedActions,
  canViewJustification,
  firstSlotStart,
  reopenExpired,
  type SubstitutionAction,
} from '../substitution';

interface Case {
  name: string;
  today: string;
  now?: string;
  me: { id: string; role: Role };
  substitution: {
    status: SubstitutionStatus;
    requester_id: string;
    substitute_teacher_id: string | null;
    substitution_date: string;
    participant_ids?: string[];
    substitution_type?: SubstitutionType;
  };
  expected: Partial<Record<SubstitutionAction, boolean>>;
}

const { cases } = JSON.parse(
  readFileSync(join(__dirname, '../../../../../contracts/fixtures/allowed-actions.json'), 'utf8'),
) as { cases: Case[] };

describe('allowedActions matches the shared fixtures', () => {
  it.each(cases.map((item) => [item.name, item] as const))('%s', (_name, item) => {
    const { substitution: s } = item;
    const actions = allowedActions(
      item.me,
      {
        status: s.status,
        type: s.substitution_type ?? 'ACTIVITY_APPLICATION',
        requesterId: s.requester_id,
        date: s.substitution_date,
        substituteId: s.substitute_teacher_id,
        timeSlots: [
          {
            id: 't2',
            name: '2º',
            shift: 'MORNING',
            startTime: '08:20',
            endTime: '09:10',
            order: 2,
          },
        ],
        participantIds:
          s.participant_ids ??
          [s.requester_id, s.substitute_teacher_id].filter((id): id is string => id !== null),
      },
      item.today,
      new Date(item.now ?? `${item.today}T00:00:00-03:00`),
    );
    for (const [action, expected] of Object.entries(item.expected)) {
      expect({ action, allowed: actions.has(action as SubstitutionAction) }).toEqual({
        action,
        allowed: expected,
      });
    }
  });
});

describe('reopen past the date (M-04)', () => {
  const cancelled = { status: 'CANCELLED' as const, requesterId: 'u-ana', date: '2026-10-14' };

  it('is the requester or an ADMIN on a cancelled one dated before today', () => {
    expect(reopenExpired({ id: 'u-ana', role: 'TEACHER' }, cancelled, '2026-10-16')).toBe(true);
    expect(reopenExpired({ id: 'u-adm', role: 'ADMIN' }, cancelled, '2026-10-16')).toBe(true);
  });

  it('is not someone else, not today, and not another status', () => {
    expect(reopenExpired({ id: 'u-noa', role: 'TEACHER' }, cancelled, '2026-10-16')).toBe(false);
    expect(reopenExpired({ id: 'u-ana', role: 'TEACHER' }, cancelled, '2026-10-14')).toBe(false);
    expect(
      reopenExpired(
        { id: 'u-ana', role: 'TEACHER' },
        { ...cancelled, status: 'COMPLETED' },
        '2026-10-16',
      ),
    ).toBe(false);
  });
});

describe('VIEW_JUSTIFICATION (M-02)', () => {
  const substitution = { participantIds: ['u-ana', 'u-bia'] };

  it('lets the participants and every ADMIN read it', () => {
    expect(canViewJustification({ id: 'u-ana', role: 'TEACHER' }, substitution)).toBe(true);
    expect(canViewJustification({ id: 'u-bia', role: 'TEACHER' }, substitution)).toBe(true);
    expect(canViewJustification({ id: 'u-adm', role: 'ADMIN' }, substitution)).toBe(true);
  });

  it('keeps it from a teacher without relation', () => {
    expect(canViewJustification({ id: 'u-noa', role: 'TEACHER' }, substitution)).toBe(false);
  });
});

describe('firstSlotStart (P31)', () => {
  const slot = (startTime: string) => ({
    id: startTime,
    name: startTime,
    shift: 'MORNING' as const,
    startTime,
    endTime: startTime,
    order: 1,
  });

  it('is the earliest time slot on the campus clock, or null without slots', () => {
    const s = { date: '2026-10-14', timeSlots: [slot('09:10'), slot('08:20')] };
    expect(firstSlotStart(s)?.toISOString()).toBe('2026-10-14T11:20:00.000Z');
    expect(firstSlotStart({ ...s, timeSlots: [] })).toBeNull();
  });
});
