import { useQuery } from '@tanstack/react-query';
import { useNavigation, useRouter } from 'expo-router';
import ArrowLeftRight from 'lucide-react-native/icons/arrow-left-right';
import CalendarClock from 'lucide-react-native/icons/calendar-clock';
import ClipboardList from 'lucide-react-native/icons/clipboard-list';
import Link2 from 'lucide-react-native/icons/link-2';
import { CommonActions, usePreventRemove } from 'expo-router/react-navigation';
import { useEffect, useRef, useState } from 'react';
import { StyleSheet, View } from 'react-native';
import { KeyboardAwareScrollView, KeyboardStickyView } from 'react-native-keyboard-controller';
import { SafeAreaView } from 'react-native-safe-area-context';

import type { SubstitutionType } from '@/domain/enums';
import { ApiError } from '@/domain/errors';
import type { Me } from '@/domain/models/me';
import type {
  ClassSwapChoice,
  ScheduleOccurrence,
  Substitution,
  SubstitutionChanges,
} from '@/domain/models/substitution';
import { allowedActions, canViewJustification } from '@/domain/policies/substitution';
import { todayIn } from '@/domain/time/month-grid';
import { justificationLength, validateJustification } from '@/domain/validation/justification';
import {
  AppText,
  Banner,
  Button,
  Dialog,
  OfflineBanner,
  StateScreen,
  TextField,
  useToast,
} from '@/presentation/components';
import { formatCardDay, formatShortDay, formatWeekdayDay } from '@/presentation/format/date-time';
import { useStickyFooter } from '@/presentation/hooks/useStickyFooter';
import { useSubstitution } from '@/presentation/hooks/useSubstitution';
import { messageForCode, substitutionTypeLabel, t } from '@/presentation/i18n';
import { useRepositories } from '@/presentation/session/RepositoriesContext';
import { useMe, useSessionService } from '@/presentation/session/SessionContext';
import { theme } from '@/presentation/theme';
import { useIsOnline } from '@/services/connectivity';

import { DependencySheet } from '../substitution-detail/DependencySheet';
import { CandidatePicker, LaterRow } from './candidates';
import { FormHeader } from './FormHeader';
import { LessonFields, LockedLessonFields, useLessonModel, type LessonDraft } from './LessonFields';
import { ChoiceCard, ProblemSheet, ReviewCard } from './parts';
import {
  addDaysTo,
  reviewStripText,
  saveProblem,
  swapLessons,
  swapProblemLines,
  swapSaveProblem,
  swapTeacherProblemLines,
  timeRanges,
  type SaveProblem,
} from './substitution-form';
import { SwapCheckView, SwapLessonView, SwapTeacherView } from './SwapStep';
import { useCandidates } from './useCandidates';
import { useDraftCheck } from './useDraftCheck';

const texts = t.editSubstitution;
const formTexts = t.newSubstitution;

export interface EditSubstitutionScreenProps {
  substitutionId: string;
  openSwap?: boolean;
}

export function EditSubstitutionScreen({
  substitutionId,
  openSwap = false,
}: EditSubstitutionScreenProps) {
  const me = useMe();
  const { substitutions } = useRepositories();
  const { state, retry } = useSubstitution(substitutionId);
  const s = state.status === 'ready' ? state.substitution : null;
  const [openedVersion, setOpenedVersion] = useState<number | null>(null);
  if (s && openedVersion === null) setOpenedVersion(s.version);
  const canView = me !== null && s !== null && canViewJustification(me, s);
  const justification = useQuery({
    queryKey: ['justification-edit', substitutionId, openedVersion],
    queryFn: () => substitutions.justification(substitutionId),
    enabled: canView && openedVersion !== null,
    retry: false,
  });

  if (state.status === 'error') {
    return (
      <StateScreen
        kind="error"
        title={t.states.errorTitle}
        code={`ERR-SUBSTITUTION-${state.code}`}
        actionLabel={t.states.retry}
        onAction={retry}
      />
    );
  }
  if (state.status === 'ready' && !s) {
    return <StateScreen kind="empty" title={t.detail.notFoundTitle} />;
  }
  if (!me || !s || openedVersion === null || (canView && justification.isPending)) {
    return <StateScreen kind="empty" title={t.states.loading} />;
  }
  if (!allowedActions(me, s, todayIn()).has('EDIT')) {
    return <StateScreen kind="noPermission" title={texts.notEditableTitle} />;
  }
  if (justification.isError) {
    return (
      <StateScreen
        kind="error"
        title={texts.justificationError}
        actionLabel={t.states.retry}
        onAction={() => void justification.refetch()}
      />
    );
  }
  return <EditForm live={s} justification={justification.data ?? ''} me={me} openSwap={openSwap} />;
}

interface EditDraft extends LessonDraft {
  justification: string;
  substitute: { id: string; name: string } | null;
  type: SubstitutionType;
  swapLesson: { lesson: ScheduleOccurrence; slotIds: string[] } | null;
}

function draftOf(s: Substitution, justification: string): EditDraft {
  return {
    courseId: s.courseId,
    classId: s.classId,
    offeringId: s.offeringId,
    date: s.date,
    slotIds: s.timeSlots.map((slot) => slot.id),
    justification,
    substitute: s.substituteId ? { id: s.substituteId, name: s.substituteName ?? '' } : null,
    type: s.type,
    swapLesson: s.classSwap
      ? {
          lesson: {
            date: s.classSwap.date,
            offeringId: s.classSwap.offeringId,
            subjectName: s.classSwap.subjectName,
            classId: s.classId,
            className: s.className,
            courseId: s.courseId,
            courseName: s.courseName,
            timeSlots: s.classSwap.timeSlots,
          },
          slotIds: s.classSwap.timeSlots.map((slot) => slot.id),
        }
      : null,
  };
}

function swapOf(
  type: SubstitutionType,
  teacher: { id: string } | null,
  lesson: EditDraft['swapLesson'],
): ClassSwapChoice | null {
  return type === 'CLASS_SWAP' && teacher && lesson
    ? {
        teacherId: teacher.id,
        offeringId: lesson.lesson.offeringId,
        date: lesson.lesson.date,
        timeSlotIds: [...lesson.slotIds].sort(),
      }
    : null;
}

type EditView = 'form' | 'mode' | 'substitute' | 'swapTeacher' | 'swapLesson' | 'swapCheck';

const PREVIOUS_VIEW: Record<EditView, EditView> = {
  form: 'form',
  mode: 'form',
  substitute: 'form',
  swapTeacher: 'form',
  swapLesson: 'swapTeacher',
  swapCheck: 'swapLesson',
};

const sameIds = (a: readonly string[], b: readonly string[]) =>
  a.length === b.length && a.every((id) => b.includes(id));

const REBASED_KEYS = [
  'courseId',
  'classId',
  'offeringId',
  'date',
  'slotIds',
  'substitute',
  'type',
  'swapLesson',
] as const;

function EditForm({
  live,
  justification: loadedJustification,
  me,
  openSwap,
}: {
  live: Substitution;
  justification: string;
  me: Me;
  openSwap: boolean;
}) {
  const router = useRouter();
  const navigation = useNavigation();
  const showToast = useToast();
  const session = useSessionService();
  const online = useIsOnline();
  const { substitutions } = useRepositories();
  const [base, setBase] = useState(live);
  const [baseJustification] = useState(loadedJustification);
  const [draft, setDraft] = useState(() => draftOf(live, loadedJustification));
  const [view, setView] = useState<EditView>(openSwap ? 'swapTeacher' : 'form');
  const [dialog, setDialog] = useState<
    | 'swap'
    | 'remove'
    | 'swapTeacher'
    | 'removeSwap'
    | 'reconfirm'
    | 'declaration'
    | 'discard'
    | null
  >(null);
  const [banner, setBanner] = useState<{ kind: 'warning' | 'error'; text: string } | null>(null);
  const [problem, setProblem] = useState<SaveProblem | null>(null);
  const [justificationError, setJustificationError] = useState<string | null>(null);
  const [saving, setSaving] = useState(false);
  const [leaving, setLeaving] = useState(false);
  const pendingLeave = useRef<Parameters<typeof navigation.dispatch>[0] | null>(null);
  const [awaitingRebase, setAwaitingRebase] = useState(false);
  const [listingDependents, setListingDependents] = useState(false);
  const [discarded, setDiscarded] = useState(false);

  if (awaitingRebase && live.version !== base.version) {
    setAwaitingRebase(false);
    rebase();
  }

  const today = todayIn();
  const otherName = base.requesterId !== me.id ? base.requesterName : null;
  const current: ScheduleOccurrence = {
    date: base.date,
    offeringId: base.offeringId,
    subjectName: base.subjectName,
    classId: base.classId,
    className: base.className,
    courseId: base.courseId,
    courseName: base.courseName,
    timeSlots: base.timeSlots,
  };
  const model = useLessonModel({ requesterId: base.requesterId, otherName, draft, current });
  const actions = allowedActions(me, live, today);
  const justificationEditable = actions.has('EDIT_JUSTIFICATION');

  const changes: SubstitutionChanges = {};
  if (model.offeringId && model.offeringId !== base.offeringId) {
    changes.offeringId = model.offeringId;
  }
  if (draft.date && draft.date !== base.date) changes.date = draft.date;
  if (
    !sameIds(
      model.slotIds,
      base.timeSlots.map((slot) => slot.id),
    )
  ) {
    changes.timeSlotIds = model.slotIds;
  }
  if (justificationEditable && draft.justification.trim() !== baseJustification.trim()) {
    changes.justification = draft.justification;
  }
  const swapping = draft.type === 'CLASS_SWAP';
  if (draft.type !== base.type) changes.type = draft.type;
  const swap = swapOf(draft.type, draft.substitute, draft.swapLesson);
  const baseSwap = swapOf(
    base.type,
    base.substituteId ? { id: base.substituteId } : null,
    draftOf(base, '').swapLesson,
  );
  if (swapping) {
    if (JSON.stringify(swap) !== JSON.stringify(baseSwap)) changes.classSwap = swap;
  } else {
    const substituteId = draft.substitute?.id ?? null;
    if (substituteId !== base.substituteId) changes.substituteId = substituteId;
  }
  const changed = Object.keys(changes).length > 0;
  const baseSwapTeacher = baseSwap ? base.substituteName : null;
  const warning =
    swapping && baseSwapTeacher && changes.classSwap !== undefined
      ? changes.classSwap === null
        ? 'removeSwap'
        : changes.classSwap.teacherId !== base.substituteId
          ? 'swapTeacher'
          : null
      : !swapping && base.substituteName !== null && changes.substituteId !== undefined
        ? changes.substituteId === null
          ? 'remove'
          : 'swap'
        : null;
  const reconfirms =
    base.substituteName !== null &&
    changes.substituteId === undefined &&
    warning === null &&
    (live.status === 'CONFIRMED' || live.status === 'COMPLETED') &&
    (changes.offeringId !== undefined ||
      changes.date !== undefined ||
      changes.timeSlotIds !== undefined ||
      changes.type !== undefined ||
      changes.classSwap !== undefined);
  const lessonCheck =
    model.ready && model.offeringId && draft.date
      ? {
          requesterId: otherName ? base.requesterId : null,
          offeringId: model.offeringId,
          date: draft.date,
          timeSlotIds: [...model.slotIds].sort(),
          substitutionId: base.id,
        }
      : null;
  const candidates = useCandidates(view === 'substitute' ? lessonCheck : null);

  const swapCandidates = useCandidates(view === 'swapTeacher' ? lessonCheck : null, 'SWAP');
  const from = draft.date ?? '';
  const swapTeacherLessons = useQuery({
    queryKey: ['swap-lessons', draft.substitute?.id, from, model.lesson?.classId],
    queryFn: () =>
      substitutions.occurrences(
        draft.substitute!.id,
        from,
        addDaysTo(from, 27),
        model.lesson!.classId,
      ),
    enabled:
      (view === 'swapLesson' || view === 'swapCheck') &&
      draft.substitute !== null &&
      model.lesson !== null,
  });
  const swapOptions = swapLessons(swapTeacherLessons.data ?? [], {
    date: from,
    timeSlots: model.chosen,
  });
  const originalCount = model.slotIds.length;
  const swapCount = swap?.timeSlotIds.length ?? 0;
  const swapShapeOk = swapCount > 0 && swapCount <= originalCount;
  const swapValidation = useDraftCheck(
    view === 'swapLesson' && lessonCheck && swap && swapShapeOk
      ? { ...lessonCheck, classSwap: swap }
      : null,
  );
  const swapDay = swap?.date ?? '';
  const swapProblems = swapValidation.data
    ? swapProblemLines(
        swapValidation.data.conflicts,
        swapValidation.data.fieldErrors,
        draft.substitute?.name ?? '',
        originalCount,
        otherName,
        swapDay,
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
  const swapIncomplete = swapping && draft.substitute !== null && !swapShapeOk;
  const swapSource =
    swapping && draft.substitute && draft.swapLesson && model.lesson && draft.date
      ? {
          requesterId: base.requesterId,
          requesterName: base.requesterName,
          substituteId: draft.substitute.id,
          substituteName: draft.substitute.name,
          date: draft.date,
          timeSlots: model.chosen,
          subjectName: model.lesson.subjectName,
          className: model.lesson.className,
          classSwap: {
            offeringId: draft.swapLesson.lesson.offeringId,
            subjectName: draft.swapLesson.lesson.subjectName,
            date: draft.swapLesson.lesson.date,
            timeSlots: draft.swapLesson.lesson.timeSlots.filter((slot) =>
              draft.swapLesson!.slotIds.includes(slot.id),
            ),
          },
        }
      : null;
  const dependents = live.dependents;
  const firstDependent = dependents[0];
  const openDependent = (id: string) =>
    router.push({ pathname: '/substitutions/[id]', params: { id } });
  const seeDependents = () =>
    firstDependent && dependents.length === 1
      ? openDependent(firstDependent.substitutionId)
      : setListingDependents(true);
  const lockedHelper = firstDependent
    ? dependents.length === 1
      ? texts.lockedField(
          firstDependent.teacherName.split(' ')[0] ?? firstDependent.teacherName,
          formatShortDay(firstDependent.date),
        )
      : texts.lockedFieldMany
    : null;
  const lockedDraft = draftOf(base, draft.justification);
  const unsaved = JSON.stringify(draft) !== JSON.stringify(lockedDraft);
  if (firstDependent && (view !== 'form' || unsaved)) {
    setView('form');
    setDraft(lockedDraft);
    if (unsaved) setDiscarded(true);
  }
  const baseSwapDay = base.classSwap ? formatWeekdayDay(base.classSwap.date) : '';

  const dirty = changed && !leaving;
  const entry: EditView = openSwap ? 'swapTeacher' : 'form';
  const inner = view !== 'form' && view !== entry;
  usePreventRemove(dirty || inner, ({ data }) => {
    if (inner) {
      setView(PREVIOUS_VIEW[view]);
      return;
    }
    pendingLeave.current = data.action;
    setDialog('discard');
  });

  useEffect(() => {
    if (!leaving) return;
    navigation.dispatch(pendingLeave.current ?? CommonActions.goBack());
  }, [leaving, navigation]);

  function change(patch: Partial<EditDraft>) {
    setDraft((value) => ({ ...value, ...patch }));
  }

  function close() {
    if (!dirty) {
      navigation.dispatch(CommonActions.goBack());
      return;
    }
    pendingLeave.current = null;
    setDialog('discard');
  }

  function rebase() {
    const before = draftOf(base, baseJustification);
    const after = draftOf(live, baseJustification);
    setDraft((value) => {
      const next = { ...value };
      for (const key of REBASED_KEYS) {
        if (JSON.stringify(value[key]) === JSON.stringify(before[key])) {
          (next as Record<string, unknown>)[key] = after[key];
        }
      }
      return next;
    });
    setBase(live);
  }

  function save() {
    if (justificationEditable) {
      const invalid = validateJustification(draft.justification);
      if (invalid) {
        setJustificationError(
          invalid === 'required' ? formTexts.justificationRequired : formTexts.justificationTooLong,
        );
        return;
      }
    }
    if (!changed) {
      setLeaving(true);
      return;
    }
    const first = warning ?? (reconfirms ? 'reconfirm' : null);
    if (first) setDialog(first);
    else confirmed();
  }

  function confirmed() {
    if (swapping) {
      setDialog(null);
      void send();
    } else {
      setDialog('declaration');
    }
  }

  async function send() {
    setSaving(true);
    setBanner(null);
    try {
      await substitutions.update(base.id, base.version, changes);
      const relevant = Object.keys(changes).some((field) => field !== 'justification');
      const kept = (draft.substitute?.id ?? null) === base.substituteId;
      showToast(
        relevant
          ? texts.saved(draft.substitute?.name ?? null, kept ? null : base.substituteName)
          : texts.saved(null, null),
      );
      setLeaving(true);
    } catch (error) {
      if (session.handleApiError(error)) return;
      const code = error instanceof ApiError ? error.code : null;
      if (error instanceof ApiError && error.status === 412) {
        setAwaitingRebase(true);
        setBanner({ kind: 'warning', text: t.catalog.versionMismatch });
      } else if (code === 'SUBSTITUTION_COMPLETED') {
        setBanner({ kind: 'error', text: texts.noLongerEditable });
      } else if (code === 'JUSTIFICATION_OWNER_ONLY' || code === 'FORBIDDEN') {
        setBanner({ kind: 'error', text: messageForCode(code) });
      } else {
        const found =
          (swapping &&
            swapSaveProblem(
              error,
              draft.substitute?.name ?? '',
              originalCount,
              otherName,
              swapDay,
            )) ||
          saveProblem(error, otherName, draft.date ?? '');
        if (found.field) setJustificationError(found.field);
        setProblem(found);
      }
    } finally {
      setSaving(false);
    }
  }

  const versionChanged = live.version !== base.version;
  const lockedReason =
    live.status === 'COMPLETED' ? texts.justificationCompleted : texts.justificationOwnerOnly;

  const footer = useStickyFooter();

  return (
    <SafeAreaView style={styles.safeArea} edges={['bottom']}>
      <FormHeader testID="edit-substitution-close" onClose={close} />
      {online ? null : <OfflineBanner />}
      <KeyboardAwareScrollView
        bottomOffset={footer.bottomOffset}
        contentContainerStyle={styles.content}
        keyboardShouldPersistTaps="handled"
      >
        {view === 'form' || view === 'substitute' ? (
          <AppText variant="titleMd" accessibilityRole="header">
            {view === 'substitute' ? texts.substituteTitle : texts.title}
          </AppText>
        ) : null}
        {banner ? <Banner kind={banner.kind} text={banner.text} /> : null}
        {versionChanged && !banner ? (
          <Banner kind="warning" text={t.catalog.versionMismatch} />
        ) : null}
        {view === 'mode' ? (
          <>
            <AppText variant="titleMd" accessibilityRole="header">
              {formTexts.modeTitle}
            </AppText>
            <ChoiceCard
              testID="mode-activity"
              icon={ClipboardList}
              title={substitutionTypeLabel.ACTIVITY_APPLICATION}
              text={formTexts.activityText}
              selected={!swapping}
              onPress={() => change({ type: 'ACTIVITY_APPLICATION' })}
            />
            <ChoiceCard
              testID="mode-swap"
              icon={ArrowLeftRight}
              title={substitutionTypeLabel.CLASS_SWAP}
              text={formTexts.swapText}
              selected={swapping}
              onPress={() => change({ type: 'CLASS_SWAP' })}
            />
            {!swapping && baseSwapTeacher ? (
              <Banner kind="info" text={texts.swapToActivity(baseSwapTeacher, baseSwapDay)} />
            ) : null}
          </>
        ) : view === 'swapTeacher' ? (
          <>
            <SwapTeacherView
              className={model.lesson?.className ?? base.className}
              candidates={swapCandidates}
              online={online}
              selectedId={draft.substitute?.id ?? null}
              onSelect={(person) =>
                change({
                  substitute: { id: person.id, name: person.name },
                  swapLesson: person.id === draft.substitute?.id ? draft.swapLesson : null,
                })
              }
              onBack={() => setView('mode')}
            />
            {baseSwapTeacher ? (
              <LaterRow
                title={texts.removeSwapRow}
                text={texts.removeSwapRowText(baseSwapTeacher)}
                selected={draft.substitute === null}
                onPress={() => change({ substitute: null, swapLesson: null })}
              />
            ) : null}
          </>
        ) : view === 'swapLesson' && draft.substitute ? (
          <SwapLessonView
            teacherName={draft.substitute.name}
            className={model.lesson?.className ?? base.className}
            originalDate={from}
            originalCount={originalCount}
            lessons={swapTeacherLessons}
            options={swapOptions}
            chosen={draft.swapLesson?.lesson ?? null}
            slotIds={draft.swapLesson?.slotIds ?? []}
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
              draft.swapLesson &&
              change({
                swapLesson: {
                  ...draft.swapLesson,
                  slotIds: draft.swapLesson.slotIds.includes(id)
                    ? draft.swapLesson.slotIds.filter((slotId) => slotId !== id)
                    : [...draft.swapLesson.slotIds, id],
                },
              })
            }
            onOtherLesson={() => change({ swapLesson: null })}
            onOtherTeacher={() => setView('swapTeacher')}
          />
        ) : view === 'swapCheck' && swapSource ? (
          <SwapCheckView
            source={swapSource}
            meId={me.id}
            onChangeLesson={() => setView('swapLesson')}
          />
        ) : view === 'substitute' ? (
          <>
            <CandidatePicker
              candidates={candidates}
              online={online}
              selectedId={draft.substitute?.id ?? null}
              onSelect={(person) => change({ substitute: { id: person.id, name: person.name } })}
            />
            <LaterRow
              text={base.substituteName ? texts.removes(base.substituteName) : texts.laterText}
              selected={draft.substitute === null}
              onPress={() => change({ substitute: null })}
            />
          </>
        ) : (
          <>
            {firstDependent ? (
              <Banner
                kind="warning"
                icon={Link2}
                text={
                  (dependents.length === 1
                    ? texts.lockedOne(
                        firstDependent.teacherName,
                        formatShortDay(firstDependent.date),
                      )
                    : texts.lockedMany(dependents.length)) +
                  (discarded ? ` ${texts.lockedDiscarded}` : '')
                }
                action={{
                  label:
                    dependents.length === 1 ? t.detail.seeSubstitution : t.detail.seeSubstitutions,
                  onPress: seeDependents,
                }}
              />
            ) : null}
            {live.reviewRequired ? (
              <Banner kind="warning" icon={CalendarClock} text={reviewStripText(live, me.id)} />
            ) : null}
            {live.status === 'CONFIRMED' && base.substituteName && !firstDependent ? (
              <Banner
                kind="info"
                text={
                  base.type === 'CLASS_SWAP'
                    ? texts.swapReconfirmInfo(base.substituteName)
                    : texts.reconfirmInfo(base.substituteName)
                }
              />
            ) : null}
            {live.status === 'COMPLETED' && base.substituteName ? (
              <Banner kind="info" text={texts.completedInfo(base.substituteName)} />
            ) : null}
            <TextField
              testID="requester-locked"
              label={formTexts.requesterLabel}
              value={base.requesterName}
              locked
              helper={texts.requesterLocked}
            />
            {lockedHelper ? (
              <LockedLessonFields
                lesson={base}
                helper={lockedHelper}
                action={{ label: texts.see, onPress: seeDependents }}
              />
            ) : (
              <LessonFields
                model={model}
                draft={draft}
                change={change}
                otherName={otherName}
                shortcuts={false}
                dateHelper={draft.date === base.date && base.date < today ? texts.pastDate : null}
              />
            )}
            <ReviewCard
              testID="change-substitute"
              title={swapping ? texts.swapCard : formTexts.modeSection}
              onChange={model.ready ? () => setView('mode') : undefined}
              locked={firstDependent !== undefined}
              rows={
                swapping
                  ? [
                      { label: formTexts.modeRow, value: substitutionTypeLabel.CLASS_SWAP },
                      {
                        label: t.detail.swapTeacher,
                        value: draft.substitute?.name ?? t.detail.notDefined,
                      },
                      {
                        label: texts.swapLessonRow,
                        value: swapSource
                          ? texts.swapLessonValue(
                              formatCardDay(swapSource.classSwap.date),
                              timeRanges(swapSource.classSwap.timeSlots),
                              swapSource.classSwap.subjectName,
                            )
                          : t.detail.notDefined,
                      },
                    ]
                  : [
                      { label: formTexts.modeRow, value: substitutionTypeLabel[draft.type] },
                      {
                        label: formTexts.substituteRow,
                        value: draft.substitute?.name ?? t.detail.notDefined,
                      },
                    ]
              }
            />
          </>
        )}
        {view !== 'form' ? null : justificationEditable ? (
          <TextField
            testID="justification"
            label={texts.justificationLabel}
            value={draft.justification}
            onChangeText={(justification) => {
              change({ justification });
              setJustificationError(null);
            }}
            multiline
            counter={formTexts.counter(justificationLength(draft.justification))}
            error={justificationError}
          />
        ) : (
          <TextField
            testID="justification"
            label={texts.justificationLabel}
            value={baseJustification}
            multiline
            locked
            helper={lockedReason}
          />
        )}
      </KeyboardAwareScrollView>
      <KeyboardStickyView style={styles.footer} offset={footer.offset} onLayout={footer.onLayout}>
        {view === 'mode' ? (
          <View style={styles.flex}>
            <Button variant="secondary" label={formTexts.back} onPress={() => setView('form')} />
          </View>
        ) : null}
        <View style={styles.flex}>
          {view === 'mode' ||
          view === 'swapLesson' ||
          view === 'swapCheck' ||
          (view === 'swapTeacher' && draft.substitute) ? (
            <Button
              testID="continue"
              label={formTexts.continue}
              disabled={view === 'swapLesson' && !swapReady}
              onPress={() =>
                setView(
                  view === 'mode'
                    ? swapping
                      ? 'swapTeacher'
                      : 'substitute'
                    : view === 'swapTeacher'
                      ? 'swapLesson'
                      : view === 'swapLesson'
                        ? 'swapCheck'
                        : 'form',
                )
              }
            />
          ) : (
            <Button
              testID="save"
              label={texts.save}
              loading={saving}
              disabled={!online || !model.ready || swapIncomplete}
              accessibilityHint={online ? undefined : t.offline.writeDisabled}
              onPress={save}
            />
          )}
        </View>
      </KeyboardStickyView>

      <Dialog
        visible={dialog === 'swap'}
        title={texts.swapTitle}
        text={texts.swapText(base.substituteName ?? '', draft.substitute?.name ?? '')}
        confirmLabel={texts.swapConfirm}
        cancelLabel={formTexts.back}
        onConfirm={confirmed}
        onCancel={() => setDialog(null)}
      />
      <Dialog
        visible={dialog === 'remove'}
        title={texts.removeTitle(base.substituteName ?? '')}
        text={texts.removeText(base.substituteName ?? '')}
        confirmLabel={texts.removeConfirm}
        cancelLabel={formTexts.back}
        onConfirm={confirmed}
        onCancel={() => setDialog(null)}
      />
      <Dialog
        visible={dialog === 'swapTeacher'}
        title={texts.swapTeacherTitle}
        text={texts.swapTeacherText(
          base.substituteName ?? '',
          baseSwapDay,
          draft.substitute?.name ?? '',
        )}
        confirmLabel={texts.swapConfirm}
        cancelLabel={formTexts.back}
        onConfirm={confirmed}
        onCancel={() => setDialog(null)}
      />
      <Dialog
        visible={dialog === 'removeSwap'}
        title={texts.removeSwapTitle(base.substituteName ?? '')}
        text={texts.removeSwapText(base.substituteName ?? '', baseSwapDay)}
        confirmLabel={texts.removeConfirm}
        cancelLabel={formTexts.back}
        onConfirm={confirmed}
        onCancel={() => setDialog(null)}
      />
      <Dialog
        visible={dialog === 'reconfirm'}
        title={texts.reconfirmTitle(base.substituteName ?? '')}
        text={live.status === 'COMPLETED' ? texts.reconfirmCompletedText : texts.reconfirmText}
        confirmLabel={texts.save}
        cancelLabel={formTexts.back}
        onConfirm={confirmed}
        onCancel={() => setDialog(null)}
      />
      <Dialog
        visible={dialog === 'declaration'}
        title={texts.declarationTitle}
        intro={
          otherName ? <Banner kind="info" text={formTexts.declarationOnBehalf(otherName)} /> : null
        }
        text={formTexts.declarationText}
        confirmLabel={formTexts.declarationAccept}
        cancelLabel={formTexts.back}
        onConfirm={() => {
          setDialog(null);
          void send();
        }}
        onCancel={() => setDialog(null)}
      />
      <Dialog
        visible={dialog === 'discard'}
        title={formTexts.discardTitle}
        text={formTexts.discardText}
        confirmLabel={formTexts.discardConfirm}
        confirmVariant="destructive"
        cancelLabel={formTexts.discardCancel}
        onConfirm={() => {
          setDialog(null);
          setLeaving(true);
        }}
        onCancel={() => {
          pendingLeave.current = null;
          setDialog(null);
        }}
      />
      {listingDependents ? (
        <DependencySheet
          action={null}
          dependents={dependents}
          meId={me.id}
          onClose={() => setListingDependents(false)}
          onOpen={(id) => {
            setListingDependents(false);
            openDependent(id);
          }}
        />
      ) : null}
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
            if (problem.step === 4 && !problem.field) void send();
            else if (problem.step !== 3) setView('form');
            else if (!swapping) setView('substitute');
            else setView(problem.swapView === 'lesson' ? 'swapLesson' : 'swapTeacher');
          }}
        />
      ) : null}
    </SafeAreaView>
  );
}

const styles = StyleSheet.create({
  safeArea: { flex: 1, backgroundColor: theme.color.bg.canvas },
  content: { padding: theme.space[4], paddingBottom: theme.space[6], gap: theme.space[4] },
  flex: { flex: 1 },
  footer: {
    flexDirection: 'row',
    gap: theme.space[3],
    paddingVertical: theme.space[3],
    paddingHorizontal: theme.space[4],
    backgroundColor: theme.color.bg.surface,
    borderTopWidth: 1,
    borderTopColor: theme.color.border.subtle,
  },
});
