import type { Shift } from '@/domain/enums';

export const ACHIEVEMENT_LEVELS = ['BRONZE', 'SILVER', 'GOLD', 'DIAMOND'] as const;
export type AchievementLevel = (typeof ACHIEVEMENT_LEVELS)[number];

export const ACHIEVEMENT_GROUPS = [
  { group: 'FIRSTS', codes: ['FIRST_SUBSTITUTION', 'FIRST_SWAP'] },
  { group: 'MILESTONES', codes: ['LEVEL_BRONZE', 'LEVEL_SILVER', 'LEVEL_GOLD', 'LEVEL_DIAMOND'] },
  {
    group: 'COLLABORATION',
    codes: [
      'LIFESAVER',
      'LAST_MINUTE',
      'QUICK_RESPONSE',
      'SUPPORT_NETWORK',
      'MULTI_COURSE',
      'ALL_SHIFTS',
      'SATURDAY_CLASS',
    ],
  },
  { group: 'ORGANIZATION', codes: ['PLANNER'] },
] as const;
export type AchievementGroup = (typeof ACHIEVEMENT_GROUPS)[number]['group'];
export type AchievementCode = (typeof ACHIEVEMENT_GROUPS)[number]['codes'][number];

export const ACHIEVEMENT_CODES: readonly AchievementCode[] = ACHIEVEMENT_GROUPS.flatMap(
  (entry) => entry.codes,
);

export function isAchievementCode(code: unknown): code is AchievementCode {
  return (ACHIEVEMENT_CODES as readonly unknown[]).includes(code);
}

export const MILESTONE: Record<AchievementLevel, AchievementCode> = {
  BRONZE: 'LEVEL_BRONZE',
  SILVER: 'LEVEL_SILVER',
  GOLD: 'LEVEL_GOLD',
  DIAMOND: 'LEVEL_DIAMOND',
};

export function milestoneLevel(code: AchievementCode): AchievementLevel | null {
  return ACHIEVEMENT_LEVELS.find((level) => MILESTONE[level] === code) ?? null;
}

export interface UnlockingLesson {
  substitutionId: string;
  date: string;
  startTime: string;
  endTime: string;
  subjectName: string;
  className: string;
}

export interface Achievement {
  code: AchievementCode;
  unlockedAt: Date | null;
  progress: { current: number; target: number } | null;
  shiftsDone: Shift[] | null;
  unlockedBy: UnlockingLesson | null;
  celebrated: boolean;
  fromHistory: boolean;
}

export interface Achievements {
  totalPeriods: number;
  level: AchievementLevel | null;
  levels: { level: AchievementLevel; minPeriods: number }[];
  achievements: Achievement[];
}
