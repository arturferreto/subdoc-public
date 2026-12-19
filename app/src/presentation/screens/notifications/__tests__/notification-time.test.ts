import { formatNotificationTime } from '../notification-time';

const now = new Date('2026-10-13T15:00:00Z');

describe('formatNotificationTime', () => {
  it.each([
    ['2026-10-13T14:59:30Z', 'agora'],
    ['2026-10-13T15:00:40Z', 'agora'],
    ['2026-10-13T14:55:00Z', 'há 5 min'],
    ['2026-10-13T13:00:00Z', 'há 2 h'],
    ['2026-10-13T03:30:00Z', 'há 11 h'],
    ['2026-10-13T02:30:00Z', 'ontem'],
    ['2026-10-11T15:00:00Z', '11/10'],
    ['2025-10-11T15:00:00Z', '11/10/2025'],
  ])('%s reads %s', (instant, text) => {
    expect(formatNotificationTime(new Date(instant), now)).toBe(text);
  });
});
