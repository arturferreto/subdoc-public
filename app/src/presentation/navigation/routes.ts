import type { AchievementCode } from '@/domain/models/achievement';
import type { ImportType } from '@/domain/models/import';
import type { HistoryPreset } from '@/domain/policies/substitution-filters';

export const DETAIL_ROUTE = 'substitutions/[id]/index';

export const presetHistory = (preset: HistoryPreset) => ({
  pathname: '/history' as const,
  params: { preset: `${preset}:${Date.now()}` },
});

export const flaggedHistory = () => presetHistory('review');

export const importRoute = (type: ImportType) => ({
  pathname: '/management/import' as const,
  params: { type },
});

export function notificationRoute(notification: {
  type: string;
  substitutionId: string;
  achievementCode: AchievementCode | null;
  leaveId: string | null;
}) {
  if (notification.type === 'ACHIEVEMENT_UNLOCKED' || notification.type === 'LEVEL_UP') {
    return notification.achievementCode
      ? { pathname: '/achievements' as const, params: { code: notification.achievementCode } }
      : { pathname: '/achievements' as const };
  }
  if (notification.leaveId) {
    return { pathname: '/leaves/[id]' as const, params: { id: notification.leaveId } };
  }
  return { pathname: '/substitutions/[id]' as const, params: { id: notification.substitutionId } };
}
