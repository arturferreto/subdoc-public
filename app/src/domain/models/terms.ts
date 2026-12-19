export const TERMS_VERSION = '1.0';

export interface TermsAcceptance {
  version: string;
  acceptedAt: string;
}

export function needsTermsAcceptance(acceptance: TermsAcceptance | null): boolean {
  return acceptance?.version !== TERMS_VERSION;
}
