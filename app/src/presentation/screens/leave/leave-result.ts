import type { LeaveLesson, LeaveLessonResult } from '@/domain/models/leave';
import type { DraftValidation } from '@/domain/models/substitution';
import { lessonKey, type LessonDecisions } from '@/domain/policies/leave';
import { messageForCode, t } from '@/presentation/i18n';
import { problemMessage } from '@/presentation/i18n/problem-messages';
import {
  describeValidation,
  swapProblemLines,
  swapTeacherProblemLines,
} from '@/presentation/screens/substitution-form/substitution-form';

import { lessonLine } from './leave-format';

const texts = t.leave;

const NO_PROBLEM: DraftValidation = { conflicts: [], fieldErrors: [] };
const GENERIC = new Set(['SCHEDULE_CONFLICT', 'VALIDATION_ERROR']);
const knownMessage = (code: string | undefined) =>
  code && !GENERIC.has(code) && code in problemMessage
    ? (problemMessage as Record<string, string>)[code]!
    : null;

const sentence = (lines: readonly string[]) =>
  lines
    .map((line) =>
      line
        .replace(t.newSubstitution.swapSidePrefix, '')
        .replace(/^\s*• /, '')
        .trim(),
    )
    .filter(Boolean)
    .join(' ');

export interface LeaveOutcome {
  total: number;
  done: number;
  dropped: { line: string; substitutionId: string }[];
  converted: { line: string; substitutionId: string }[];
  failed: { line: string; openId: string | null }[];
  people: number;
}

export function leaveOutcome(
  sent: readonly LeaveLesson[],
  decisions: LessonDecisions,
  results: readonly LeaveLessonResult[],
  otherName: string | null,
): LeaveOutcome {
  const outcome: LeaveOutcome = {
    total: sent.length,
    done: 0,
    dropped: [],
    converted: [],
    failed: [],
    people: 0,
  };
  const told = new Set<string>();
  sent.forEach((lesson, index) => {
    const result = results[index];
    if (!result) return;
    const line = lessonLine(lesson);
    if (result.outcome === 'FAILED' || !result.substitutionId) {
      const check = result.problem
        ? describeValidation(result.problem.validation, otherName, lesson.date)
        : null;
      const reason = check?.lines.join(' ') ?? messageForCode(result.problem?.code);
      outcome.failed.push({ line: texts.failedLine(line, reason), openId: check?.openId ?? null });
      return;
    }
    outcome.done += 1;
    const decision = decisions[lessonKey(lesson)];
    const { conflicts, fieldErrors } = result.problem?.validation ?? NO_PROBLEM;
    const known = knownMessage(fieldErrors[0]?.code) ?? knownMessage(result.problem?.code);
    if (result.dropped === 'SUBSTITUTE') {
      const name =
        result.droppedTeacherName ?? (decision?.kind === 'substitute' ? decision.name : '');
      const notEligible =
        result.problem?.code === 'SUBSTITUTE_NOT_ELIGIBLE' ||
        fieldErrors.some((problem) => problem.code === 'SUBSTITUTE_NOT_ELIGIBLE');
      const reason =
        (notEligible && name ? texts.notEligible(name) : '') ||
        sentence(swapTeacherProblemLines(conflicts, fieldErrors, otherName)) ||
        known ||
        texts.substituteNotFree(name);
      outcome.dropped.push({
        line: texts.droppedLine(line, reason),
        substitutionId: result.substitutionId,
      });
    } else if (result.dropped === 'SWAP') {
      const name =
        result.droppedTeacherName ?? (decision?.kind === 'swap' ? decision.teacherName : '');
      const swapDate = decision?.kind === 'swap' ? decision.choice.date : '';
      const why =
        sentence([
          ...swapProblemLines(
            conflicts,
            fieldErrors,
            name,
            lesson.timeSlots.length,
            otherName,
            swapDate,
          ),
          ...swapTeacherProblemLines(conflicts, fieldErrors, otherName),
        ]) || known;
      outcome.converted.push({
        line: texts.convertedLine(
          line,
          why ? texts.swapFailedBecause(name, why) : texts.swapFailed(name),
        ),
        substitutionId: result.substitutionId,
      });
    } else if (decision?.kind === 'substitute') {
      told.add(decision.id);
    } else if (decision?.kind === 'swap') {
      told.add(decision.choice.teacherId);
    }
  });
  outcome.people = told.size;
  return outcome;
}

export const needsSheet = (outcome: LeaveOutcome) =>
  outcome.dropped.length + outcome.converted.length + outcome.failed.length > 0;

const pending = new Map<string, LeaveOutcome>();

export function keepOutcome(leaveId: string, outcome: LeaveOutcome): void {
  pending.set(leaveId, outcome);
}

export function peekOutcome(leaveId: string): LeaveOutcome | null {
  return pending.get(leaveId) ?? null;
}

export function dropOutcome(leaveId: string): void {
  pending.delete(leaveId);
}
