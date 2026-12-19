import { Button, StateScreen } from '@/presentation/components';
import { t } from '@/presentation/i18n';

export interface UpdateRequiredScreenProps {
  downloadUrl: string | null;
  onDownload: (url: string) => void;
}

export function UpdateRequiredScreen({ downloadUrl, onDownload }: UpdateRequiredScreenProps) {
  return (
    <StateScreen
      kind="update"
      title={t.auth.updateTitle}
      description={downloadUrl ? t.auth.updateText : t.auth.updateUnavailable}
      actions={
        downloadUrl ? (
          <Button compact label={t.auth.updateAction} onPress={() => onDownload(downloadUrl)} />
        ) : null
      }
    />
  );
}
