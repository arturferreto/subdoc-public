import { call, callWithoutBody } from '@/data/api/call';
import type { ApiClient } from '@/data/api/client';
import {
  isAchievementCode,
  type AchievementCode,
  type Achievements,
} from '@/domain/models/achievement';

export interface AchievementRepository {
  read(): Promise<Achievements>;
  celebrate(codes: AchievementCode[]): Promise<void>;
}

export function createAchievementRepository(client: ApiClient): AchievementRepository {
  return {
    async read() {
      const data = await call((signal) => client.GET('/v1/me/achievements', { signal }));
      return {
        totalPeriods: data.total_periods,
        level: data.level ?? null,
        levels: data.levels.map((entry) => ({ level: entry.level, minPeriods: entry.min_periods })),
        achievements: data.achievements.flatMap((item) => {
          const code = item.code;
          if (!isAchievementCode(code)) return [];
          const lesson = item.unlocked_by;
          return [
            {
              code,
              unlockedAt: item.unlocked_at ? new Date(item.unlocked_at) : null,
              progress: item.progress ?? null,
              shiftsDone: item.shifts_done ?? null,
              unlockedBy: lesson
                ? {
                    substitutionId: lesson.substitution_id,
                    date: lesson.date,
                    startTime: lesson.start_time,
                    endTime: lesson.end_time,
                    subjectName: lesson.subject_name,
                    className: lesson.class_name,
                  }
                : null,
              celebrated: item.celebrated,
              fromHistory: item.from_history,
            },
          ];
        }),
      };
    },

    async celebrate(codes) {
      await callWithoutBody((signal) =>
        client.POST('/v1/me/achievements/celebrated', { body: { codes }, signal }),
      );
    },
  };
}
