import { useState } from 'react';
import { StyleSheet, View } from 'react-native';

import { ApiError, NetworkError } from '@/domain/errors';
import type { Substitution } from '@/domain/models/substitution';
import {
  AppText,
  Banner,
  BottomSheet,
  Button,
  Dialog,
  TextField,
  useToast,
} from '@/presentation/components';
import { formatDayMonth, formatShortDay } from '@/presentation/format/date-time';
import { messageForCode, t } from '@/presentation/i18n';
import {
  conflictLine,
  timeRanges,
} from '@/presentation/screens/substitution-form/substitution-form';
import { useRepositories } from '@/presentation/session/RepositoriesContext';
import { useSessionService } from '@/presentation/session/SessionContext';
import { theme } from '@/presentation/theme';

const texts = t.detail;

export const MAX_REASON = 1000;

export function commonMessage(error: unknown): string {
  if (error instanceof NetworkError) return t.catalog.networkError;
  if (error instanceof ApiError && error.status === 412) return t.catalog.versionMismatch;
  return messageForCode(error instanceof ApiError ? error.code : null);
}

export function CancelSheet({
  substitution: s,
  onClose,
  onBlocked,
}: {
  substitution: Substitution;
  onClose: () => void;
  onBlocked: () => void;
}) {
  const { substitutions } = useRepositories();
  const session = useSessionService();
  const showToast = useToast();
  const [reason, setReason] = useState('');
  const [error, setError] = useState<string | null>(null);
  const [fieldError, setFieldError] = useState<string | null>(null);
  const [saving, setSaving] = useState(false);
  const [version] = useState(s.version);
  const empty = reason.trim().length === 0;
  const day = formatShortDay(s.date);

  async function cancel() {
    if ([...reason.trim()].length > MAX_REASON) {
      setFieldError(texts.reasonTooLong);
      return;
    }
    setSaving(true);
    setError(null);
    try {
      await substitutions.cancel(s.id, version, reason);
      showToast(texts.cancelled);
      onClose();
    } catch (caught) {
      if (session.handleApiError(caught)) return;
      if (caught instanceof ApiError && caught.code === 'INVALID_STATUS_TRANSITION') {
        showToast(texts.alreadyCancelled, 'error');
        onClose();
      } else if (caught instanceof ApiError && caught.code === 'DEPENDENT_SUBSTITUTION_EXISTS') {
        onBlocked();
      } else if (caught instanceof ApiError && caught.code === 'SUBSTITUTION_COMPLETED') {
        setError(texts.completedOnlyAdmin);
      } else if (
        caught instanceof ApiError &&
        caught.fieldErrors.some((f) => f.code === 'MAX_LENGTH')
      ) {
        setFieldError(texts.reasonTooLong);
      } else {
        setError(commonMessage(caught));
      }
    } finally {
      setSaving(false);
    }
  }

  return (
    <BottomSheet
      visible
      title={texts.cancelTitle}
      onClose={onClose}
      closeLabel={t.actions.close}
      footer={
        <View style={styles.row}>
          <View style={styles.flex}>
            <Button variant="secondary" label={texts.keep} onPress={onClose} />
          </View>
          <View style={styles.flex}>
            <Button
              testID="cancel-confirm"
              variant="destructive"
              label={texts.cancel}
              loading={saving}
              disabled={empty}
              accessibilityHint={empty ? texts.reasonNeeded : undefined}
              onPress={() => void cancel()}
            />
          </View>
        </View>
      }
    >
      {s.version !== version ? <Banner kind="warning" text={t.catalog.versionMismatch} /> : null}
      {error ? <Banner kind="error" text={error} /> : null}
      <View style={styles.summary}>
        <AppText variant="bodyStrong">
          {`${s.requesterName} → ${s.substituteName ?? texts.noSubstitute}`}
        </AppText>
        <AppText variant="bodySm" tone="secondary">
          {texts.summaryMeta(
            day.charAt(0).toUpperCase() + day.slice(1),
            timeRanges(s.timeSlots),
            s.className,
          )}
        </AppText>
      </View>
      {s.status === 'COMPLETED' ? <Banner kind="warning" text={texts.completedCancel} /> : null}
      <TextField
        testID="cancel-reason"
        label={texts.reasonLabel}
        value={reason}
        onChangeText={(text) => {
          setReason(text);
          setFieldError(null);
        }}
        multiline
        helper={empty ? texts.cancelReasonNeeded : texts.reasonHelp}
        error={fieldError}
        inputProps={{ placeholder: texts.reasonPlaceholder }}
      />
    </BottomSheet>
  );
}

type ReopenState =
  | { kind: 'ask'; error: string | null; blocked: boolean }
  | { kind: 'conflict'; text: string; openId: string | null };

export function ReopenDialog({
  substitution: s,
  requesterName,
  onClose,
  onOpen,
}: {
  substitution: Substitution;
  requesterName: string | null;
  onClose: () => void;
  onOpen: (id: string) => void;
}) {
  const { substitutions } = useRepositories();
  const session = useSessionService();
  const showToast = useToast();
  const [state, setState] = useState<ReopenState>({ kind: 'ask', error: null, blocked: false });
  const [saving, setSaving] = useState(false);
  const [version] = useState(s.version);
  const name = requesterName ?? s.requesterName;

  function refused(error: unknown): ReopenState {
    const code = error instanceof ApiError ? error.code : null;
    const block = (text: string): ReopenState => ({ kind: 'ask', error: text, blocked: true });
    switch (code) {
      case 'SCHEDULE_CONFLICT': {
        const conflicts = (error as ApiError).conflicts;
        const lines = conflicts.map((conflict) => conflictLine(conflict, requesterName));
        const openId = conflicts.find((c) => typeof c.conflicting_substitution_id === 'string')
          ?.conflicting_substitution_id as string | undefined;
        return {
          kind: 'conflict',
          text: [...lines, texts.reopenConflictTail].join(' '),
          openId: openId ?? null,
        };
      }
      case 'DATE_IN_PAST':
        return block(texts.reopenPast);
      case 'REQUESTER_NOT_ELIGIBLE':
        return block(texts.reopenInactive(name));
      case 'LESSON_NOT_IN_REQUESTER_SCHEDULE':
        return block(texts.reopenNotInSchedule(name));
      case 'NON_SCHOOL_DAY':
        return block(texts.reopenNonSchoolDay(formatDayMonth(s.date)));
      case 'INACTIVE_REFERENCE':
      case 'INVALID_STATUS_TRANSITION':
      case 'FORBIDDEN':
        return block(messageForCode(code));
      default:
        return { kind: 'ask', error: commonMessage(error), blocked: false };
    }
  }

  async function reopen() {
    setSaving(true);
    try {
      const { substituteDropped } = await substitutions.reopen(s.id, version);
      showToast(
        substituteDropped && s.substituteName
          ? texts.reopenedDropped(s.substituteName)
          : texts.reopenedToast(substituteDropped ? null : s.substituteName),
      );
      onClose();
    } catch (caught) {
      if (!session.handleApiError(caught)) setState(refused(caught));
    } finally {
      setSaving(false);
    }
  }

  if (state.kind === 'conflict') {
    const { openId } = state;
    return (
      <Dialog
        visible
        title={texts.reopenFailedTitle}
        text={state.text}
        confirmLabel={texts.understood}
        onConfirm={onClose}
        onCancel={onClose}
      >
        {openId ? (
          <Button
            testID="reopen-open-conflict"
            variant="secondary"
            label={texts.viewRecord}
            onPress={() => onOpen(openId)}
          />
        ) : null}
      </Dialog>
    );
  }
  return (
    <Dialog
      visible
      title={texts.reopenTitle}
      text={s.substituteName ? texts.reopenWith(s.substituteName) : texts.reopenWithout}
      confirmLabel={state.blocked ? undefined : texts.reopenConfirm}
      confirmLoading={saving}
      cancelLabel={texts.back}
      onConfirm={() => void reopen()}
      onCancel={onClose}
    >
      {s.version !== version ? <Banner kind="warning" text={t.catalog.versionMismatch} /> : null}
      {state.error ? <Banner kind="error" text={state.error} /> : null}
    </Dialog>
  );
}

const styles = StyleSheet.create({
  row: { flexDirection: 'row', gap: theme.space[3] },
  flex: { flex: 1 },
  summary: {
    gap: theme.space[1],
    padding: theme.space[4],
    borderRadius: theme.radius.lg,
    borderWidth: 1,
    borderColor: theme.color.border.subtle,
  },
});
