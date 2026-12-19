import type { QueryClient } from '@tanstack/react-query';

import { apiClient } from '@/data/api/instance';
import {
  createAcademicTermRepository,
  createCalendarEventRepository,
  createClassRepository,
  createCourseRepository,
  createOfferingRepository,
  createSubjectRepository,
  createTeacherDirectoryRepository,
  createTeachingScheduleRepository,
  createTimeSlotRepository,
} from '@/data/repositories/academic-repository';
import { createAchievementRepository } from '@/data/repositories/achievement-repository';
import { createDashboardRepository } from '@/data/repositories/dashboard-repository';
import { createDeviceRepository } from '@/data/repositories/device-repository';
import { createNotificationRepository } from '@/data/repositories/notification-repository';
import { createExportRepository } from '@/data/repositories/export-repository';
import { createImportRepository } from '@/data/repositories/import-repository';
import { createLeaveRepository } from '@/data/repositories/leave-repository';
import { createSessionRepository } from '@/data/repositories/session-repository';
import { createSubstitutionRepository } from '@/data/repositories/substitution-repository';
import { createUserRepository } from '@/data/repositories/user-repository';
import { createUserWatch } from '@/data/repositories/user-watch';
import { appConfig } from '@/services/config';
import { createLocalDataCleaner } from '@/services/local-data';
import { setUpNativeServices } from '@/services/native-setup';
import { clearPickedFiles } from '@/services/pick-file';
import { clearSharedFiles } from '@/services/share-file';
import { createAppPushRegistration } from '@/services/push';
import { SessionService } from '@/services/session';
import { createFirebaseAuthAdapter } from '@/services/session/firebase-auth-adapter';
import { createAsyncStorageAdapter } from '@/services/session/storage-adapter';

import type { Repositories } from './RepositoriesContext';

export function createAppSession(queryClient: QueryClient): SessionService {
  setUpNativeServices(appConfig);
  clearSharedFiles();
  clearPickedFiles();
  return new SessionService({
    auth: createFirebaseAuthAdapter(),
    api: createSessionRepository(apiClient()),
    storage: createAsyncStorageAdapter(),
    userWatch: createUserWatch(),
    clearLocalData: createLocalDataCleaner(appConfig, () => queryClient.clear()),
    allowedEmailDomain: appConfig.allowedEmailDomain,
    push: createAppPushRegistration(createDeviceRepository(apiClient()), appConfig.appVersion),
  });
}

export function createAppRepositories(): Repositories {
  const client = apiClient();
  return {
    users: createUserRepository(client),
    courses: createCourseRepository(client),
    classes: createClassRepository(client),
    subjects: createSubjectRepository(client),
    offerings: createOfferingRepository(client),
    teacherDirectory: createTeacherDirectoryRepository(),
    timeSlots: createTimeSlotRepository(client),
    academicTerms: createAcademicTermRepository(client),
    calendarEvents: createCalendarEventRepository(client),
    teachingSchedules: createTeachingScheduleRepository(client),
    substitutions: createSubstitutionRepository(client),
    notifications: createNotificationRepository(client),
    exports: createExportRepository(client),
    dashboard: createDashboardRepository(client),
    imports: createImportRepository(client),
    achievements: createAchievementRepository(client),
    leaves: createLeaveRepository(client),
  };
}
