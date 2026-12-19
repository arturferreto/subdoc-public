import type { Achievement, Achievements } from '@/domain/models/achievement';
import { reachedLevel } from '@/domain/policies/achievements';
import { formatInstantDate } from '@/presentation/format/date-time';
import { t } from '@/presentation/i18n';

const texts = t.achievements;

export function progressText(achievement: Achievement): string | null {
  const { progress } = achievement;
  return progress
    ? texts.progress(progress.current, progress.target, texts.units[achievement.code])
    : null;
}

export function achievementLabel(achievement: Achievement): string {
  const name = texts.names[achievement.code];
  if (achievement.unlockedAt) {
    return texts.unlockedLabel(name, formatInstantDate(achievement.unlockedAt));
  }
  const progress = progressText(achievement);
  return progress ? texts.progressLabel(name, progress) : texts.lockedLabel(name);
}

export function levelTitle(view: Achievements): string {
  const level = reachedLevel(view);
  return level ? texts.levelTitle(texts.levels[level]) : texts.noLevel;
}
