import { needsTermsAcceptance, TERMS_VERSION } from '../terms';

const acceptedAt = '2026-11-06T17:32:00Z';

describe('needsTermsAcceptance', () => {
  it('asks when there is no acceptance', () => {
    expect(needsTermsAcceptance(null)).toBe(true);
  });

  it('does not ask for the bundled version', () => {
    expect(needsTermsAcceptance({ version: TERMS_VERSION, acceptedAt })).toBe(false);
  });

  it.each(['0.9', '9.9'])('asks for version %s, older or newer than the bundled one', (version) => {
    expect(needsTermsAcceptance({ version, acceptedAt })).toBe(true);
  });
});
