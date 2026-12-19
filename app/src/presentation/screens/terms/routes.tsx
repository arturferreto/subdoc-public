import { useMe, useSessionService } from '@/presentation/session/SessionContext';
import { termsDocument } from '@/presentation/i18n/terms-of-use';
import { appConfig } from '@/services/config';
import { useIsOnline } from '@/services/connectivity';

import { TermsAcceptanceScreen } from './TermsAcceptanceScreen';
import { TermsScreen } from './TermsScreen';

const sections = () =>
  termsDocument({ institution: appConfig.institutionName, contact: appConfig.termsContact });

export function TermsAcceptanceRoute() {
  const me = useMe();
  const session = useSessionService();
  const online = useIsOnline();
  if (!me) {
    return null;
  }
  return (
    <TermsAcceptanceScreen
      newVersion={me.termsAcceptance !== null}
      online={online}
      sections={sections()}
      onAccept={() => session.acceptTerms()}
      onSignOut={() => session.signOut()}
    />
  );
}

export function TermsRoute() {
  const acceptance = useMe()?.termsAcceptance;
  return acceptance ? <TermsScreen acceptance={acceptance} sections={sections()} /> : null;
}
