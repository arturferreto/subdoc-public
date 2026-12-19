import { useQuery } from '@tanstack/react-query';
import { useNavigation, useRouter } from 'expo-router';
import { CommonActions, StackActions, usePreventRemove } from 'expo-router/react-navigation';
import ArrowLeftRight from 'lucide-react-native/icons/arrow-left-right';
import CircleCheck from 'lucide-react-native/icons/circle-check';
import ClipboardList from 'lucide-react-native/icons/clipboard-list';
import UserIcon from 'lucide-react-native/icons/user';
import { useEffect, useRef, useState } from 'react';
import { StyleSheet, View } from 'react-native';
import { KeyboardAwareScrollView, KeyboardStickyView } from 'react-native-keyboard-controller';
import { SafeAreaView } from 'react-native-safe-area-context';

import { newIdempotencyKey } from '@/data/api/concurrency';
import type { Me } from '@/domain/models/me';
import type {
  ClassSwapChoice,
  DraftCheck,
  NewSubstitution,
  ScheduleOccurrence,
} from '@/domain/models/substitution';
import { justificationLength, validateJustification } from '@/domain/validation/justification';
import {
  AppText,
  Banner,
  Button,
  Dialog,
  OfflineBanner,
  SelectField,
  StateScreen,
  TextField,
  useToast,
} from '@/presentation/components';
import { formatLongDate } from '@/presentation/format/date-time';
import { byText } from '@/presentation/format/text-search';
import { useLiveList } from '@/presentation/hooks/useLiveList';
import { useStickyFooter } from '@/presentation/hooks/useStickyFooter';
import { substitutionTypeLabel, t } from '@/presentation/i18n';
import { DETAIL_ROUTE } from '@/presentation/navigation/routes';
import { useRepositories } from '@/presentation/session/RepositoriesContext';
import { useMe, useSessionService } from '@/presentation/session/SessionContext';
import { theme } from '@/presentation/theme';
import { useIsOnline } from '@/services/connectivity';

import {
  SwapSummary,
  type SwapSummarySource,
} from '@/presentation/screens/substitution-detail/SwapSummary';

import { CandidatePicker, LaterRow } from './candidates';
import { FormHeader } from './FormHeader';
import {
  EMPTY_LESSON,
  LessonFields,
  labelOf,
  useLessonModel,
  type LessonDraft,
} from './LessonFields';
import { ChoiceCard, ProblemSheet, ReviewCard, Stepper } from './parts';
import {
  addDaysTo,
  describeValidation,
  saveProblem,
  swapLessons,
  swapProblemLines,
  swapSaveProblem,
  swapTeacherProblemLines,
  timeRanges,
  type FormStep,
  type SaveProblem,
} from './substitution-form';
import { SwapCheckView, SwapLessonView, SwapTeacherView } from './SwapStep';
import { useCandidates } from './useCandidates';
import { useDraftCheck } from './useDraftCheck';

const texts = t.newSubstitution;

interface Draft extends LessonDraft {
  requesterId: string | null;
  declared: boolean;
  swapping: boolean;
  substitute: { id: string; name: string; key: string } | null;
  swapTeacher: { id: string; name: string; key: string } | null;
  swapLesson: { lesson: ScheduleOccurrence; slotIds: string[] } | null;
  justification: string;
}

const EMPTY: Draft = {
  ...EMPTY_LESSON,
  requesterId: null,
  declared: false,
  swapping: false,
  substitute: null,
  swapTeacher: null,
  swapLesson: null,
  justification: '',
};

type SwapView = 'teacher' | 'lesson' | 'summary';

export function NewSubstitutionScreen() {
  const me = useMe();
  return me ? <NewSubstitutionForm me={me} /> : null;
}

function NewSubstitutionForm({ me }: { me: Me }) {
  const router = useRouter();
  const navigation = useNavigation();
  const showToast = useToast();
  const session = useSessionService();
  const online = useIsOnline();
  const { substitutions, teacherDirectory } = useRepositories();
  const isAdmin = me.role === 'ADMIN';

  const [draft, setDraft] = useState<Draft>(EMPTY);
  const [step, setStep] = useState<FormStep>(1);
  const [swapView, setSwapView] = useState<SwapView>('teacher');
  const [dialog, setDialog] = useState<'declaration' | 'discard' | null>(null);
  const [problem, setProblem] = useState<SaveProblem | null>(null);
  const [justificationError, setJustificationError] = useState<string | null>(null);
  const [saving, setSaving] = useState(false);
  const [created, setCreated] = useState<{ id: string; toast: string } | null>(null);
  const [leaving, setLeaving] = useState(false);
  const pendingLeave = useRef<Parameters<typeof navigation.dispatch>[0] | null>(null);
  const attempt = useRef({ body: '', key: '' });

  const requesterId = isAdmin ? draft.requesterId : me.id;
  const directory = useLiveList(teacherDirectory, isAdmin);
  const people = directory.state.status === 'ready' ? directory.state.items : [];
  const requesterName =
    requesterId === me.id ? me.name : (people.find((p) => p.id === requesterId)?.name ?? '');
  const otherName = requesterId && requesterId !== me.id ? requesterName : null;
  const model = useLessonModel({ requesterId, otherName, draft });
  const { lesson, offeringId, slotIds } = model;
  const lessonCheck: DraftCheck | null =
    model.ready && requesterId && offeringId && draft.date
      ? {
          requesterId: otherName ? requesterId : null,
          offeringId,
          date: draft.date,
          timeSlotIds: [...slotIds].sort(),
        }
      : null;
  const validation = useDraftCheck(lessonCheck);
  const problemFound = validation.data
    ? describeValidation(validation.data, otherName, draft.date ?? '')
    : null;
  const swapping = draft.swapping;
  const candidates = useCandidates(step === 3 && !swapping ? lessonCheck : null);
  const lessonKey = JSON.stringify(lessonCheck);
  const substitute = draft.substitute?.key === lessonKey ? draft.substitute : null;

  const swapTeacher = draft.swapTeacher?.key === lessonKey ? draft.swapTeacher : null;
  const swapLesson = swapTeacher ? draft.swapLesson : null;
  const swapCandidates = useCandidates(
    step === 3 && swapping && swapView === 'teacher' ? lessonCheck : null,
    'SWAP',
  );
  const from = draft.date ?? '';
  const swapTeacherLessons = useQuery({
    queryKey: ['swap-lessons', swapTeacher?.id, from, lesson?.classId],
    queryFn: () =>
      substitutions.occurrences(swapTeacher!.id, from, addDaysTo(from, 27), lesson!.classId),
    enabled:
      step === 3 && swapping && swapView !== 'teacher' && swapTeacher !== null && lesson !== null,
  });
  const swapOptions = swapLessons(swapTeacherLessons.data ?? [], {
    date: from,
    timeSlots: model.chosen,
  });
  const originalCount = slotIds.length;
  const swapChoice: ClassSwapChoice | null =
    swapTeacher && swapLesson
      ? {
          teacherId: swapTeacher.id,
          offeringId: swapLesson.lesson.offeringId,
          date: swapLesson.lesson.date,
          timeSlotIds: [...swapLesson.slotIds].sort(),
        }
      : null;
  const swapCount = swapChoice?.timeSlotIds.length ?? 0;
  const swapShapeOk = swapCount > 0 && swapCount <= originalCount;
  const swapValidation = useDraftCheck(
    step === 3 && lessonCheck && swapChoice && swapShapeOk
      ? { ...lessonCheck, classSwap: swapChoice }
      : null,
  );
  const swapProblems = swapValidation.data
    ? swapProblemLines(
        swapValidation.data.conflicts,
        swapValidation.data.fieldErrors,
        swapTeacher?.name ?? '',
        originalCount,
        otherName,
        swapChoice?.date ?? '',
      )
    : [];
  const swapTeacherProblems = swapValidation.data
    ? swapTeacherProblemLines(
        swapValidation.data.conflicts,
        swapValidation.data.fieldErrors,
        otherName,
      )
    : [];
  const swapReady =
    swapShapeOk &&
    !swapValidation.isFetching &&
    swapProblems.length === 0 &&
    swapTeacherProblems.length === 0;
  const swapSource: SwapSummarySource | null =
    swapTeacher && swapLesson && lesson && draft.date
      ? {
          requesterId: requesterId ?? '',
          requesterName,
          substituteId: swapTeacher.id,
          substituteName: swapTeacher.name,
          date: draft.date,
          timeSlots: model.chosen,
          subjectName: lesson.subjectName,
          className: lesson.className,
          classSwap: {
            offeringId: swapLesson.lesson.offeringId,
            subjectName: swapLesson.lesson.subjectName,
            date: swapLesson.lesson.date,
            timeSlots: swapLesson.lesson.timeSlots.filter((slot) =>
              swapLesson.slotIds.includes(slot.id),
            ),
          },
        }
      : null;

  const dirty = (draft !== EMPTY || step > 1) && !created && !leaving;
  usePreventRemove(dirty, ({ data }) => {
    if (step === 3 && swapping && swapView !== 'teacher') {
      setSwapView(swapView === 'summary' ? 'lesson' : 'teacher');
      return;
    }
    if (step > 1) {
      setStep((step - 1) as FormStep);
      return;
    }
    pendingLeave.current = data.action;
    setDialog('discard');
  });

  useEffect(() => {
    if (!created) return;
    navigation.dispatch(StackActions.replace(DETAIL_ROUTE, { id: created.id }));
    showToast(created.toast);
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

  async function submit() {
    const invalid = validateJustification(draft.justification);
    if (invalid) {
      setJustificationError(
        invalid === 'required' ? texts.justificationRequired : texts.justificationTooLong,
      );
      return;
    }
    if (!requesterId || !offeringId || !draft.date) return;
    const input: NewSubstitution = {
      requesterId: otherName ? requesterId : null,
      offeringId,
      date: draft.date,
      timeSlotIds: slotIds,
      justification: draft.justification,
      ...(swapping && swapChoice
        ? { classSwap: swapChoice }
        : { substituteId: substitute?.id ?? null }),
    };
    const body = JSON.stringify(input);
    if (attempt.current.body !== body) attempt.current = { body, key: newIdempotencyKey() };
    setSaving(true);
    try {
      const { id } = await substitutions.create(input, attempt.current.key);
      const notified =
        swapping && swapChoice ? (swapTeacher?.name ?? null) : (substitute?.name ?? null);
      setCreated({ id, toast: texts.created(notified) });
    } catch (error) {
      if (session.handleApiError(error)) return;
      const found =
        (swapping &&
          swapSaveProblem(
            error,
            swapTeacher?.name ?? '',
            originalCount,
            otherName,
            swapChoice?.date ?? '',
          )) ||
        saveProblem(error, otherName, draft.date);
      if (found.field) setJustificationError(found.field);
      setProblem(found);
    } finally {
      setSaving(false);
    }
  }

  const header = (
    <FormHeader testID="new-substitution-close" onClose={close} step={texts.stepOf(step)} />
  );

  const footer = useStickyFooter();

  if (!isAdmin && model.lessons.isSuccess && model.own.length === 0) {
    return (
      <>
        {header}
        <StateScreen
          kind="empty"
          title={texts.noScheduleSelfTitle}
          description={texts.noScheduleSelfText}
        />
      </>
    );
  }

  const requesterOptions = people
    .filter((person) => person.isActive && person.hasSchedule)
    .sort(byText((person) => person.name))
    .map((person) => ({ value: person.id, label: person.name, description: person.email }));

  const lessonStep = (
    <>
      <AppText variant="titleMd" accessibilityRole="header">
        {isAdmin ? texts.lessonTitleOther : texts.lessonTitleSelf}
      </AppText>
      {isAdmin ? (
        <SelectField
          testID="requester"
          label={texts.requesterLabel}
          value={draft.requesterId}
          valueLabel={labelOf(requesterOptions, draft.requesterId)}
          placeholder={texts.requesterPlaceholder}
          sheetTitle={texts.requesterSheet}
          options={requesterOptions}
          onChange={(id) => setDraft({ ...EMPTY, requesterId: id })}
          helper={otherName ? texts.requesterHelpNamed(otherName) : texts.requesterHelp}
          error={
            draft.requesterId && model.lessons.isSuccess && model.own.length === 0
              ? texts.noScheduleOther(requesterName)
              : null
          }
          closeLabel={texts.close}
          emptyText={texts.noRequesters}
          search={{ label: t.catalog.filterLabel, clearLabel: t.catalog.clearSearch }}
        />
      ) : (
        <View style={styles.requester}>
          <UserIcon size={18} color={theme.color.text.secondary} />
          <AppText variant="bodySm" tone="secondary" style={styles.flex}>
            {texts.requesterSelf(me.name)}
          </AppText>
        </View>
      )}
      <LessonFields
        model={model}
        draft={draft}
        change={change}
        otherName={otherName}
        shortcuts={!isAdmin}
        disabled={requesterId === null}
        check={problemFound}
        onOpenRecord={(id) => router.push({ pathname: '/substitutions/[id]', params: { id } })}
      />
    </>
  );

  const modeStep = (
    <>
      <AppText variant="titleMd" accessibilityRole="header">
        {texts.modeTitle}
      </AppText>
      <ChoiceCard
        testID="mode-activity"
        icon={ClipboardList}
        title={substitutionTypeLabel.ACTIVITY_APPLICATION}
        text={texts.activityText}
        selected={draft.declared}
        onPress={() => setDialog('declaration')}
      />
      <ChoiceCard
        testID="mode-swap"
        icon={ArrowLeftRight}
        title={substitutionTypeLabel.CLASS_SWAP}
        text={texts.swapText}
        selected={draft.swapping}
        onPress={() => change({ swapping: true, declared: false })}
      />
      {draft.declared ? (
        <View style={styles.accepted}>
          <CircleCheck size={20} color={theme.color.feedback.success.fg} />
          <AppText variant="bodySm" style={styles.acceptedText}>
            {texts.declarationAccepted}
          </AppText>
        </View>
      ) : null}
    </>
  );

  const swapStep =
    swapView === 'teacher' || !swapTeacher ? (
      <SwapTeacherView
        className={lesson?.className ?? ''}
        candidates={swapCandidates}
        online={online}
        selectedId={swapTeacher?.id ?? null}
        onSelect={(person) =>
          change({
            swapTeacher: { id: person.id, name: person.name, key: lessonKey },
            swapLesson: person.id === swapTeacher?.id ? draft.swapLesson : null,
          })
        }
        onBack={() => setStep(2)}
      />
    ) : swapView === 'lesson' || !swapSource ? (
      <SwapLessonView
        teacherName={swapTeacher.name}
        className={lesson?.className ?? ''}
        originalDate={from}
        originalCount={originalCount}
        lessons={swapTeacherLessons}
        options={swapOptions}
        chosen={swapLesson?.lesson ?? null}
        slotIds={swapLesson?.slotIds ?? []}
        problems={swapProblems}
        teacherProblems={swapTeacherProblems}
        onPick={(picked) =>
          change({
            swapLesson: {
              lesson: picked,
              slotIds:
                picked.timeSlots.length > originalCount
                  ? []
                  : picked.timeSlots.map((slot) => slot.id),
            },
          })
        }
        onToggle={(id) =>
          swapLesson &&
          change({
            swapLesson: {
              ...swapLesson,
              slotIds: swapLesson.slotIds.includes(id)
                ? swapLesson.slotIds.filter((slotId) => slotId !== id)
                : [...swapLesson.slotIds, id],
            },
          })
        }
        onOtherLesson={() => change({ swapLesson: null })}
        onOtherTeacher={() => setSwapView('teacher')}
      />
    ) : (
      <SwapCheckView
        source={swapSource}
        meId={me.id}
        onChangeLesson={() => setSwapView('lesson')}
      />
    );

  const substituteStep = (
    <>
      <AppText variant="titleMd" accessibilityRole="header">
        {texts.substituteTitle}
      </AppText>
      <CandidatePicker
        candidates={candidates}
        online={online}
        selectedId={substitute?.id ?? null}
        onSelect={(person) =>
          change({ substitute: { id: person.id, name: person.name, key: lessonKey } })
        }
      />
      <LaterRow
        text={texts.laterText}
        onPress={() => {
          change({ substitute: null });
          setStep(4);
        }}
      />
    </>
  );

  const when = draft.date ? `${formatLongDate(draft.date)} · ${timeRanges(model.chosen)}` : '';
  const lessonRows = [
    ...(isAdmin
      ? [{ label: texts.requesterRow, value: texts.registeredBy(requesterName, me.name) }]
      : []),
    { label: texts.classRow, value: lesson ? `${lesson.className} · ${lesson.subjectName}` : '' },
    { label: texts.dateRow, value: when },
  ];
  const length = justificationLength(draft.justification);
  const reviewStep = (
    <>
      <AppText variant="titleMd" accessibilityRole="header">
        {texts.reviewTitle}
      </AppText>
      <TextField
        testID="justification"
        label={otherName ? texts.justificationLabelOther(otherName) : texts.justificationLabel}
        value={draft.justification}
        onChangeText={(justification) => {
          change({ justification });
          setJustificationError(null);
        }}
        multiline
        counter={texts.counter(length)}
        helper={otherName ? texts.justificationHelpOther(otherName) : texts.justificationHelp}
        error={justificationError}
      />
      <ReviewCard
        testID="review-lesson"
        title={texts.lessonSection}
        onChange={() => setStep(1)}
        rows={lessonRows}
      />
      {swapping && swapSource ? (
        <ReviewCard
          testID="review-swap"
          title={texts.swapSection}
          onChange={() => {
            setSwapView('lesson');
            setStep(3);
          }}
          rows={[]}
        >
          <SwapSummary substitution={swapSource} meId={me.id} compact />
        </ReviewCard>
      ) : (
        <ReviewCard
          testID="review-mode"
          title={texts.modeSection}
          onChange={() => setStep(2)}
          rows={[
            { label: texts.modeRow, value: otherName ? texts.declaredOther : texts.declaredSelf },
            { label: texts.substituteRow, value: substitute?.name ?? texts.later },
          ]}
        />
      )}
    </>
  );

  const content = {
    1: lessonStep,
    2: modeStep,
    3: swapping ? swapStep : substituteStep,
    4: reviewStep,
  }[step];
  const back = (
    <Button
      variant="secondary"
      label={texts.back}
      onPress={() => setStep((step - 1) as FormStep)}
    />
  );
  const next = (enabled: boolean, onPress = () => setStep((step + 1) as FormStep)) => (
    <View style={styles.flex}>
      <Button testID="continue" label={texts.continue} disabled={!enabled} onPress={onPress} />
    </View>
  );
  const swapNext = {
    teacher: next(swapTeacher !== null, () => setSwapView('lesson')),
    lesson: next(swapReady, () => setSwapView('summary')),
    summary: next(swapSource !== null),
  }[swapView];

  return (
    <SafeAreaView style={styles.safeArea} edges={['bottom']}>
      {header}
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
        {step === 1 ? next(model.ready && !validation.isFetching && !problemFound) : null}
        {step === 2 ? (
          <>
            <View style={styles.flex}>{back}</View>
            {next(draft.declared || draft.swapping, () => {
              setSwapView('teacher');
              setStep(3);
            })}
          </>
        ) : null}
        {step === 3 ? (swapping ? swapNext : next(substitute !== null)) : null}
        {step === 4 ? (
          <View style={styles.flex}>
            <Button
              testID="submit"
              label={texts.submit}
              loading={saving}
              disabled={!online}
              accessibilityHint={online ? undefined : t.offline.writeDisabled}
              onPress={() => void submit()}
            />
          </View>
        ) : null}
      </KeyboardStickyView>

      <Dialog
        visible={dialog === 'declaration'}
        title={texts.declarationTitle}
        intro={
          otherName ? <Banner kind="info" text={texts.declarationOnBehalf(otherName)} /> : null
        }
        text={texts.declarationText}
        confirmLabel={texts.declarationAccept}
        cancelLabel={texts.back}
        onConfirm={() => {
          change({ declared: true, swapping: false });
          setDialog(null);
        }}
        onCancel={() => setDialog(null)}
      />
      <Dialog
        visible={dialog === 'discard'}
        title={texts.discardTitle}
        text={texts.discardText}
        confirmLabel={texts.discardConfirm}
        confirmVariant="destructive"
        cancelLabel={texts.discardCancel}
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
            else {
              if (problem.step === 3) setSwapView(problem.swapView ?? 'teacher');
              setStep(problem.step);
            }
          }}
        />
      ) : null}
    </SafeAreaView>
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
  requester: {
    flexDirection: 'row',
    alignItems: 'center',
    gap: theme.space[2],
    padding: theme.space[3],
    borderRadius: theme.radius.md,
    backgroundColor: theme.color.bg.surfacePressed,
  },
  accepted: { flexDirection: 'row', alignItems: 'center', gap: theme.space[2] },
  acceptedText: { color: theme.color.feedback.success.fg },
});
