import { createContext, useContext, type ReactNode } from 'react';

import type {
  AcademicTermRepository,
  CalendarEventRepository,
  ClassRepository,
  CourseRepository,
  OfferingRepository,
  SubjectRepository,
  TeacherDirectoryRepository,
  TeachingScheduleRepository,
  TimeSlotRepository,
} from '@/data/repositories/academic-repository';
import type { AchievementRepository } from '@/data/repositories/achievement-repository';
import type { DashboardRepository } from '@/data/repositories/dashboard-repository';
import type { ExportRepository } from '@/data/repositories/export-repository';
import type { ImportRepository } from '@/data/repositories/import-repository';
import type { LeaveRepository } from '@/data/repositories/leave-repository';
import type { NotificationRepository } from '@/data/repositories/notification-repository';
import type { SubstitutionRepository } from '@/data/repositories/substitution-repository';
import type { UserRepository } from '@/data/repositories/user-repository';

export interface Repositories {
  users: UserRepository;
  courses: CourseRepository;
  classes: ClassRepository;
  subjects: SubjectRepository;
  offerings: OfferingRepository;
  teacherDirectory: TeacherDirectoryRepository;
  timeSlots: TimeSlotRepository;
  academicTerms: AcademicTermRepository;
  calendarEvents: CalendarEventRepository;
  teachingSchedules: TeachingScheduleRepository;
  substitutions: SubstitutionRepository;
  notifications: NotificationRepository;
  exports: ExportRepository;
  dashboard: DashboardRepository;
  imports: ImportRepository;
  achievements: AchievementRepository;
  leaves: LeaveRepository;
}

const RepositoriesContext = createContext<Repositories | null>(null);

export function RepositoriesProvider({
  repositories,
  children,
}: {
  repositories: Repositories;
  children: ReactNode;
}) {
  return (
    <RepositoriesContext.Provider value={repositories}>{children}</RepositoriesContext.Provider>
  );
}

export function useRepositories(): Repositories {
  const repositories = useContext(RepositoriesContext);
  if (!repositories) {
    throw new Error('useRepositories must be used inside RepositoriesProvider');
  }
  return repositories;
}
