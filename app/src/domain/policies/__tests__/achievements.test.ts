import type { Achievement, Achievements } from '@/domain/models/achievement';

import {
  celebrationOf,
  groupAchievements,
  latestUnlocked,
  nextLevel,
  reachedLevel,
} from '../achievements';

const LEVELS: Achievements['levels'] = [
  { level: 'BRONZE', minPeriods: 5 },
  { level: 'SILVER', minPeriods: 10 },
  { level: 'GOLD', minPeriods: 25 },
  { level: 'DIAMOND', minPeriods: 50 },
];

const item = (code: Achievement['code'], unlockedAt: string | null = null): Achievement => ({
  code,
  unlockedAt: unlockedAt ? new Date(unlockedAt) : null,
  progress: null,
  shiftsDone: null,
  unlockedBy: null,
  celebrated: true,
  fromHistory: false,
});

const view = (overrides: Partial<Achievements> = {}): Achievements => ({
  totalPeriods: 0,
  level: null,
  levels: LEVELS,
  achievements: [],
  ...overrides,
});

describe('achievement levels (V-03)', () => {
  it('has no level below 5 periods and Bronze from 5 on', () => {
    expect(reachedLevel(view({ totalPeriods: 4 }))).toBeNull();
    expect(reachedLevel(view({ totalPeriods: 5, level: 'BRONZE' }))).toBe('BRONZE');
  });

  it('keeps the highest level reached when an edit lowers the total (M-06)', () => {
    expect(reachedLevel(view({ totalPeriods: 9, level: 'SILVER' }))).toBe('SILVER');
  });

  it('shows the level the total already reached before the server records it', () => {
    expect(reachedLevel(view({ totalPeriods: 10, level: 'BRONZE' }))).toBe('SILVER');
  });

  it('counts the periods missing for the next level', () => {
    expect(nextLevel(view({ totalPeriods: 0 }))).toEqual({
      level: 'BRONZE',
      minPeriods: 5,
      missing: 5,
    });
    expect(nextLevel(view({ totalPeriods: 7, level: 'BRONZE' }))).toEqual({
      level: 'SILVER',
      minPeriods: 10,
      missing: 3,
    });
    expect(nextLevel(view({ totalPeriods: 9, level: 'SILVER' }))).toEqual({
      level: 'GOLD',
      minPeriods: 25,
      missing: 16,
    });
  });

  it('has no next level at Diamond', () => {
    expect(nextLevel(view({ totalPeriods: 52, level: 'DIAMOND' }))).toBeNull();
  });

  it('reads the levels in any order', () => {
    const shuffled = view({ totalPeriods: 7, level: 'BRONZE', levels: [...LEVELS].reverse() });
    expect(reachedLevel(shuffled)).toBe('BRONZE');
    expect(nextLevel(shuffled)?.level).toBe('SILVER');
  });
});

describe('achievement lists', () => {
  it('takes the 3 latest unlocked, newest first; a tie keeps the catalog order', () => {
    const list = [
      item('LIFESAVER', '2026-10-14T18:00:00Z'),
      item('MULTI_COURSE'),
      item('QUICK_RESPONSE', '2026-10-07T18:00:00Z'),
      item('FIRST_SUBSTITUTION', '2026-10-01T18:00:00Z'),
      item('LEVEL_BRONZE', '2026-10-09T18:00:00Z'),
      item('FIRST_SWAP', '2026-10-14T18:00:00Z'),
    ];

    expect(latestUnlocked(list).map((entry) => entry.code)).toEqual([
      'FIRST_SWAP',
      'LIFESAVER',
      'LEVEL_BRONZE',
    ]);
  });

  it('groups in the catalog order and counts the unlocked of each group', () => {
    const groups = groupAchievements([
      item('PLANNER'),
      item('LEVEL_SILVER'),
      item('FIRST_SWAP'),
      item('LEVEL_BRONZE', '2026-10-09T18:00:00Z'),
      item('FIRST_SUBSTITUTION', '2026-10-01T18:00:00Z'),
    ]);

    expect(groups).toEqual([
      {
        group: 'FIRSTS',
        unlocked: 1,
        items: [
          expect.objectContaining({ code: 'FIRST_SUBSTITUTION' }),
          expect.objectContaining({ code: 'FIRST_SWAP' }),
        ],
      },
      {
        group: 'MILESTONES',
        unlocked: 1,
        items: [
          expect.objectContaining({ code: 'LEVEL_BRONZE' }),
          expect.objectContaining({ code: 'LEVEL_SILVER' }),
        ],
      },
      { group: 'ORGANIZATION', unlocked: 0, items: [expect.objectContaining({ code: 'PLANNER' })] },
    ]);
  });
});

describe('celebration sheet', () => {
  const unlocked = (code: Achievement['code'], overrides: Partial<Achievement> = {}) => ({
    ...item(code, '2026-10-14T18:00:00Z'),
    celebrated: false,
    ...overrides,
  });

  it('has nothing to celebrate when every unlocked one was shown, and never a locked one', () => {
    expect(
      celebrationOf(
        view({ achievements: [unlocked('LIFESAVER', { celebrated: true }), item('PLANNER')] }),
      ),
    ).toBeNull();
  });

  it('celebrates one achievement (4a) or a new level (4c)', () => {
    expect(celebrationOf(view({ achievements: [unlocked('LIFESAVER')] }))).toEqual({
      kind: 'single',
      items: [expect.objectContaining({ code: 'LIFESAVER' })],
    });
    expect(celebrationOf(view({ achievements: [unlocked('LEVEL_SILVER')] }))?.kind).toBe('level');
  });

  it('puts several in one sheet, in the catalog order (4b)', () => {
    const celebration = celebrationOf(
      view({
        achievements: [unlocked('QUICK_RESPONSE'), unlocked('LEVEL_SILVER'), unlocked('LIFESAVER')],
      }),
    );

    expect(celebration?.kind).toBe('several');
    expect(celebration?.items.map((entry) => entry.code)).toEqual([
      'LEVEL_SILVER',
      'LIFESAVER',
      'QUICK_RESPONSE',
    ]);
  });

  it('shows what the history unlocked at the release in its own sheet (4d)', () => {
    const celebration = celebrationOf(
      view({
        achievements: [
          unlocked('FIRST_SUBSTITUTION', { fromHistory: true }),
          unlocked('LEVEL_BRONZE', { fromHistory: true }),
        ],
      }),
    );

    expect(celebration?.kind).toBe('history');
    expect(celebration?.items).toHaveLength(2);
  });

  it('leaves out the ones this session already showed', () => {
    const list = [unlocked('LIFESAVER'), unlocked('QUICK_RESPONSE')];

    expect(celebrationOf(view({ achievements: list }), new Set(['LIFESAVER']))).toEqual({
      kind: 'single',
      items: [expect.objectContaining({ code: 'QUICK_RESPONSE' })],
    });
  });
});
