import { useQuery } from '@tanstack/react-query';
import { useRouter } from 'expo-router';
import ArrowLeftRight from 'lucide-react-native/icons/arrow-left-right';
import CalendarRange from 'lucide-react-native/icons/calendar-range';
import Check from 'lucide-react-native/icons/check';
import CheckCheck from 'lucide-react-native/icons/check-check';
import CircleCheck from 'lucide-react-native/icons/circle-check';
import HandHelping from 'lucide-react-native/icons/hand-helping';
import ClipboardList from 'lucide-react-native/icons/clipboard-list';
import UserIcon from 'lucide-react-native/icons/user';
import { useEffect, useState, type ReactNode } from 'react';
import { Pressable, ScrollView, StyleSheet, useWindowDimensions, View } from 'react-native';
import { SafeAreaView } from 'react-native-safe-area-context';

import type { SubstitutionStatus } from '@/domain/enums';
import type { CalendarEvent } from '@/domain/models/academic';
import type { Leave, LeaveLessonResult } from '@/domain/models/leave';
import type { Me } from '@/domain/models/me';
import type { Substitution } from '@/domain/models/substitution';
import { allowedActions, canViewJustification } from '@/domain/policies/substitution';
import { todayIn } from '@/domain/time/month-grid';
import {
  AppText,
  Banner,
  Button,
  Dialog,
  OfflineBanner,
  StateScreen,
  StatusBadge,
  SubstitutionCard,
  useToast,
} from '@/presentation/components';
import {
  formatCardDay,
  formatDateTime,
  formatDayMonth,
  formatShortDay,
} from '@/presentation/format/date-time';
import { useLeaveLessons } from '@/presentation/hooks/useLeaveLessons';
import { useLiveList } from '@/presentation/hooks/useLiveList';
import { messageForCode, substitutionTypeLabel, t } from '@/presentation/i18n';
import { commonMessage } from '@/presentation/screens/substitution-detail/actions';
import {
  AcceptDialog,
  DeclineSheet,
  VolunteerSheet,
} from '@/presentation/screens/substitution-detail/answers';
import { SubstituteSheet } from '@/presentation/screens/substitution-detail/SubstituteSheet';
import { RestrictedNote } from '@/presentation/screens/substitution-detail/SubstitutionDetailScreen';
import { timeRanges } from '@/presentation/screens/substitution-form/substitution-form';
import { useRepositories } from '@/presentation/session/RepositoriesContext';
import { useMe, useSessionService } from '@/presentation/session/SessionContext';
import { theme } from '@/presentation/theme';
import { useIsOnline } from '@/services/connectivity';

import { LeaveCancelSheet, OPEN_STATUSES } from './LeaveCancelSheet';
import { leaveSpan, saturdayWeekday } from './leave-format';
import { dropOutcome, peekOutcome } from './leave-result';
import { LeaveJustificationEdit } from './LeaveJustificationEdit';
import { LeaveResultSheet } from './LeaveResultSheet';
import { NoticePanel } from './NoticePanel';
import { joinAll } from './SummaryStep';

const texts = t.leave;

const STATUSES: SubstitutionStatus[] = [
  'COMPLETED',
  'CONFIRMED',
  'WAITING_CONFIRMATION',
  'PENDING_SUBSTITUTE',
  'CANCELLED',
];

export function LeaveDetailScreen({ leaveId }: { leaveId: string }) {
  const me = useMe();
  const router = useRouter();
  const online = useIsOnline();
  const { substitutions, calendarEvents } = useRepositories();
  const { state, retry } = useLeaveLessons(leaveId);
  const calendar = useLiveList(calendarEvents, true);
  const saturdays =
    calendar.state.status === 'ready'
      ? calendar.state.items.filter((event) => event.type === 'SCHOOL_SATURDAY')
      : [];
  const [outcome, setOutcome] = useState(() => peekOutcome(leaveId));
  const [action, setAction] = useState<'cancel' | 'justification' | null>(null);
  const [definingId, setDefiningId] = useState<string | null>(null);
  const [volunteerId, setVolunteerId] = useState<string | null>(null);
  useEffect(() => dropOutcome(leaveId), [leaveId]);

  const lessons = state.status === 'ready' ? state.lessons : [];
  const defining = lessons.find((lesson) => lesson.id === definingId);
  const definingDone = definingId !== null && defining?.status !== 'PENDING_SUBSTITUTE';
  if (definingDone && state.status === 'ready') setDefiningId(null);
  const readable = me ? lessons.filter((lesson) => canViewJustification(me, lesson)) : [];
  const reader =
    readable.find((lesson) => lesson.status !== 'COMPLETED' && lesson.status !== 'CANCELLED') ??
    readable[0];
  const justification = useQuery({
    queryKey: ['justification', reader?.id, reader?.version],
    queryFn: () => substitutions.justification(reader!.id),
    enabled: reader !== undefined,
    retry: false,
  });

  const open = (id: string) => router.push({ pathname: '/substitutions/[id]', params: { id } });
  const sheet = (
    <LeaveResultSheet
      outcome={outcome}
      onClose={() => setOutcome(null)}
      onOpen={(id) => {
        setOutcome(null);
        open(id);
      }}
    />
  );

  if (state.status === 'error') {
    return (
      <>
        <StateScreen
          kind="error"
          title={texts.loadErrorTitle}
          description={texts.loadErrorText}
          actionLabel={texts.retry}
          onAction={retry}
        />
        {sheet}
      </>
    );
  }
  if (state.status === 'loading' || !me) {
    return (
      <View style={styles.content} accessible accessibilityLabel={texts.loadingDetail}>
        <View style={[styles.bone, styles.boneTitle]} />
        <View style={[styles.bone, styles.boneMeta]} />
        {[0, 1, 2].map((index) => (
          <View key={index} style={styles.boneCard} />
        ))}
      </View>
    );
  }
  const first = lessons[0];
  if (!first?.leave) {
    return (
      <StateScreen kind="empty" title={texts.notFoundTitle} description={texts.notFoundText} />
    );
  }

  const leave = first.leave;
  const isRequester = first.requesterId === me.id;
  const declaredBy =
    first.createdById === me.id
      ? t.detail.declaredByYou
      : first.createdById === first.requesterId
        ? t.detail.declaredBy(first.requesterName)
        : t.detail.declaredOnBehalf(first.createdByName);
  const openLessons = lessons.filter((lesson) => OPEN_STATUSES.includes(lesson.status));
  const justificationSection = (
    <View style={styles.surface}>
      <AppText variant="overline" tone="secondary" accessibilityRole="header">
        {t.detail.justificationSection}
      </AppText>
      {!reader ? (
        <RestrictedNote />
      ) : justification.data ? (
        <AppText>{justification.data}</AppText>
      ) : justification.isError ? (
        <AppText variant="bodySm" tone="secondary">
          {t.detail.justificationError}
        </AppText>
      ) : null}
      {isRequester && openLessons.length > 0 && justification.isSuccess ? (
        <View style={styles.meta}>
          <Pressable
            testID="leave-edit-justification"
            accessibilityRole="button"
            accessibilityState={{ disabled: !online }}
            accessibilityHint={online ? undefined : t.offline.writeDisabled}
            disabled={!online}
            hitSlop={12}
            onPress={() => setAction('justification')}
          >
            <AppText variant="labelMd" tone="link" style={styles.link}>
              {texts.editJustification}
            </AppText>
          </Pressable>
          <AppText variant="caption" tone="secondary">
            {texts.editJustificationNote}
          </AppText>
        </View>
      ) : null}
    </View>
  );

  const mine = lessons.filter((lesson) => lesson.substituteId === me.id);
  if (!isRequester && mine.length > 0) {
    return (
      <>
        <SubstituteView
          me={me}
          leave={leave}
          others={lessons.length - mine.length}
          mine={mine}
          online={online}
          saturdays={saturdays}
          justification={justificationSection}
          declaration={<DeclarationSection text={declaredBy} />}
          onOpen={open}
        />
        {sheet}
      </>
    );
  }

  const swaps = lessons.filter((lesson) => lesson.type === 'CLASS_SWAP').length;
  const activity = lessons.length - swaps;
  const days = new Set(lessons.map((lesson) => lesson.date)).size;
  const counts = STATUSES.map((status) => ({
    status,
    count: lessons.filter((lesson) => lesson.status === status).length,
  })).filter((entry) => entry.count > 0);
  const pending = lessons.filter((lesson) => lesson.status === 'PENDING_SUBSTITUTE');
  const owns = isRequester || me.role === 'ADMIN';
  const now = new Date();
  const volunteerable = new Set(
    lessons
      .filter((lesson) => allowedActions(me, lesson, todayIn(now), now).has('VOLUNTEER'))
      .map((lesson) => lesson.id),
  );
  const volunteering = lessons.find((lesson) => lesson.id === volunteerId);
  const created = lessons.reduce<Date | null>(
    (min, lesson) =>
      lesson.createdAt && (!min || lesson.createdAt < min) ? lesson.createdAt : min,
    null,
  );
  const updated = lessons.reduce<Date | null>(
    (max, lesson) =>
      lesson.updatedAt && (!max || lesson.updatedAt > max) ? lesson.updatedAt : max,
    null,
  );

  return (
    <SafeAreaView style={styles.safeArea} edges={['bottom']}>
      {online ? null : <OfflineBanner />}
      <ScrollView contentContainerStyle={styles.content}>
        <AppText variant="titleLg" accessibilityRole="header">
          {texts.detailTitle(leaveSpan(leave.startDate, leave.endDate))}
        </AppText>
        <View style={styles.meta}>
          <View style={styles.line}>
            <UserIcon size={18} color={theme.color.text.secondary} />
            <AppText variant="bodySm" tone="secondary" style={styles.flex}>
              {texts.requesterLine(first.requesterName, isRequester, lessons.length, days)}
            </AppText>
          </View>
          <View style={styles.line}>
            <ClipboardList size={18} color={theme.color.text.secondary} />
            <AppText variant="bodySm" tone="secondary" style={styles.flex}>
              {texts.modesLine(activity, swaps)}
            </AppText>
          </View>
        </View>

        <View style={styles.surface} testID="leave-status">
          <AppText variant="overline" tone="secondary" accessibilityRole="header">
            {texts.statusSection}
          </AppText>
          <View
            style={styles.bar}
            accessible={false}
            importantForAccessibility="no-hide-descendants"
          >
            {counts.map((entry) => (
              <View
                key={entry.status}
                style={[
                  styles.segment,
                  {
                    flex: entry.count,
                    backgroundColor: theme.color.status[statusTone[entry.status]].fg,
                  },
                ]}
              />
            ))}
          </View>
          {counts.map((entry) => (
            <View key={entry.status} style={styles.countRow}>
              <StatusBadge status={entry.status} size="md" />
              <AppText variant="bodyStrong">{texts.lessons(entry.count)}</AppText>
            </View>
          ))}
        </View>

        {pending.length > 0 && owns ? (
          <Banner
            kind="info"
            text={texts.pendingBanner(pending.length)}
            action={
              online
                ? {
                    label: texts.defineSubstitute,
                    onPress: () =>
                      pending[0]!.type === 'CLASS_SWAP'
                        ? open(pending[0]!.id)
                        : setDefiningId(pending[0]!.id),
                  }
                : null
            }
          />
        ) : null}

        {volunteerable.size > 0 ? <Banner kind="info" text={texts.volunteerBanner} /> : null}

        <AppText variant="overline" tone="secondary" accessibilityRole="header">
          {texts.lessonsHeader}
        </AppText>
        {groupByDay(lessons).map((section) => (
          <View key={section.date} style={styles.day}>
            <DayHeading date={section.date} saturdays={saturdays} />
            {section.lessons.map((lesson) => (
              <View key={lesson.id} style={styles.volunteerLesson}>
                <SubstitutionCard
                  substitution={lesson}
                  awaitingYou={
                    lesson.substituteId === me.id && lesson.status === 'WAITING_CONFIRMATION'
                  }
                  onPress={() => open(lesson.id)}
                />
                {volunteerable.has(lesson.id) ? (
                  <Button
                    testID={`volunteer-open-${lesson.id}`}
                    label={t.detail.volunteer}
                    icon={
                      <HandHelping size={theme.size.icon.md} color={theme.color.text.onPrimary} />
                    }
                    disabled={!online}
                    accessibilityHint={online ? undefined : t.offline.writeDisabled}
                    onPress={() => setVolunteerId(lesson.id)}
                  />
                ) : null}
              </View>
            ))}
          </View>
        ))}

        {justificationSection}
        <DeclarationSection
          text={activity > 0 ? texts.declarationCount(declaredBy, activity) : declaredBy}
        />

        <View style={styles.surface}>
          <AppText variant="overline" tone="secondary" accessibilityRole="header">
            {t.detail.recordSection}
          </AppText>
          {created ? (
            <View style={styles.record}>
              <AppText variant="caption" tone="secondary">
                {t.detail.createdAt}
              </AppText>
              <AppText>{formatDateTime(created)}</AppText>
            </View>
          ) : null}
          {updated ? (
            <View style={styles.record}>
              <AppText variant="caption" tone="secondary">
                {t.detail.updatedAt}
              </AppText>
              <AppText>{formatDateTime(updated)}</AppText>
            </View>
          ) : null}
        </View>

        {owns && openLessons.length > 0 ? (
          <Button
            testID="leave-cancel"
            variant="destructiveText"
            label={texts.cancelAction}
            disabled={!online}
            accessibilityHint={online ? undefined : t.offline.writeDisabled}
            onPress={() => setAction('cancel')}
          />
        ) : null}
      </ScrollView>
      {sheet}
      {action === 'cancel' ? (
        <LeaveCancelSheet
          leave={leave}
          lessons={lessons}
          me={me}
          onClose={() => setAction(null)}
          onOpen={(id) => {
            setAction(null);
            open(id);
          }}
        />
      ) : null}
      {action === 'justification' ? (
        <LeaveJustificationEdit
          leave={leave}
          current={justification.data ?? ''}
          activity={openLessons.filter((lesson) => lesson.type !== 'CLASS_SWAP').length}
          onClose={() => setAction(null)}
        />
      ) : null}
      {defining && !definingDone ? (
        <SubstituteSheet substitution={defining} me={me} onClose={() => setDefiningId(null)} />
      ) : null}
      {volunteering ? (
        <VolunteerSheet substitution={volunteering} onClose={() => setVolunteerId(null)} />
      ) : null}
    </SafeAreaView>
  );
}

const text = (value: unknown) => (typeof value === 'string' ? value : '');

function acceptProblem(result: LeaveLessonResult): { reason: string; openId: string | null } {
  const conflict = result.problem?.validation.conflicts[0];
  const when = conflict
    ? t.newSubstitution.when(
        formatShortDay(text(conflict.date)),
        text(conflict.start_time),
        text(conflict.end_time),
      )
    : '';
  const reason =
    conflict?.code === 'SUBSTITUTE_SCHEDULE_CONFLICT'
      ? t.newSubstitution.requesterBusySelf(when)
      : conflict?.code === 'SUBSTITUTE_REGULAR_CLASS_CONFLICT'
        ? texts.acceptHasClass(text(conflict.subject_name), text(conflict.class_name), when)
        : result.problem?.code === 'VERSION_MISMATCH'
          ? texts.acceptChanged
          : result.problem?.code === 'SCHEDULE_CONFLICT'
            ? t.detail.acceptConflictSelf
            : messageForCode(result.problem?.code);
  return { reason, openId: text(conflict?.conflicting_substitution_id) || null };
}

function SubstituteView({
  me,
  leave,
  mine,
  online,
  others,
  saturdays,
  justification,
  declaration,
  onOpen,
}: {
  me: Me;
  leave: Leave;
  mine: readonly Substitution[];
  online: boolean;
  others: number;
  saturdays: readonly CalendarEvent[];
  justification: ReactNode;
  declaration: ReactNode;
  onOpen: (id: string) => void;
}) {
  const { leaves } = useRepositories();
  const session = useSessionService();
  const showToast = useToast();
  const [answer, setAnswer] = useState<{
    kind: 'accept' | 'decline';
    lesson: Substitution;
  } | null>(null);
  const [batch, setBatch] = useState<readonly Substitution[] | null>(null);
  const [saving, setSaving] = useState(false);
  const [error, setError] = useState<string | null>(null);
  const [failed, setFailed] = useState<Record<string, ReturnType<typeof acceptProblem>>>({});
  const requester = mine[0]!.requesterName;
  const listHeight = useWindowDimensions().height * 0.4;
  const answerOne = (kind: 'accept' | 'decline', lesson: Substitution) => {
    setFailed((current) => {
      const next = { ...current };
      delete next[lesson.id];
      return next;
    });
    setAnswer({ kind, lesson });
  };
  const awaiting = mine.filter((lesson) => lesson.status === 'WAITING_CONFIRMATION');
  const dayList = joinAll(
    [...new Set(mine.map((lesson) => lesson.date))].map((date) =>
      formatCardDay(date).toLowerCase(),
    ),
  );

  async function acceptAll() {
    if (!batch) return;
    setSaving(true);
    setError(null);
    try {
      const results = await leaves.accept(
        leave.id,
        batch.map((lesson) => ({ substitutionId: lesson.id, version: lesson.version })),
      );
      const next: typeof failed = {};
      results.forEach((result, index) => {
        const lesson = batch[index];
        if (lesson && result.outcome === 'FAILED') next[lesson.id] = acceptProblem(result);
      });
      setFailed(next);
      setBatch(null);
      const done = results.filter((result) => result.outcome === 'DONE').length;
      if (done > 0) showToast(texts.acceptedAll(done, requester));
    } catch (caught) {
      if (session.handleApiError(caught)) return;
      setError(commonMessage(caught));
    } finally {
      setSaving(false);
    }
  }

  return (
    <SafeAreaView style={styles.safeArea} edges={['bottom']}>
      {online ? null : <OfflineBanner />}
      <ScrollView contentContainerStyle={styles.content}>
        <AppText variant="titleLg" accessibilityRole="header">
          {texts.askedTitle(requester, mine.length)}
        </AppText>
        <View style={styles.line}>
          <CalendarRange size={18} color={theme.color.text.secondary} />
          <AppText variant="bodySm" tone="secondary" style={styles.flex}>
            {texts.askedLine(leaveSpan(leave.startDate, leave.endDate), dayList)}
          </AppText>
        </View>
        {awaiting.length > 0 ? (
          <Banner kind="action" text={texts.askedBanner(requester, awaiting.length)} />
        ) : null}

        {groupByDay(mine).map((section) => (
          <View key={section.date} style={styles.day}>
            <DayHeading date={section.date} saturdays={saturdays} />
            {section.lessons.map((lesson) => {
              const waiting = lesson.status === 'WAITING_CONFIRMATION';
              const problem = waiting ? failed[lesson.id] : undefined;
              return (
                <View
                  key={lesson.id}
                  testID={`leave-mine-${lesson.id}`}
                  style={[styles.surface, problem ? styles.failed : null]}
                >
                  <View style={styles.meta}>
                    <AppText variant="bodyStrong">
                      {`${formatCardDay(lesson.date)} · ${timeRanges(lesson.timeSlots)}`}
                    </AppText>
                    <AppText variant="bodySm" tone="secondary">
                      {`${lesson.subjectName} · ${lesson.className}`}
                    </AppText>
                  </View>
                  <View style={styles.line}>
                    {lesson.type === 'CLASS_SWAP' ? (
                      <ArrowLeftRight size={18} color={theme.color.text.secondary} />
                    ) : (
                      <ClipboardList size={18} color={theme.color.text.secondary} />
                    )}
                    <AppText variant="bodySm" tone="secondary" style={styles.flex}>
                      {texts.modeLine(substitutionTypeLabel[lesson.type], lesson.timeSlots.length)}
                    </AppText>
                  </View>
                  <View style={styles.badge}>
                    <StatusBadge status={lesson.status} size="md" />
                  </View>
                  {problem ? (
                    <NoticePanel
                      kind="error"
                      testID="leave-mine-failed"
                      title={texts.acceptFailedTitle}
                      lines={[problem.reason]}
                      actions={
                        problem.openId
                          ? [
                              {
                                label: texts.seeOther,
                                onPress: () => onOpen(problem.openId!),
                                testID: 'leave-mine-other',
                              },
                            ]
                          : []
                      }
                    />
                  ) : null}
                  {waiting ? (
                    <View style={styles.answers}>
                      <View style={styles.flex}>
                        <Button
                          testID={`leave-decline-${lesson.id}`}
                          variant="secondary"
                          label={t.detail.decline}
                          disabled={!online}
                          accessibilityHint={online ? undefined : t.offline.writeDisabled}
                          onPress={() =>
                            lesson.dependents.length > 0
                              ? onOpen(lesson.id)
                              : answerOne('decline', lesson)
                          }
                        />
                      </View>
                      <View style={styles.flex}>
                        <Button
                          testID={`leave-accept-${lesson.id}`}
                          variant="secondary"
                          label={t.detail.accept}
                          disabled={!online}
                          accessibilityHint={online ? undefined : t.offline.writeDisabled}
                          icon={
                            <Check size={theme.size.icon.md} color={theme.color.action.primary} />
                          }
                          onPress={() => answerOne('accept', lesson)}
                        />
                      </View>
                    </View>
                  ) : null}
                </View>
              );
            })}
          </View>
        ))}

        {justification}
        {declaration}
        {others > 0 ? (
          <AppText variant="bodySm" tone="tertiary">
            {texts.othersLine(others)}
          </AppText>
        ) : null}
      </ScrollView>
      {awaiting.length >= 2 ? (
        <View style={styles.footer}>
          <Button
            testID="leave-accept-all"
            label={texts.acceptAll(awaiting.length)}
            disabled={!online}
            accessibilityHint={online ? undefined : t.offline.writeDisabled}
            icon={<CheckCheck size={theme.size.icon.md} color={theme.color.text.onPrimary} />}
            onPress={() => {
              setError(null);
              setBatch(awaiting);
            }}
          />
        </View>
      ) : null}

      {batch ? (
        <Dialog
          visible
          title={texts.acceptAllTitle(batch.length)}
          text={texts.acceptAllIntro(requester)}
          confirmLabel={texts.acceptAllConfirm}
          confirmLoading={saving}
          cancelLabel={t.detail.back}
          onConfirm={() => void acceptAll()}
          onCancel={() => setBatch(null)}
        >
          <ScrollView
            testID="leave-accept-list"
            style={{ maxHeight: listHeight }}
            contentContainerStyle={styles.list}
          >
            {batch.map((lesson) => (
              <View key={lesson.id} style={styles.line}>
                <Check size={18} color={theme.color.action.primary} />
                <AppText variant="bodySm" style={styles.flex}>
                  {`${formatCardDay(lesson.date)} · ${timeRanges(lesson.timeSlots)} · ${lesson.subjectName} · ${lesson.className}`}
                </AppText>
              </View>
            ))}
          </ScrollView>
          <AppText variant="bodySm" tone="secondary">
            {texts.acceptAllNote}
          </AppText>
          {error ? <Banner kind="error" text={error} /> : null}
        </Dialog>
      ) : null}
      {answer?.kind === 'accept' ? (
        <AcceptDialog
          substitution={answer.lesson}
          forName={null}
          meId={me.id}
          onClose={() => setAnswer(null)}
        />
      ) : null}
      {answer?.kind === 'decline' ? (
        <DeclineSheet
          substitution={answer.lesson}
          forName={null}
          onClose={() => setAnswer(null)}
          onBlocked={() => {
            setAnswer(null);
            onOpen(answer.lesson.id);
          }}
        />
      ) : null}
    </SafeAreaView>
  );
}

function DeclarationSection({ text: line }: { text: string }) {
  return (
    <View style={styles.surface}>
      <AppText variant="overline" tone="secondary" accessibilityRole="header">
        {t.detail.declarationSection}
      </AppText>
      <View style={styles.line}>
        <CircleCheck size={18} color={theme.color.feedback.success.fg} />
        <AppText variant="bodySm" style={styles.flex}>
          {line}
        </AppText>
      </View>
    </View>
  );
}

function DayHeading({ date, saturdays }: { date: string; saturdays: readonly CalendarEvent[] }) {
  const saturday = saturdays.find((event) => event.startDate === date);
  return (
    <View style={styles.dayHeader} accessibilityRole="header">
      <AppText variant="overline" tone="secondary">
        {t.week.dayHeader(
          t.week.weekdayNames[new Date(`${date}T12:00:00Z`).getUTCDay()]!,
          formatDayMonth(date),
        )}
      </AppText>
      {saturday ? (
        <AppText variant="caption" style={styles.warningText}>
          {`· ${texts.saturdayDay(saturdayWeekday(saturday))}`}
        </AppText>
      ) : null}
    </View>
  );
}

const statusTone: Record<SubstitutionStatus, keyof typeof theme.color.status> = {
  PENDING_SUBSTITUTE: 'pending',
  WAITING_CONFIRMATION: 'waiting',
  CONFIRMED: 'confirmed',
  COMPLETED: 'completed',
  CANCELLED: 'cancelled',
};

function groupByDay(lessons: readonly Substitution[]) {
  const days: { date: string; lessons: Substitution[] }[] = [];
  for (const lesson of lessons) {
    const day = days.at(-1);
    if (day?.date === lesson.date) day.lessons.push(lesson);
    else days.push({ date: lesson.date, lessons: [lesson] });
  }
  return days;
}

const styles = StyleSheet.create({
  safeArea: { flex: 1, backgroundColor: theme.color.bg.canvas },
  content: { padding: theme.space[4], paddingBottom: theme.space[6], gap: theme.space[4] },
  flex: { flex: 1 },
  meta: { gap: theme.space[1] },
  line: { flexDirection: 'row', alignItems: 'flex-start', gap: theme.space[2] },
  surface: {
    gap: theme.space[3],
    padding: theme.space[4],
    borderRadius: theme.radius.lg,
    borderWidth: 1,
    borderColor: theme.color.border.subtle,
    backgroundColor: theme.color.bg.surface,
  },
  failed: { borderWidth: 2, borderColor: theme.color.feedback.error.fg },
  badge: { flexDirection: 'row' },
  answers: { flexDirection: 'row', gap: theme.space[3] },
  list: { gap: theme.space[2] },
  link: { textDecorationLine: 'underline' },
  footer: {
    paddingVertical: theme.space[3],
    paddingHorizontal: theme.space[4],
    backgroundColor: theme.color.bg.surface,
    borderTopWidth: 1,
    borderTopColor: theme.color.border.subtle,
  },
  bar: {
    flexDirection: 'row',
    gap: 2,
    height: 8,
    borderRadius: theme.radius.pill,
    overflow: 'hidden',
  },
  segment: { height: 8 },
  countRow: { flexDirection: 'row', alignItems: 'center', justifyContent: 'space-between' },
  day: { gap: theme.space[2] },
  volunteerLesson: { gap: theme.space[2] },
  dayHeader: { flexDirection: 'row', alignItems: 'center', flexWrap: 'wrap', gap: theme.space[1] },
  warningText: { color: theme.color.feedback.warning.fg },
  record: { gap: 2 },
  bone: { backgroundColor: theme.color.bg.surfacePressed, borderRadius: theme.radius.sm },
  boneTitle: { width: '70%', height: 22 },
  boneMeta: { width: '50%', height: 14 },
  boneCard: {
    height: 88,
    borderRadius: theme.radius.lg,
    backgroundColor: theme.color.bg.surfacePressed,
  },
});
