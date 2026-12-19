import { useEffect, useRef, useState } from 'react';
import { StyleSheet, View } from 'react-native';

import { ApiError } from '@/domain/errors';
import type { Substitution } from '@/domain/models/substitution';
import { todayIn } from '@/domain/time/month-grid';
import {
  AppText,
  Banner,
  BottomSheet,
  Button,
  Dialog,
  TextField,
  useToast,
} from '@/presentation/components';
import {
  formatDayMonth,
  formatLongDate,
  formatOnDay,
  formatShortDay,
  formatWeekdayDay,
} from '@/presentation/format/date-time';
import { substitutionTypeLabel, t } from '@/presentation/i18n';
import { DetailRow } from '@/presentation/screens/substitution-form/parts';
import { timeRanges } from '@/presentation/screens/substitution-form/substitution-form';
import { useRepositories } from '@/presentation/session/RepositoriesContext';
import { useSessionService } from '@/presentation/session/SessionContext';
import { theme } from '@/presentation/theme';

import { commonMessage, MAX_REASON } from './actions';
import { SwapSummary } from './SwapSummary';

const texts = t.detail;

const swapDayOf = (s: Substitution) => (s.classSwap ? formatWeekdayDay(s.classSwap.date) : null);

function overtaken(error: unknown): boolean {
  return (
    error instanceof ApiError &&
    (error.status === 412 ||
      error.code === 'INVALID_STATUS_TRANSITION' ||
      error.code === 'NOT_DESIGNATED_SUBSTITUTE')
  );
}

export function AcceptDialog({
  substitution: s,
  forName,
  meId,
  onClose,
}: {
  substitution: Substitution;
  forName: string | null;
  meId: string;
  onClose: () => void;
}) {
  const { substitutions } = useRepositories();
  const session = useSessionService();
  const showToast = useToast();
  const [version] = useState(s.version);
  const [saving, setSaving] = useState(false);
  const [error, setError] = useState<string | null>(null);
  const start = s.timeSlots[0]?.startTime ?? '';
  const end = s.timeSlots.at(-1)?.endTime ?? '';
  const day = formatOnDay(s.date);
  const past = s.date < todayIn();

  async function accept() {
    setSaving(true);
    setError(null);
    try {
      await substitutions.accept(s.id, version);
      showToast(forName ? texts.acceptedFor(forName) : texts.accepted(s.requesterName));
      onClose();
    } catch (caught) {
      if (session.handleApiError(caught)) return;
      if (overtaken(caught)) {
        showToast(t.catalog.versionMismatch, 'error');
        onClose();
      } else if (caught instanceof ApiError && caught.code === 'SCHEDULE_CONFLICT') {
        setError(forName ? texts.acceptConflictOther(forName) : texts.acceptConflictSelf);
      } else {
        setError(commonMessage(caught));
      }
    } finally {
      setSaving(false);
    }
  }

  return (
    <Dialog
      visible
      title={s.classSwap ? texts.acceptSwapTitle : texts.acceptTitle}
      text={
        s.classSwap
          ? undefined
          : forName
            ? texts.acceptOther(forName, s.subjectName, s.className, day, start, end)
            : texts.acceptSelf(s.subjectName, s.className, day, start, end)
      }
      confirmLabel={texts.acceptConfirm}
      confirmLoading={saving}
      cancelLabel={texts.back}
      onConfirm={() => void accept()}
      onCancel={onClose}
    >
      <SwapSummary substitution={s} meId={meId} />
      {past ? (
        <AppText variant="bodyMd" tone="secondary">
          {forName
            ? texts.acceptPastOther(forName, formatDayMonth(s.date))
            : texts.acceptPastSelf(formatDayMonth(s.date))}
        </AppText>
      ) : null}
      {error ? <Banner kind="error" text={error} /> : null}
    </Dialog>
  );
}

function conflictWhen(error: ApiError): string {
  const conflict = error.conflicts[0];
  const text = (value: unknown) => (typeof value === 'string' ? value : '');
  return conflict && text(conflict.date)
    ? `${formatShortDay(text(conflict.date))}, ${text(conflict.start_time)}–${text(conflict.end_time)}`
    : '';
}

export function VolunteerSheet({
  substitution: s,
  onClose,
}: {
  substitution: Substitution;
  onClose: () => void;
}) {
  const { substitutions } = useRepositories();
  const session = useSessionService();
  const showToast = useToast();
  const [version] = useState(s.version);
  const [saving, setSaving] = useState(false);
  const sending = useRef(false);
  const [overtook, setOvertook] = useState(false);
  const [refusal, setRefusal] = useState<{ title: string; text: string } | null>(null);
  const [error, setError] = useState<string | null>(null);

  async function volunteer() {
    if (sending.current) return;
    sending.current = true;
    setSaving(true);
    setError(null);
    try {
      await substitutions.volunteer(s.id, version);
      showToast(texts.volunteered(s.requesterName));
      onClose();
    } catch (caught) {
      if (session.handleApiError(caught)) return;
      const code = caught instanceof ApiError ? caught.code : null;
      if (overtaken(caught)) {
        setOvertook(true);
      } else if (code === 'DATE_IN_PAST') {
        showToast(texts.volunteerStarted, 'error');
        onClose();
      } else if (code === 'SCHEDULE_CONFLICT') {
        setRefusal({
          title: texts.volunteerConflictTitle,
          text: texts.volunteerConflict(conflictWhen(caught as ApiError)),
        });
      } else if (code === 'SUBSTITUTE_NOT_ELIGIBLE') {
        setRefusal({ title: texts.volunteerNotEligibleTitle, text: texts.volunteerNotEligible });
      } else {
        setError(commonMessage(caught));
      }
    } finally {
      sending.current = false;
      setSaving(false);
    }
  }

  useEffect(() => {
    if (!overtook || s.version === version) return;
    showToast(
      s.status !== 'CANCELLED' && s.substituteId !== null
        ? texts.volunteerTaken
        : texts.volunteerChanged,
      'error',
    );
    onClose();
  }, [overtook, s, version, showToast, onClose]);

  if (refusal) {
    return (
      <Dialog
        visible
        title={refusal.title}
        text={refusal.text}
        confirmLabel={texts.understood}
        onConfirm={onClose}
        onCancel={onClose}
      />
    );
  }
  return (
    <BottomSheet
      visible
      title={texts.volunteerTitle}
      onClose={onClose}
      closeLabel={t.actions.close}
      footer={
        <View style={styles.stack}>
          <Button
            testID="volunteer-confirm"
            label={texts.volunteerConfirm}
            loading={saving || overtook}
            onPress={() => void volunteer()}
          />
          <Button
            variant="secondary"
            label={texts.back}
            disabled={saving || overtook}
            onPress={onClose}
          />
        </View>
      }
    >
      {error ? <Banner kind="error" text={error} /> : null}
      <AppText variant="bodySm" tone="secondary">
        {texts.volunteerInfo(s.requesterName)}
      </AppText>
      <View style={styles.summary}>
        <AppText variant="overline" tone="secondary" accessibilityRole="header">
          {texts.volunteerSummary}
        </AppText>
        <DetailRow label={texts.subject} value={s.subjectName} />
        <DetailRow label={texts.class} value={s.className} />
        <DetailRow label={texts.date} value={formatLongDate(s.date)} />
        <DetailRow label={texts.volunteerTime} value={timeRanges(s.timeSlots)} />
        <DetailRow label={texts.volunteerType} value={substitutionTypeLabel[s.type]} />
        <DetailRow label={texts.volunteerRequester} value={s.requesterName} />
      </View>
    </BottomSheet>
  );
}

function useReason() {
  const [reason, setReason] = useState('');
  const [fieldError, setFieldError] = useState<string | null>(null);
  return {
    reason,
    fieldError,
    setFieldError,
    empty: reason.trim().length === 0,
    tooLong: () => [...reason.trim()].length > MAX_REASON,
    onChangeText: (text: string) => {
      setReason(text);
      setFieldError(null);
    },
  };
}

export function DeclineSheet({
  substitution: s,
  forName,
  onClose,
  onBlocked,
}: {
  substitution: Substitution;
  forName: string | null;
  onClose: () => void;
  onBlocked: () => void;
}) {
  const { substitutions } = useRepositories();
  const session = useSessionService();
  const showToast = useToast();
  const [version] = useState(s.version);
  const [saving, setSaving] = useState(false);
  const [error, setError] = useState<string | null>(null);
  const field = useReason();
  const swapDay = swapDayOf(s);

  async function decline() {
    if (field.tooLong()) {
      field.setFieldError(texts.reasonTooLong);
      return;
    }
    setSaving(true);
    setError(null);
    try {
      await substitutions.decline(s.id, version, field.reason);
      showToast(forName ? texts.declinedFor(forName) : texts.declined(s.requesterName));
      onClose();
    } catch (caught) {
      if (session.handleApiError(caught)) return;
      if (overtaken(caught)) {
        showToast(t.catalog.versionMismatch, 'error');
        onClose();
      } else if (caught instanceof ApiError && caught.code === 'DEPENDENT_SUBSTITUTION_EXISTS') {
        onBlocked();
      } else if (
        caught instanceof ApiError &&
        caught.fieldErrors.some((problem) => problem.code === 'MAX_LENGTH')
      ) {
        field.setFieldError(texts.reasonTooLong);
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
      title={
        forName
          ? texts.declineTitleFor(forName)
          : swapDay
            ? texts.declineSwapTitle
            : texts.declineTitle
      }
      onClose={onClose}
      closeLabel={t.actions.close}
      footer={
        <View style={styles.row}>
          <View style={styles.flex}>
            <Button variant="tertiary" label={texts.back} onPress={onClose} />
          </View>
          <View style={styles.flex}>
            <Button
              testID="decline-confirm"
              variant="secondary"
              label={swapDay ? texts.declineSwapConfirm : texts.declineConfirm}
              loading={saving}
              disabled={field.empty}
              accessibilityHint={field.empty ? texts.reasonNeeded : undefined}
              onPress={() => void decline()}
            />
          </View>
        </View>
      }
    >
      {error ? <Banner kind="error" text={error} /> : null}
      <AppText variant="bodySm" tone="secondary">
        {swapDay
          ? forName
            ? texts.declineSwapInfoFor(forName, swapDay, s.requesterName)
            : texts.declineSwapInfo(swapDay, s.requesterName)
          : forName
            ? texts.declineInfoFor(s.requesterName, forName)
            : texts.declineInfo(s.requesterName)}
      </AppText>
      <TextField
        testID="decline-reason"
        label={texts.declineReason}
        value={field.reason}
        onChangeText={field.onChangeText}
        multiline
        helper={field.empty ? texts.reasonNeeded : null}
        error={field.fieldError}
      />
    </BottomSheet>
  );
}

export function RespondSheet({
  name,
  onAccept,
  onDecline,
  onClose,
}: {
  name: string;
  onAccept: () => void;
  onDecline: () => void;
  onClose: () => void;
}) {
  return (
    <BottomSheet
      visible
      title={texts.respondTitle(name)}
      onClose={onClose}
      closeLabel={t.actions.close}
      footer={
        <View style={styles.stack}>
          <Button testID="respond-accept" label={texts.acceptFor} onPress={onAccept} />
          <Button
            testID="respond-decline"
            variant="secondary"
            label={texts.declineFor}
            onPress={onDecline}
          />
        </View>
      }
    >
      <AppText variant="bodySm" tone="secondary">
        {texts.respondText(name)}
      </AppText>
    </BottomSheet>
  );
}

export function WithdrawSheet({
  substitution: s,
  onClose,
  onLate,
  onBlocked,
}: {
  substitution: Substitution;
  onClose: () => void;
  onLate: () => void;
  onBlocked: () => void;
}) {
  const { substitutions } = useRepositories();
  const session = useSessionService();
  const showToast = useToast();
  const [version] = useState(s.version);
  const [saving, setSaving] = useState(false);
  const [error, setError] = useState<string | null>(null);
  const field = useReason();
  const swapDay = swapDayOf(s);

  async function withdraw() {
    if (field.tooLong()) {
      field.setFieldError(texts.reasonTooLong);
      return;
    }
    setSaving(true);
    setError(null);
    try {
      await substitutions.withdraw(s.id, version, field.reason);
      showToast(texts.withdrawn(s.requesterName));
      onClose();
    } catch (caught) {
      if (session.handleApiError(caught)) return;
      if (caught instanceof ApiError && caught.code === 'WITHDRAWAL_DEADLINE_PASSED') {
        onLate();
      } else if (caught instanceof ApiError && caught.code === 'DEPENDENT_SUBSTITUTION_EXISTS') {
        onBlocked();
      } else if (overtaken(caught)) {
        showToast(t.catalog.versionMismatch, 'error');
        onClose();
      } else if (
        caught instanceof ApiError &&
        caught.fieldErrors.some((problem) => problem.code === 'MAX_LENGTH')
      ) {
        field.setFieldError(texts.reasonTooLong);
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
      title={swapDay ? texts.withdrawSwapTitle : texts.withdrawTitle}
      onClose={onClose}
      closeLabel={t.actions.close}
      footer={
        <View style={styles.row}>
          <View style={styles.flex}>
            <Button
              variant="secondary"
              label={swapDay ? texts.keepSwap : texts.keep}
              onPress={onClose}
            />
          </View>
          <View style={styles.flex}>
            <Button
              testID="withdraw-confirm"
              variant="destructive"
              label={swapDay ? texts.withdrawSwap : texts.withdraw}
              loading={saving}
              disabled={field.empty}
              accessibilityHint={field.empty ? texts.reasonNeeded : undefined}
              onPress={() => void withdraw()}
            />
          </View>
        </View>
      }
    >
      {error ? <Banner kind="error" text={error} /> : null}
      <AppText variant="bodySm" tone="secondary">
        {swapDay
          ? texts.withdrawSwapInfo(
              s.requesterName,
              formatShortDay(s.date),
              timeRanges(s.timeSlots),
              swapDay,
            )
          : texts.withdrawInfo(s.requesterName, formatShortDay(s.date), timeRanges(s.timeSlots))}
      </AppText>
      <TextField
        testID="withdraw-reason"
        label={texts.withdrawReason}
        value={field.reason}
        onChangeText={field.onChangeText}
        multiline
        helper={field.empty ? texts.reasonNeeded : null}
        error={field.fieldError}
      />
    </BottomSheet>
  );
}

export function LateWithdrawDialog({
  substitution: s,
  onClose,
}: {
  substitution: Substitution;
  onClose: () => void;
}) {
  return (
    <Dialog
      visible
      title={texts.lateTitle}
      text={texts.lateText(formatDayMonth(s.date), s.timeSlots[0]?.startTime ?? '')}
      confirmLabel={texts.understood}
      onConfirm={onClose}
      onCancel={onClose}
    />
  );
}

const styles = StyleSheet.create({
  row: { flexDirection: 'row', gap: theme.space[3] },
  flex: { flex: 1 },
  stack: { gap: theme.space[2] },
  summary: {
    gap: theme.space[3],
    padding: theme.space[4],
    borderRadius: theme.radius.lg,
    borderWidth: 1,
    borderColor: theme.color.border.subtle,
  },
});
