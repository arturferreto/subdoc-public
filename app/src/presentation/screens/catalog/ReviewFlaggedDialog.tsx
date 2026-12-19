import { Dialog } from '@/presentation/components';
import { t } from '@/presentation/i18n';

export interface ReviewFlaggedDialogProps {
  title: string;
  count: number;
  onView: () => void;
  onClose: () => void;
}

export function ReviewFlaggedDialog({ title, count, onView, onClose }: ReviewFlaggedDialogProps) {
  return (
    <Dialog
      visible
      title={title}
      text={t.catalog.flaggedText(count)}
      confirmLabel={t.catalog.viewSubstitutions}
      cancelLabel={t.catalog.close}
      onConfirm={onView}
      onCancel={onClose}
    />
  );
}
