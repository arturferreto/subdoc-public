import Bell from 'lucide-react-native/icons/bell';
import { useState } from 'react';
import { StyleSheet, View } from 'react-native';

import type { SubstitutionStatus } from '@/domain/enums';
import { ApiError } from '@/domain/errors';
import type { Leave } from '@/domain/models/leave';
import type { Me } from '@/domain/models/me';
import type { Substitution } from '@/domain/models/substitution';
import {
  AppText,
  Banner,
  BottomSheet,
  Button,
  TextField,
  useToast,
} from '@/presentation/components';
import { formatCardDay } from '@/presentation/format/date-time';
import { messageForCode, t } from '@/presentation/i18n';
import { commonMessage, MAX_REASON } from '@/presentation/screens/substitution-detail/actions';
import { timeRanges } from '@/presentation/screens/substitution-form/substitution-form';
import { useRepositories } from '@/presentation/session/RepositoriesContext';
import { useSessionService } from '@/presentation/session/SessionContext';
import { theme } from '@/presentation/theme';

import { dayRange } from './leave-format';
import { NoticePanel } from './NoticePanel';
import { joinAll } from './SummaryStep';

const texts = t.leave;

export const OPEN_STATUSES: readonly SubstitutionStatus[] = [
  'PENDING_SUBSTITUTE',
  'WAITING_CONFIRMATION',
  'CONFIRMED',
];

const dayList = (lessons: readonly Substitution[]) =>
  joinAll(
    [...new Set(lessons.map((lesson) => lesson.date))].map((date) =>
      formatCardDay(date).toLowerCase(),
    ),
  );

export function noticeOf(lessons: readonly Substitution[], me: Me): string | null {
  const open = lessons.filter((lesson) => OPEN_STATUSES.includes(lesson.status));
  const requester = lessons[0];
  const told = [
    ...new Set(
      open
        .filter((lesson) => lesson.substituteName && lesson.substituteId !== me.id)
        .map((lesson) => lesson.substituteName!),
    ),
    ...(requester && requester.requesterId !== me.id ? [requester.requesterName] : []),
    ...(open.some((lesson) => lesson.status === 'PENDING_SUBSTITUTE')
      ? [texts.cancelNoticeAdmins]
      : []),
  ];
  if (told.length === 0) return null;
  const line = texts.cancelNotice(joinAll(told), told.length);
  return line.charAt(0).toUpperCase() + line.slice(1);
}

export function LeaveCancelSheet({
  leave,
  lessons,
  me,
  onClose,
  onOpen,
}: {
  leave: Leave;
  lessons: readonly Substitution[];
  me: Me;
  onClose: () => void;
  onOpen: (id: string) => void;
}) {
  const { leaves } = useRepositories();
  const session = useSessionService();
  const showToast = useToast();
  const [reason, setReason] = useState('');
  const [fieldError, setFieldError] = useState<string | null>(null);
  const [error, setError] = useState<string | null>(null);
  const [saving, setSaving] = useState(false);
  const [kept, setKept] = useState<{ line: string; id: string }[] | null>(null);
  const open = lessons.filter((lesson) => OPEN_STATUSES.includes(lesson.status));
  const completed = lessons.filter((lesson) => lesson.status === 'COMPLETED');
  const first = open[0];
  const last = open.at(-1);
  const notice = noticeOf(lessons, me);
  const empty = reason.trim().length === 0;

  async function cancel() {
    if ([...reason.trim()].length > MAX_REASON) {
      setFieldError(t.detail.reasonTooLong);
      return;
    }
    setSaving(true);
    setError(null);
    try {
      const results = await leaves.cancel(leave.id, reason);
      const done = results.filter((result) => result.outcome === 'DONE').length;
      const failed = results.filter((result) => result.outcome === 'FAILED');
      if (done > 0) showToast(texts.cancelled(done));
      if (failed.length === 0) {
        onClose();
        return;
      }
      setKept(
        failed.map((result) => {
          const lesson = lessons.find((item) => item.id === result.substitutionId);
          const line = lesson
            ? `${formatCardDay(lesson.date)} · ${timeRanges(lesson.timeSlots)} · ${lesson.subjectName}: `
            : '';
          return {
            line: `${line}${messageForCode(result.problem?.code)}`,
            id: result.substitutionId ?? '',
          };
        }),
      );
    } catch (caught) {
      if (session.handleApiError(caught)) return;
      if (caught instanceof ApiError && caught.fieldErrors.some((f) => f.code === 'MAX_LENGTH')) {
        setFieldError(t.detail.reasonTooLong);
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
        kept ? (
          <Button testID="leave-cancel-done" label={texts.understood} onPress={onClose} />
        ) : (
          <View style={styles.actions}>
            <Button
              testID="leave-cancel-confirm"
              variant="destructive"
              label={texts.cancelAction}
              loading={saving}
              disabled={empty}
              accessibilityHint={empty ? t.detail.reasonNeeded : undefined}
              onPress={() => void cancel()}
            />
            <Button variant="tertiary" label={texts.back} onPress={onClose} />
          </View>
        )
      }
    >
      {kept ? (
        <NoticePanel
          kind="error"
          testID="leave-cancel-kept"
          title={texts.cancelKeptTitle(kept.length)}
          lines={kept.map((item) => item.line)}
          actions={
            kept[0]?.id
              ? [
                  {
                    label: texts.seeLesson,
                    onPress: () => onOpen(kept[0]!.id),
                    testID: 'leave-cancel-open',
                  },
                ]
              : []
          }
        />
      ) : (
        <>
          {error ? <Banner kind="error" text={error} /> : null}
          <AppText>
            {[
              first && last
                ? texts.cancelOpen(open.length, dayRange(first.date, last.date).toLowerCase())
                : null,
              completed.length > 0 ? texts.cancelDone(completed.length, dayList(completed)) : null,
            ]
              .filter(Boolean)
              .join(' ')}
          </AppText>
          <TextField
            testID="leave-cancel-reason"
            label={texts.cancelReasonLabel}
            value={reason}
            onChangeText={(text) => {
              setReason(text);
              setFieldError(null);
            }}
            multiline
            helper={texts.cancelReasonHelp(open.length)}
            error={fieldError}
          />
          {notice ? (
            <View style={styles.line}>
              <Bell size={18} color={theme.color.text.secondary} />
              <AppText variant="bodySm" tone="secondary" style={styles.flex}>
                {notice}
              </AppText>
            </View>
          ) : null}
        </>
      )}
    </BottomSheet>
  );
}

const styles = StyleSheet.create({
  actions: { gap: theme.space[2] },
  line: { flexDirection: 'row', alignItems: 'flex-start', gap: theme.space[2] },
  flex: { flex: 1 },
});
