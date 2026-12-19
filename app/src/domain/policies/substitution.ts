import type { Role } from '@/domain/enums';
import type { Substitution } from '@/domain/models/substitution';
import { campusInstant } from '@/domain/time/local-date';

export type SubstitutionAction =
  | 'CANCEL'
  | 'REOPEN'
  | 'VIEW_JUSTIFICATION'
  | 'EDIT'
  | 'EDIT_JUSTIFICATION'
  | 'CHANGE_SUBSTITUTE'
  | 'REMOVE_SUBSTITUTE'
  | 'ACCEPT'
  | 'DECLINE'
  | 'WITHDRAW'
  | 'VOLUNTEER';

type Me = { id: string; role: Role };

export function canViewJustification(
  me: Me,
  substitution: Pick<Substitution, 'participantIds'>,
): boolean {
  return me.role === 'ADMIN' || substitution.participantIds.includes(me.id);
}

function ownsIt(me: Me, s: Pick<Substitution, 'requesterId'>): boolean {
  return me.role === 'ADMIN' || me.id === s.requesterId;
}

export function reopenExpired(
  me: Me,
  s: Pick<Substitution, 'status' | 'requesterId' | 'date'>,
  today: string,
): boolean {
  return s.status === 'CANCELLED' && s.date < today && ownsIt(me, s);
}

export function allowedActions(
  me: Me,
  s: Pick<
    Substitution,
    'status' | 'type' | 'requesterId' | 'date' | 'participantIds' | 'substituteId' | 'timeSlots'
  >,
  today: string,
  now: Date = new Date(),
): Set<SubstitutionAction> {
  const actions = new Set<SubstitutionAction>();
  const owner = ownsIt(me, s);
  if (owner && s.status !== 'CANCELLED' && (s.status !== 'COMPLETED' || me.role === 'ADMIN')) {
    actions.add('CANCEL');
    actions.add('EDIT');
    actions.add('CHANGE_SUBSTITUTE');
    if (s.substituteId !== null) actions.add('REMOVE_SUBSTITUTE');
  }
  if (me.id === s.requesterId && s.status !== 'CANCELLED' && s.status !== 'COMPLETED') {
    actions.add('EDIT_JUSTIFICATION');
  }
  if (owner && s.status === 'CANCELLED' && s.date >= today) actions.add('REOPEN');
  if (canViewJustification(me, s)) actions.add('VIEW_JUSTIFICATION');
  if (s.status === 'WAITING_CONFIRMATION' && (me.role === 'ADMIN' || me.id === s.substituteId)) {
    actions.add('ACCEPT');
    actions.add('DECLINE');
  }
  if (s.status === 'CONFIRMED' && me.id === s.substituteId && beforeFirstSlot(s, now)) {
    actions.add('WITHDRAW');
  }
  if (
    s.status === 'PENDING_SUBSTITUTE' &&
    s.type !== 'CLASS_SWAP' &&
    me.role === 'TEACHER' &&
    me.id !== s.requesterId &&
    beforeFirstSlot(s, now)
  ) {
    actions.add('VOLUNTEER');
  }
  return actions;
}

export function firstSlotStart(s: Pick<Substitution, 'date' | 'timeSlots'>): Date | null {
  const start = s.timeSlots.map((slot) => slot.startTime).sort()[0];
  return start ? campusInstant(s.date, start) : null;
}

function beforeFirstSlot(s: Pick<Substitution, 'date' | 'timeSlots'>, now: Date): boolean {
  const start = firstSlotStart(s);
  return start !== null && now < start;
}
