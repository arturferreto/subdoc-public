import { campusInstant } from '../local-date';

describe('campusInstant', () => {
  it('reads a campus date and time in America/Sao_Paulo (UTC-3, no daylight saving)', () => {
    expect(campusInstant('2026-10-14', '08:20').toISOString()).toBe('2026-10-14T11:20:00.000Z');
  });
});
