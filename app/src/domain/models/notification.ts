import type { AchievementCode } from '@/domain/models/achievement';

export interface AppNotification {
  id: string;
  substitutionId: string;
  type: string;
  achievementCode: AchievementCode | null;
  leaveId: string | null;
  title: string;
  message: string;
  isRead: boolean;
  createdAt: Date | null;
}

export const UNREAD_CAP = 100;
