import { Button, StateScreen } from '@/presentation/components';
import { t } from '@/presentation/i18n';

export interface AccessDisabledScreenProps {
  busy: boolean;
  onSignOut: () => void;
}

export function AccessDisabledScreen({ busy, onSignOut }: AccessDisabledScreenProps) {
  return (
    <StateScreen
      kind="locked"
      title={t.auth.disabledTitle}
      description={t.auth.disabledText}
      actions={
        <Button
          variant="secondary"
          compact
          label={t.auth.signOut}
          loading={busy}
          onPress={onSignOut}
        />
      }
    />
  );
}
