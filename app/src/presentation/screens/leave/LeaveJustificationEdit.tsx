import { useState } from 'react';

import type { Leave } from '@/domain/models/leave';
import { justificationLength, validateJustification } from '@/domain/validation/justification';
import {
  AppText,
  Banner,
  BottomSheet,
  Button,
  Dialog,
  TextField,
  useToast,
} from '@/presentation/components';
import { t } from '@/presentation/i18n';
import { commonMessage } from '@/presentation/screens/substitution-detail/actions';
import { useRepositories } from '@/presentation/session/RepositoriesContext';
import { useSessionService } from '@/presentation/session/SessionContext';

const texts = t.leave;

export function LeaveJustificationEdit({
  leave,
  current,
  activity,
  onClose,
}: {
  leave: Leave;
  current: string;
  activity: number;
  onClose: () => void;
}) {
  const { leaves } = useRepositories();
  const session = useSessionService();
  const showToast = useToast();
  const [text, setText] = useState(current);
  const [step, setStep] = useState<'edit' | 'declare'>('edit');
  const [fieldError, setFieldError] = useState<string | null>(null);
  const [error, setError] = useState<string | null>(null);
  const [saving, setSaving] = useState(false);

  function next() {
    const invalid = validateJustification(text);
    if (invalid) {
      setFieldError(
        invalid === 'required'
          ? t.newSubstitution.justificationRequired
          : t.newSubstitution.justificationTooLong,
      );
      return;
    }
    setError(null);
    setStep('declare');
  }

  async function save() {
    setSaving(true);
    setError(null);
    try {
      const results = await leaves.updateJustification(leave.id, text);
      const failed = results.filter((result) => result.outcome === 'FAILED').length;
      if (failed > 0) showToast(texts.justificationNotSaved(failed), 'error');
      else {
        showToast(
          texts.justificationSaved(results.filter((result) => result.outcome === 'DONE').length),
        );
      }
      onClose();
    } catch (caught) {
      if (session.handleApiError(caught)) return;
      setError(commonMessage(caught));
    } finally {
      setSaving(false);
    }
  }

  return (
    <>
      <BottomSheet
        visible={step === 'edit'}
        title={texts.editJustification}
        onClose={onClose}
        closeLabel={t.actions.close}
        footer={
          <Button
            testID="leave-justification-save"
            label={texts.editJustificationSave}
            onPress={next}
          />
        }
      >
        <TextField
          testID="leave-justification-edit"
          label={texts.justificationLabel}
          value={text}
          onChangeText={(value) => {
            setText(value);
            setFieldError(null);
          }}
          multiline
          counter={t.newSubstitution.counter(justificationLength(text))}
          helper={texts.editJustificationNote}
          error={fieldError}
        />
      </BottomSheet>
      <Dialog
        visible={step === 'declare'}
        title={t.editSubstitution.declarationTitle}
        text={t.newSubstitution.declarationText}
        confirmLabel={t.newSubstitution.declarationAccept}
        confirmLoading={saving}
        cancelLabel={texts.back}
        onConfirm={() => void save()}
        onCancel={() => setStep('edit')}
      >
        {activity > 0 ? (
          <AppText variant="bodySm" tone="secondary">
            {texts.declarationScope(activity)}
          </AppText>
        ) : null}
        {error ? <Banner kind="error" text={error} /> : null}
      </Dialog>
    </>
  );
}
