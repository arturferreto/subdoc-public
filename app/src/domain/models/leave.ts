import type { SubstitutionStatus } from '@/domain/enums';
import type {
  ClassSwapChoice,
  DraftValidation,
  ScheduleOccurrence,
  TimeSlotSnapshot,
} from '@/domain/models/substitution';

export const LEAVE_MAX_DAYS = 30;

export interface Leave {
  id: string;
  startDate: string;
  endDate: string;
}

export interface HistoryLeave extends Leave {
  lessonCount: number;
  statusCounts: Record<SubstitutionStatus, number>;
}

export interface SubstituteCommitment {
  substitutionId: string;
  status: SubstitutionStatus;
  side: 'MAIN' | 'SWAP';
  date: string;
  startTime: string;
  endTime: string;
  subjectName: string;
  className: string;
  teacherName: string;
}

export interface LeavePeriod {
  lessons: LeaveLesson[];
  commitments: SubstituteCommitment[];
}

export interface LeaveLessonResult {
  outcome: 'DONE' | 'SKIPPED' | 'FAILED';
  substitutionId: string | null;
  dropped: 'SUBSTITUTE' | 'SWAP' | null;
  droppedTeacherName: string | null;
  problem: { code: string; validation: DraftValidation } | null;
}

export interface NewLeaveLesson {
  offeringId: string;
  date: string;
  timeSlotIds: string[];
  substituteId: string | null;
  classSwap: ClassSwapChoice | null;
}

export interface NewLeave {
  requesterId: string | null;
  startDate: string;
  endDate: string;
  justification: string;
  lessons: NewLeaveLesson[];
}

export interface LeaveCreated {
  leave: Leave | null;
  results: LeaveLessonResult[];
}

export interface LeaveLesson extends ScheduleOccurrence {
  openSubstitutionId: string | null;
}

export type LessonDecision =
  | { kind: 'substitute'; id: string; name: string }
  | { kind: 'later' }
  | {
      kind: 'swap';
      teacherName: string;
      choice: ClassSwapChoice;
      lesson: { date: string; subjectName: string; timeSlots: TimeSlotSnapshot[] };
    };
