import type { Shift, SubstitutionStatus, SubstitutionType } from '@/domain/enums';
import type { HistoryLeave, Leave } from '@/domain/models/leave';

export interface TimeSlotSnapshot {
  id: string;
  name: string;
  shift: Shift;
  startTime: string;
  endTime: string;
  order: number;
}

export interface ClassSwap {
  offeringId: string;
  subjectId: string;
  subjectName: string;
  date: string;
  timeSlots: TimeSlotSnapshot[];
}

export interface DependentRef {
  substitutionId: string;
  teacherName: string;
  date: string;
  startTime: string;
  endTime: string;
  className: string;
  requesterId: string | null;
  requesterName: string | null;
  substituteId: string | null;
  substituteName: string | null;
  status: SubstitutionStatus | null;
}

export interface SubstitutionSummary {
  id: string;
  requesterId: string;
  requesterName: string;
  substituteId: string | null;
  substituteName: string | null;
  date: string;
  timeSlots: TimeSlotSnapshot[];
  status: SubstitutionStatus;
  type: SubstitutionType;
  reviewRequired: boolean;
  leave: HistoryLeave | null;
}

export interface HistoryPage {
  items: SubstitutionSummary[];
  nextCursor: string | null;
}

export interface SubstitutionChanges {
  offeringId?: string;
  date?: string;
  timeSlotIds?: string[];
  justification?: string;
  substituteId?: string | null;
  type?: SubstitutionType;
  classSwap?: ClassSwapChoice | null;
}

export interface Substitution {
  id: string;
  version: number;
  status: SubstitutionStatus;
  type: SubstitutionType;
  requesterId: string;
  requesterName: string;
  substituteId: string | null;
  substituteName: string | null;
  createdById: string;
  createdByName: string;
  offeringId: string;
  courseId: string;
  courseName: string;
  classId: string;
  className: string;
  subjectId: string;
  subjectName: string;
  date: string;
  timeSlots: TimeSlotSnapshot[];
  classSwap: ClassSwap | null;
  dependents: DependentRef[];
  activityDeclaredById: string | null;
  participantIds: string[];
  createdAt: Date | null;
  updatedAt: Date | null;
  reopenedAt: Date | null;
  reopenedByName: string | null;
  cancelledAt: Date | null;
  cancelledByName: string | null;
  cancellationReason: string | null;
  cancellationReasonCode: string | null;
  origin: 'APP' | 'IMPORT';
  confirmedById: string | null;
  confirmedByName: string | null;
  reviewRequired: boolean;
  reviewReasonCode: string | null;
  reviewSide: 'MAIN' | 'SWAP' | null;
  leave: Leave | null;
}

export interface Release {
  kind: 'DECLINED' | 'WITHDRAWN';
  teacherId: string;
  teacherName: string;
  reason: string;
  releasedAt: Date;
  actedByName: string | null;
}

export interface ScheduleOccurrence {
  date: string;
  offeringId: string;
  subjectName: string;
  classId: string;
  className: string;
  courseId: string;
  courseName: string;
  timeSlots: TimeSlotSnapshot[];
}

export interface ClassSwapChoice {
  teacherId: string;
  offeringId: string;
  date: string;
  timeSlotIds: string[];
}

export interface NewSubstitution {
  requesterId: string | null;
  offeringId: string;
  date: string;
  timeSlotIds: string[];
  justification: string;
  substituteId?: string | null;
  classSwap?: ClassSwapChoice;
}

export type ConflictRecord = Record<string, unknown>;

export interface Candidate {
  id: string;
  name: string;
  email: string;
  photoUrl: string | null;
  available: boolean;
  conflict: ConflictRecord | null;
}

export interface DraftCheck {
  requesterId: string | null;
  offeringId: string;
  date: string;
  timeSlotIds: string[];
  substituteId?: string | null;
  classSwap?: ClassSwapChoice;
  substitutionId?: string;
}

export interface DraftValidation {
  conflicts: ConflictRecord[];
  fieldErrors: { field: string; code: string }[];
}
