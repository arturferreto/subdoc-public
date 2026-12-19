import { useQuery, useQueryClient } from '@tanstack/react-query';
import { Stack, useNavigation, useRouter } from 'expo-router';
import { CommonActions, StackActions, usePreventRemove } from 'expo-router/react-navigation';
import ChevronLeft from 'lucide-react-native/icons/chevron-left';
import { useEffect, useRef, useState, type ReactNode } from 'react';
import { Pressable, StyleSheet, View } from 'react-native';
import { KeyboardAwareScrollView, KeyboardStickyView } from 'react-native-keyboard-controller';
import { SafeAreaView } from 'react-native-safe-area-context';

import { newIdempotencyKey } from '@/data/api/concurrency';
import { NetworkError } from '@/domain/errors';
import type { LeaveLesson, LessonDecision, NewLeave } from '@/domain/models/leave';
import type { Me } from '@/domain/models/me';
import {
  fillLater,
  leaveRangeProblem,
  lessonKey,
  missingDecisions,
  summarizeLeave,
  type LessonDecisions,
} from '@/domain/policies/leave';
import { todayIn } from '@/domain/time/month-grid';
import { justificationLength, validateJustification } from '@/domain/validation/justification';
import {
  AppText,
  Banner,
  Button,
  Dialog,
  OfflineBanner,
  TextField,
  useToast,
} from '@/presentation/components';
import { formatCardDay } from '@/presentation/format/date-time';
import { byText } from '@/presentation/format/text-search';
import { useLiveList } from '@/presentation/hooks/useLiveList';
import { useStickyFooter } from '@/presentation/hooks/useStickyFooter';
import { t } from '@/presentation/i18n';
import { FormHeader } from '@/presentation/screens/substitution-form/FormHeader';
import { labelOf } from '@/presentation/screens/substitution-form/LessonFields';
import { ProblemSheet, Stepper } from '@/presentation/screens/substitution-form/parts';
import {
  saveProblem,
  type SaveProblem,
} from '@/presentation/screens/substitution-form/substitution-form';
import { useRepositories } from '@/presentation/session/RepositoriesContext';
import { useMe, useSessionService } from '@/presentation/session/SessionContext';
import { theme } from '@/presentation/theme';
import { useIsOnline } from '@/services/connectivity';

import { leaveOutcome, keepOutcome, needsSheet, type LeaveOutcome } from './leave-result';
import { LeaveResultSheet } from './LeaveResultSheet';
import { LessonEditor, type SwapView } from './LessonEditor';
import { PeriodStep } from './PeriodStep';
import { ReviewStep } from './ReviewStep';
import { SummaryStep } from './SummaryStep';

const texts = t.leave;

type Step = 1 | 2 | 3 | 4;

interface Draft {
  requesterId: string | null;
  from: string | null;
  to: string | null;
  justification: string;
  declared: boolean;
  decisions: LessonDecisions;
}

const EMPTY: Draft = {
  requesterId: null,
  from: null,
  to: null,
  justification: '',
  declared: false,
  decisions: {},
};

export const LEAVE_DETAIL_ROUTE = 'leaves/[id]';

export function LeaveWizardScreen() {
  const me = useMe();
  return me ? <LeaveWizard me={me} /> : null;
}

function LeaveWizard({ me }: { me: Me }) {
  const router = useRouter();
  const navigation = useNavigation();
  const showToast = useToast();
  const session = useSessionService();
  const online = useIsOnline();
  const queryClient = useQueryClient();
  const { leaves, teacherDirectory, calendarEvents } = useRepositories();
  const isAdmin = me.role === 'ADMIN';
  const today = todayIn();

  const [draft, setDraft] = useState<Draft>(EMPTY);
  const [step, setStep] = useState<Step>(1);
  const [editing, setEditing] = useState<string | null>(null);
  const [swapView, setSwapView] = useState<SwapView>('teacher');
  const [dialog, setDialog] = useState<'declaration' | 'discard' | null>(null);
  const [problem, setProblem] = useState<SaveProblem | null>(null);
  const [justificationError, setJustificationError] = useState<string | null>(null);
  const [saving, setSaving] = useState(false);
  const [noneCreated, setNoneCreated] = useState<LeaveOutcome | null>(null);
  const [created, setCreated] = useState<{ id: string; toast: string | null } | null>(null);
  const [leaving, setLeaving] = useState(false);
  const pendingLeave = useRef<Parameters<typeof navigation.dispatch>[0] | null>(null);
  const attempt = useRef({ body: '', key: '' });

  const requesterId = isAdmin ? draft.requesterId : me.id;
  const directory = useLiveList(teacherDirectory, isAdmin);
  const people = directory.state.status === 'ready' ? directory.state.items : [];
  const requesterName =
    requesterId === me.id ? me.name : (people.find((p) => p.id === requesterId)?.name ?? '');
  const otherName = requesterId && requesterId !== me.id ? requesterName : null;
  const calendar = useLiveList(calendarEvents, true);
  const events = calendar.state.status === 'ready' ? calendar.state.items : [];

  const range = draft.from && draft.to ? leaveRangeProblem(draft.from, draft.to, today) : null;
  const rangeError =
    range === 'tooLong' ? texts.tooLong : range === 'order' ? texts.beforeStart : null;
  const readable = Boolean(requesterId && draft.from && draft.to && !range);
  const period = useQuery({
    queryKey: ['leave-period', requesterId, draft.from, draft.to],
    queryFn: () => leaves.period(requesterId!, draft.from!, draft.to!),
    enabled: readable,
    retry: 1,
  });
  const periodFailure = period.error;
  useEffect(() => {
    if (periodFailure) session.handleApiError(periodFailure);
  }, [periodFailure, session]);
  const summary =
    period.data && draft.from && draft.to
      ? summarizeLeave(period.data.lessons, events, draft.from, draft.to)
      : null;
  const lessons = summary?.lessons ?? [];
  const missing = missingDecisions(lessons, draft.decisions);
  const editingLesson = editing
    ? (lessons.find((lesson) => lessonKey(lesson) === editing) ?? null)
    : null;

  function editorBack() {
    if (swapView === 'teacher') setEditing(null);
    else setSwapView(swapView === 'summary' ? 'lesson' : 'teacher');
  }

  const dirty = (draft !== EMPTY || step > 1) && !created && !leaving;
  usePreventRemove(dirty, ({ data }) => {
    if (editingLesson) {
      editorBack();
      return;
    }
    if (step > 1) {
      setStep((step - 1) as Step);
      return;
    }
    pendingLeave.current = data.action;
    setDialog('discard');
  });

  useEffect(() => {
    if (!created) return;
    navigation.dispatch(StackActions.replace(LEAVE_DETAIL_ROUTE, { id: created.id }));
    if (created.toast) showToast(created.toast);
  }, [created, navigation, showToast]);

  useEffect(() => {
    if (!leaving) return;
    navigation.dispatch(pendingLeave.current ?? CommonActions.goBack());
  }, [leaving, navigation]);

  function change(patch: Partial<Draft>) {
    setDraft((current) => ({ ...current, ...patch }));
  }

  function close() {
    if (!dirty) {
      navigation.dispatch(CommonActions.goBack());
      return;
    }
    pendingLeave.current = null;
    setDialog('discard');
  }

  function toJustification() {
    const invalid = validateJustification(draft.justification);
    if (invalid) {
      setJustificationError(
        invalid === 'required'
          ? t.newSubstitution.justificationRequired
          : t.newSubstitution.justificationTooLong,
      );
      return;
    }
    if (draft.declared) setStep(3);
    else setDialog('declaration');
  }

  function use(lesson: LeaveLesson, decision: LessonDecision) {
    change({ decisions: { ...draft.decisions, [lessonKey(lesson)]: decision } });
    setEditing(null);
  }

  async function submit() {
    if (!draft.from || !draft.to || !requesterId) return;
    const sent = lessons;
    const input: NewLeave = {
      requesterId: requesterId !== me.id ? requesterId : null,
      startDate: draft.from,
      endDate: draft.to,
      justification: draft.justification,
      lessons: sent.map((lesson) => {
        const decision = draft.decisions[lessonKey(lesson)];
        return {
          offeringId: lesson.offeringId,
          date: lesson.date,
          timeSlotIds: lesson.timeSlots.map((slot) => slot.id).sort(),
          substituteId: decision?.kind === 'substitute' ? decision.id : null,
          classSwap: decision?.kind === 'swap' ? decision.choice : null,
        };
      }),
    };
    const body = JSON.stringify(input);
    if (attempt.current.body !== body) attempt.current = { body, key: newIdempotencyKey() };
    setSaving(true);
    try {
      const result = await leaves.create(input, attempt.current.key);
      const outcome = leaveOutcome(sent, draft.decisions, result.results, otherName);
      if (!result.leave) {
        setNoneCreated(outcome);
        return;
      }
      for (const key of ['history', 'dashboard', 'dashboard-pending']) {
        void queryClient.invalidateQueries({ queryKey: [key] });
      }
      if (needsSheet(outcome)) keepOutcome(result.leave.id, outcome);
      setCreated({
        id: result.leave.id,
        toast: needsSheet(outcome) ? null : texts.created(outcome.done, outcome.people),
      });
    } catch (error) {
      if (session.handleApiError(error)) return;
      const found = saveProblem(error, otherName, draft.from);
      if (found.field) setJustificationError(found.field);
      setProblem(error instanceof NetworkError ? { ...found, hint: texts.networkHint } : found);
    } finally {
      setSaving(false);
    }
  }

  const teacherOptions = people
    .filter((person) => person.isActive && person.hasSchedule)
    .sort(byText((person) => person.name))
    .map((person) => ({ value: person.id, label: person.name, description: person.email }));

  const footer = useStickyFooter();
  const note = (text: string) => (
    <AppText variant="bodySm" tone="secondary" style={styles.note}>
      {text}
    </AppText>
  );
  const back = (
    <View style={styles.flex}>
      <Button variant="secondary" label={texts.back} onPress={() => setStep((step - 1) as Step)} />
    </View>
  );
  const next = (enabled: boolean, onPress: () => void, label: string = texts.continue) => (
    <View style={styles.flex}>
      <Button testID="leave-continue" label={label} disabled={!enabled} onPress={onPress} />
    </View>
  );

  let content: ReactNode;
  let actions: ReactNode = null;
  if (step === 1) {
    content = (
      <PeriodStep
        meName={me.name}
        teacher={
          isAdmin
            ? {
                value: draft.requesterId,
                valueLabel: labelOf(teacherOptions, draft.requesterId),
                options: teacherOptions,
                onChange: (id) => setDraft({ ...EMPTY, requesterId: id }),
              }
            : null
        }
        otherName={otherName}
        from={draft.from}
        to={draft.to}
        onFrom={(from) => change({ from })}
        onTo={(to) => change({ to })}
        rangeError={rangeError}
        today={today}
        events={events}
        period={readable ? period : null}
        summary={summary}
        onOpenSubstitution={(id) =>
          router.push({ pathname: '/substitutions/[id]', params: { id } })
        }
      />
    );
    actions = next(lessons.length > 0 && !period.isFetching, () => setStep(2));
  } else if (step === 2) {
    content = (
      <>
        <AppText variant="titleMd" accessibilityRole="header">
          {otherName ? texts.justificationTitleOther(otherName) : texts.justificationTitleSelf}
        </AppText>
        <TextField
          testID="leave-justification"
          label={otherName ? texts.justificationLabelOther(otherName) : texts.justificationLabel}
          value={draft.justification}
          onChangeText={(justification) => {
            change({ justification });
            setJustificationError(null);
          }}
          multiline
          counter={t.newSubstitution.counter(justificationLength(draft.justification))}
          helper={otherName ? texts.justificationHelpOther(otherName) : texts.justificationHelp}
          error={justificationError}
        />
      </>
    );
    actions = (
      <>
        {back}
        {next(true, toJustification)}
      </>
    );
  } else if (step === 3 && summary) {
    content = (
      <ReviewStep
        lessons={summary.lessons}
        outside={summary.outside}
        skipped={summary.skipped}
        saturdays={summary.saturdays}
        decisions={draft.decisions}
        missing={missing}
        onEdit={(lesson) => {
          setSwapView('teacher');
          setEditing(lessonKey(lesson));
        }}
        onLaterAll={() => change({ decisions: fillLater(lessons, draft.decisions) })}
        onOpenSubstitution={(id) =>
          router.push({ pathname: '/substitutions/[id]', params: { id } })
        }
      />
    );
    actions = (
      <View style={styles.column}>
        {note(missing > 0 ? texts.missing(missing) : texts.allDecided(lessons.length))}
        <View style={styles.row}>
          {back}
          {next(missing === 0, () => setStep(4))}
        </View>
      </View>
    );
  } else if (step === 4 && summary && draft.from && draft.to) {
    content = (
      <SummaryStep
        from={draft.from}
        to={draft.to}
        summary={summary}
        justification={draft.justification}
        decisions={draft.decisions}
        onChange={setStep}
      />
    );
    actions = (
      <View style={styles.column}>
        {note(texts.registerCount(lessons.length))}
        <View style={styles.row}>
          {back}
          <View style={styles.flex}>
            <Button
              testID="leave-submit"
              label={texts.register}
              loading={saving}
              disabled={!online}
              accessibilityHint={online ? undefined : t.offline.writeDisabled}
              onPress={() => void submit()}
            />
          </View>
        </View>
      </View>
    );
  }

  if (editingLesson && requesterId && draft.from && draft.to) {
    return (
      <SafeAreaView style={styles.safeArea} edges={['bottom']}>
        <EditorHeader
          title={texts.lessonTitle(formatCardDay(editingLesson.date).toLowerCase())}
          onBack={editorBack}
        />
        <LessonEditor
          key={editing}
          lesson={editingLesson}
          requesterId={requesterId}
          requesterName={requesterName}
          otherName={otherName}
          meId={me.id}
          from={draft.from}
          to={draft.to}
          decision={draft.decisions[editing!] ?? null}
          online={online}
          view={swapView}
          onView={setSwapView}
          onUse={(decision) => use(editingLesson, decision)}
          banner={online ? null : <OfflineBanner />}
        />
      </SafeAreaView>
    );
  }

  return (
    <SafeAreaView style={styles.safeArea} edges={['bottom']}>
      <Stack.Screen options={{ title: texts.title }} />
      <FormHeader testID="leave-close" onClose={close} step={t.newSubstitution.stepOf(step)} />
      {online ? null : <OfflineBanner />}
      <KeyboardAwareScrollView
        bottomOffset={footer.bottomOffset}
        contentContainerStyle={styles.content}
        keyboardShouldPersistTaps="handled"
      >
        <Stepper step={step} />
        {content}
      </KeyboardAwareScrollView>
      <KeyboardStickyView style={styles.footer} offset={footer.offset} onLayout={footer.onLayout}>
        {actions}
      </KeyboardStickyView>

      <Dialog
        visible={dialog === 'declaration'}
        title={t.newSubstitution.declarationTitle}
        intro={
          otherName ? (
            <Banner kind="info" text={t.newSubstitution.declarationOnBehalf(otherName)} />
          ) : null
        }
        text={t.newSubstitution.declarationText}
        confirmLabel={t.newSubstitution.declarationAccept}
        cancelLabel={texts.back}
        onConfirm={() => {
          change({ declared: true });
          setDialog(null);
          setStep(3);
        }}
        onCancel={() => setDialog(null)}
      >
        <AppText variant="bodySm" tone="secondary">
          {texts.declarationScope(lessons.length)}
        </AppText>
      </Dialog>
      <Dialog
        visible={dialog === 'discard'}
        title={t.newSubstitution.discardTitle}
        text={t.newSubstitution.discardText}
        confirmLabel={t.newSubstitution.discardConfirm}
        confirmVariant="destructive"
        cancelLabel={t.newSubstitution.discardCancel}
        onConfirm={() => {
          setDialog(null);
          setLeaving(true);
        }}
        onCancel={() => {
          pendingLeave.current = null;
          setDialog(null);
        }}
      />
      {problem ? (
        <ProblemSheet
          problem={problem}
          onClose={() => setProblem(null)}
          onOpen={(id) => {
            setProblem(null);
            router.push({ pathname: '/substitutions/[id]', params: { id } });
          }}
          onAction={() => {
            setProblem(null);
            if (problem.step === 4 && !problem.field) void submit();
            else setStep(problem.field ? 2 : problem.step === 1 ? 1 : 3);
          }}
        />
      ) : null}
      <LeaveResultSheet
        outcome={noneCreated}
        onClose={() => setNoneCreated(null)}
        onOpen={(id) => {
          setNoneCreated(null);
          router.push({ pathname: '/substitutions/[id]', params: { id } });
        }}
        onReview={() => {
          setNoneCreated(null);
          setStep(3);
        }}
      />
    </SafeAreaView>
  );
}

function EditorHeader({ title, onBack }: { title: string; onBack: () => void }) {
  return (
    <Stack.Screen
      options={{
        title,
        headerLeft: () => (
          <Pressable
            testID="leave-editor-back"
            accessibilityRole="button"
            accessibilityLabel={texts.back}
            onPress={onBack}
            hitSlop={8}
            style={styles.headerButton}
          >
            <ChevronLeft size={theme.size.icon.lg} color={theme.color.text.primary} />
          </Pressable>
        ),
        headerRight: undefined,
      }}
    />
  );
}

const styles = StyleSheet.create({
  safeArea: { flex: 1, backgroundColor: theme.color.bg.canvas },
  content: { padding: theme.space[4], paddingBottom: theme.space[6], gap: theme.space[4] },
  footer: {
    flexDirection: 'row',
    gap: theme.space[3],
    paddingVertical: theme.space[3],
    paddingHorizontal: theme.space[4],
    backgroundColor: theme.color.bg.surface,
    borderTopWidth: 1,
    borderTopColor: theme.color.border.subtle,
  },
  flex: { flex: 1 },
  column: { flex: 1, gap: theme.space[3] },
  row: { flexDirection: 'row', gap: theme.space[3] },
  note: { textAlign: 'center' },
  headerButton: {
    minWidth: theme.size.touch.min,
    minHeight: theme.size.touch.min,
    alignItems: 'center',
    justifyContent: 'center',
  },
});
