import { Button, StateScreen } from '@/presentation/components';
import { t } from '@/presentation/i18n';

export interface NotificationPermissionScreenProps {
  busy: boolean;
  onEnable: () => void;
  onLater: () => void;
}

export function NotificationPermissionScreen({
  busy,
  onEnable,
  onLater,
}: NotificationPermissionScreenProps) {
  return (
    <StateScreen
      kind="notifications"
      size="lg"
      title={t.auth.notificationTitle}
      description={t.auth.notificationText}
      actions={
        <>
          <Button label={t.auth.notificationEnable} loading={busy} onPress={onEnable} />
          <Button
            variant="tertiary"
            label={t.auth.notificationLater}
            disabled={busy}
            onPress={onLater}
          />
        </>
      }
    />
  );
}
