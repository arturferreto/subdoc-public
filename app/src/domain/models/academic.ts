import type { Shift } from '@/domain/enums';

export interface CatalogItem {
  id: string;
  isActive: boolean;
  version: number;
}

export interface Course extends CatalogItem {
  name: string;
  acronym: string;
}

export type ClassSemester = 1 | 2 | null;

export interface SchoolClass extends CatalogItem {
  courseId: string;
  courseName: string;
  name: string;
  year: number;
  semester: ClassSemester;
}

export interface Subject extends CatalogItem {
  name: string;
}

export interface CourseInput {
  name: string;
  acronym: string;
}

export interface ClassInput {
  courseId: string;
  name: string;
  year: number;
  semester: ClassSemester;
}

export interface SubjectInput {
  name: string;
}

export type CourseChanges = Partial<CourseInput> & { isActive?: boolean };
export type ClassChanges = Partial<Omit<ClassInput, 'courseId'>> & { isActive?: boolean };
export type SubjectChanges = Partial<SubjectInput> & { isActive?: boolean };

export interface SubjectOffering extends CatalogItem {
  classId: string;
  subjectId: string;
  courseId: string;
  className: string;
  subjectName: string;
}

export interface DirectoryTeacher {
  id: string;
  name: string;
  email: string;
  isActive: boolean;
  hasSchedule: boolean;
}

export interface OfferingInput {
  classId: string;
  subjectId: string;
}

export interface ActiveChanges {
  isActive?: boolean;
}

export type Weekday = 'MONDAY' | 'TUESDAY' | 'WEDNESDAY' | 'THURSDAY' | 'FRIDAY';

export interface TimeSlot extends CatalogItem {
  name: string;
  shift: Shift;
  startTime: string;
  endTime: string;
  order: number;
}

export interface TimeSlotInput {
  name: string;
  shift: Shift;
  startTime: string;
  endTime: string;
  order: number;
}

export type TimeSlotChanges = Partial<TimeSlotInput> & { isActive?: boolean };

export interface AcademicTerm extends CatalogItem {
  year: number;
  semester: 1 | 2;
  startDate: string;
  endDate: string;
}

export interface AcademicTermInput {
  year: number;
  semester: 1 | 2;
  startDate: string;
  endDate: string;
}

export interface AcademicTermChanges {
  startDate?: string;
  endDate?: string;
  isActive?: boolean;
}

export type CalendarEventType = 'HOLIDAY' | 'RECESS' | 'SCHOOL_SATURDAY';

export interface CalendarEvent extends CatalogItem {
  type: CalendarEventType;
  startDate: string;
  endDate: string;
  description: string;
  followsWeekday: Weekday | null;
}

export interface CalendarEventInput {
  type: CalendarEventType;
  startDate: string;
  endDate: string;
  description: string;
  followsWeekday: Weekday | null;
}

export type CalendarEventChanges = Partial<Omit<CalendarEventInput, 'type'>> & {
  isActive?: boolean;
};

export type AnyWeekday = Weekday | 'SATURDAY' | 'SUNDAY';

export interface TeachingSchedule extends CatalogItem {
  teacherId: string;
  offeringId: string;
  timeSlotId: string;
  weekday: AnyWeekday;
  validFrom: string | null;
  validUntil: string | null;
  classId: string;
  courseId: string;
  subjectId: string;
  startTime: string;
  endTime: string;
}

export interface TeachingScheduleInput {
  teacherId: string;
  offeringId: string;
  timeSlotId: string;
  weekday: Weekday;
  validFrom: string | null;
  validUntil: string | null;
}

export interface TeachingScheduleChanges {
  validFrom?: string | null;
  validUntil?: string | null;
  isActive?: boolean;
}
