import {
  ACHIEVEMENT_CODES,
  ACHIEVEMENT_GROUPS,
  type Achievement,
  type AchievementGroup,
  type AchievementLevel,
  type Achievements,
  milestoneLevel,
} from '@/domain/models/achievement';

const byThreshold = (view: Achievements) =>
  [...view.levels].sort((a, b) => a.minPeriods - b.minPeriods);

function reachedIndex(view: Achievements): number {
  const levels = byThreshold(view);
  const recorded = levels.findIndex((entry) => entry.level === view.level);
  const byTotal = levels.reduce(
    (found, entry, index) => (entry.minPeriods <= view.totalPeriods ? index : found),
    -1,
  );
  return Math.max(recorded, byTotal);
}

export function reachedLevel(view: Achievements): AchievementLevel | null {
  return byThreshold(view)[reachedIndex(view)]?.level ?? null;
}

export function nextLevel(
  view: Achievements,
): { level: AchievementLevel; minPeriods: number; missing: number } | null {
  const next = byThreshold(view)[reachedIndex(view) + 1];
  return next ? { ...next, missing: next.minPeriods - view.totalPeriods } : null;
}

const catalogOrder = (achievement: Achievement) => ACHIEVEMENT_CODES.indexOf(achievement.code);

export function latestUnlocked(list: Achievement[], count = 3): Achievement[] {
  return list
    .filter((achievement) => achievement.unlockedAt !== null)
    .sort(
      (a, b) =>
        b.unlockedAt!.getTime() - a.unlockedAt!.getTime() || catalogOrder(a) - catalogOrder(b),
    )
    .slice(0, count);
}

export interface AchievementGroupView {
  group: AchievementGroup;
  items: Achievement[];
  unlocked: number;
}

export function groupAchievements(list: Achievement[]): AchievementGroupView[] {
  return ACHIEVEMENT_GROUPS.map(({ group, codes }) => {
    const items = codes.flatMap((code) => list.filter((item) => item.code === code));
    return { group, items, unlocked: items.filter((item) => item.unlockedAt !== null).length };
  }).filter((entry) => entry.items.length > 0);
}

export interface Celebration {
  kind: 'single' | 'level' | 'several' | 'history';
  items: Achievement[];
}

export function celebrationOf(
  view: Achievements,
  shown: ReadonlySet<string> = new Set(),
): Celebration | null {
  const items = view.achievements
    .filter((item) => item.unlockedAt !== null && !item.celebrated && !shown.has(item.code))
    .sort((a, b) => catalogOrder(a) - catalogOrder(b));
  if (items.length === 0) return null;
  if (items.some((item) => item.fromHistory)) return { kind: 'history', items };
  if (items.length > 1) return { kind: 'several', items };
  return { kind: milestoneLevel(items[0]!.code) ? 'level' : 'single', items };
}
