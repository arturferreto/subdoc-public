import { useQuery } from '@tanstack/react-query';
import ArrowLeftRight from 'lucide-react-native/icons/arrow-left-right';
import ClipboardList from 'lucide-react-native/icons/clipboard-list';
import { useState, type ReactNode } from 'react';
import { StyleSheet, View } from 'react-native';
import { KeyboardAwareScrollView, KeyboardStickyView } from 'react-native-keyboard-controller';

import type { LeaveLesson, LessonDecision } from '@/domain/models/leave';
import type { ClassSwapChoice, DraftCheck } from '@/domain/models/substitution';
import { swapDateAllowed } from '@/domain/policies/leave';
import { AppText, Button } from '@/presentation/components';
import { formatCardDay, formatDayMonth } from '@/presentation/format/date-time';
import { useStickyFooter } from '@/presentation/hooks/useStickyFooter';
import { substitutionTypeLabel, t } from '@/presentation/i18n';
import type { SwapSummarySource } from '@/presentation/screens/substitution-detail/SwapSummary';
import { CandidatePicker, LaterRow } from '@/presentation/screens/substitution-form/candidates';
import { ChoiceCard } from '@/presentation/screens/substitution-form/parts';
import {
  addDaysTo,
  swapLessons,
  swapProblemLines,
  swapTeacherProblemLines,
} from '@/presentation/screens/substitution-form/substitution-form';
import {
  SwapCheckView,
  SwapLessonView,
  SwapTeacherView,
} from '@/presentation/screens/substitution-form/SwapStep';
import { useCandidates } from '@/presentation/screens/substitution-form/useCandidates';
import { useDraftCheck } from '@/presentation/screens/substitution-form/useDraftCheck';
import { useRepositories } from '@/presentation/session/RepositoriesContext';
import { theme } from '@/presentation/theme';

import { lessonHeadline, lessonSubline } from './leave-format';

const texts = t.leave;

export type SwapView = 'teacher' | 'lesson' | 'summary';

export interface EditorAction {
  label: string;
  enabled: boolean;
  onPress: () => void;
}

export interface LessonEditorProps {
  lesson: LeaveLesson;
  requesterId: string;
  requesterName: string;
  otherName: string | null;
  meId: string;
  from: string;
  to: string;
  decision: LessonDecision | null;
  online: boolean;
  view: SwapView;
  onView: (view: SwapView) => void;
  onUse: (decision: LessonDecision) => void;
  banner?: ReactNode;
}

type Choice =
  { kind: 'substitute'; id: string; name: string } | { kind: 'later' } | { kind: 'swap' } | null;

export function LessonEditor({
  lesson,
  requesterId,
  requesterName,
  otherName,
  meId,
  from,
  to,
  decision,
  online,
  view,
  onView,
  onUse,
  banner,
}: LessonEditorProps) {
  const { substitutions } = useRepositories();
  const footer = useStickyFooter();
  const [choice, setChoice] = useState<Choice>(
    decision?.kind === 'swap' ? { kind: 'swap' } : (decision ?? null),
  );
  const swapping = choice?.kind === 'swap';
  const [swapTeacher, setSwapTeacher] = useState<{ id: string; name: string } | null>(
    decision?.kind === 'swap'
      ? { id: decision.choice.teacherId, name: decision.teacherName }
      : null,
  );
  const [swapLesson, setSwapLesson] = useState<{
    picked: {
      date: string;
      offeringId: string;
      subjectName: string;
      timeSlots: LeaveLesson['timeSlots'];
    } | null;
    slotIds: string[];
  }>(() =>
    decision?.kind === 'swap'
      ? {
          picked: {
            date: decision.choice.date,
            offeringId: decision.choice.offeringId,
            subjectName: decision.lesson.subjectName,
            timeSlots: decision.lesson.timeSlots,
          },
          slotIds: decision.choice.timeSlotIds,
        }
      : { picked: null, slotIds: [] },
  );

  const check: DraftCheck = {
    requesterId: otherName ? requesterId : null,
    offeringId: lesson.offeringId,
    date: lesson.date,
    timeSlotIds: lesson.timeSlots.map((slot) => slot.id).sort(),
  };
  const candidates = useCandidates(swapping ? null : check);
  const swapCandidates = useCandidates(swapping && view === 'teacher' ? check : null, 'SWAP');
  const swapTeacherLessons = useQuery({
    queryKey: ['swap-lessons', swapTeacher?.id, lesson.date, lesson.classId],
    queryFn: () =>
      substitutions.occurrences(
        swapTeacher!.id,
        lesson.date,
        addDaysTo(lesson.date, 27),
        lesson.classId,
      ),
    enabled: swapping && view !== 'teacher' && swapTeacher !== null,
  });
  const swapAll = swapLessons(swapTeacherLessons.data ?? [], {
    date: lesson.date,
    timeSlots: lesson.timeSlots,
  });
  const swapOptions = swapAll.filter((option) => swapDateAllowed(option.date, from, to));
  const originalCount = lesson.timeSlots.length;
  const picked = swapLesson.picked;
  const swapChoice: ClassSwapChoice | null =
    swapTeacher && picked
      ? {
          teacherId: swapTeacher.id,
          offeringId: picked.offeringId,
          date: picked.date,
          timeSlotIds: [...swapLesson.slotIds].sort(),
        }
      : null;
  const swapCount = swapChoice?.timeSlotIds.length ?? 0;
  const swapShapeOk = swapCount > 0 && swapCount <= originalCount;
  const swapValidation = useDraftCheck(
    swapping && swapChoice && swapShapeOk && view !== 'teacher'
      ? { ...check, classSwap: swapChoice }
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
    swapTeacher && picked
      ? {
          requesterId,
          requesterName,
          substituteId: swapTeacher.id,
          substituteName: swapTeacher.name,
          date: lesson.date,
          timeSlots: lesson.timeSlots,
          subjectName: lesson.subjectName,
          className: lesson.className,
          classSwap: {
            offeringId: picked.offeringId,
            subjectName: picked.subjectName,
            date: picked.date,
            timeSlots: picked.timeSlots.filter((slot) => swapLesson.slotIds.includes(slot.id)),
          },
        }
      : null;

  const use = () => {
    if (choice?.kind === 'substitute' || choice?.kind === 'later') onUse(choice);
    else if (swapping && swapTeacher && swapChoice && picked) {
      onUse({
        kind: 'swap',
        teacherName: swapTeacher.name,
        choice: swapChoice,
        lesson: {
          date: picked.date,
          subjectName: picked.subjectName,
          timeSlots: picked.timeSlots.filter((slot) => swapLesson.slotIds.includes(slot.id)),
        },
      });
    }
  };
  const action: EditorAction = !swapping
    ? { label: texts.useHere, enabled: choice !== null, onPress: use }
    : view === 'teacher'
      ? { label: texts.continue, enabled: swapTeacher !== null, onPress: () => onView('lesson') }
      : view === 'lesson'
        ? { label: texts.continue, enabled: swapReady, onPress: () => onView('summary') }
        : { label: texts.useHere, enabled: swapSource !== null, onPress: use };

  const header = (
    <>
      <View style={styles.lesson}>
        <AppText variant="bodyStrong">{`${formatCardDay(lesson.date)} · ${lessonHeadline(lesson)}`}</AppText>
        <AppText variant="bodySm" tone="secondary">
          {lessonSubline(lesson)}
        </AppText>
      </View>
      <AppText variant="labelMd">{texts.modeTitle}</AppText>
      <ChoiceCard
        testID="leave-mode-activity"
        icon={ClipboardList}
        title={substitutionTypeLabel.ACTIVITY_APPLICATION}
        text={t.newSubstitution.activityText}
        selected={!swapping}
        onPress={() => {
          if (!swapping) return;
          setChoice(null);
          onView('teacher');
        }}
      />
      <ChoiceCard
        testID="leave-mode-swap"
        icon={ArrowLeftRight}
        title={substitutionTypeLabel.CLASS_SWAP}
        text={t.newSubstitution.swapText}
        selected={swapping}
        onPress={() => {
          setChoice({ kind: 'swap' });
          onView('teacher');
        }}
      />
      <AppText variant="bodySm" tone="secondary">
        {texts.swapNote}
      </AppText>
    </>
  );

  let body;
  if (!swapping) {
    body = (
      <>
        <AppText variant="labelMd">{texts.substituteTitle}</AppText>
        <CandidatePicker
          candidates={candidates}
          online={online}
          selectedId={choice?.kind === 'substitute' ? choice.id : null}
          onSelect={(person) => setChoice({ kind: 'substitute', id: person.id, name: person.name })}
        />
        <LaterRow
          title={texts.laterTitle}
          text={texts.laterText}
          selected={choice?.kind === 'later'}
          onPress={() => setChoice({ kind: 'later' })}
        />
      </>
    );
  } else if (view === 'teacher' || !swapTeacher) {
    body = (
      <SwapTeacherView
        className={lesson.className}
        candidates={swapCandidates}
        online={online}
        selectedId={swapTeacher?.id ?? null}
        onSelect={(person) => {
          if (person.id !== swapTeacher?.id) setSwapLesson({ picked: null, slotIds: [] });
          setSwapTeacher({ id: person.id, name: person.name });
        }}
        onBack={() => setChoice(null)}
      />
    );
  } else if (view === 'lesson' || !swapSource) {
    body = (
      <>
        <AppText variant="bodySm" tone="secondary">
          {(otherName ? texts.swapOutsideOther : texts.swapOutsideSelf)(
            formatDayMonth(from),
            formatDayMonth(to),
          )}
        </AppText>
        <SwapLessonView
          teacherName={swapTeacher.name}
          className={lesson.className}
          originalDate={lesson.date}
          originalCount={originalCount}
          lessons={swapTeacherLessons}
          options={swapOptions}
          empty={
            swapAll.length > 0
              ? {
                  title: texts.swapInsideTitle(
                    swapTeacher.name,
                    lesson.className,
                    formatDayMonth(addDaysTo(lesson.date, 27)),
                  ),
                  description: texts.swapInsideText,
                }
              : undefined
          }
          chosen={
            swapOptions.find(
              (option) => option.date === picked?.date && option.offeringId === picked?.offeringId,
            ) ?? null
          }
          slotIds={swapLesson.slotIds}
          problems={swapProblems}
          teacherProblems={swapTeacherProblems}
          onPick={(option) =>
            setSwapLesson({
              picked: {
                date: option.date,
                offeringId: option.offeringId,
                subjectName: option.subjectName,
                timeSlots: option.timeSlots,
              },
              slotIds:
                option.timeSlots.length > originalCount
                  ? []
                  : option.timeSlots.map((slot) => slot.id),
            })
          }
          onToggle={(id) =>
            setSwapLesson((current) => ({
              ...current,
              slotIds: current.slotIds.includes(id)
                ? current.slotIds.filter((slotId) => slotId !== id)
                : [...current.slotIds, id],
            }))
          }
          onOtherLesson={() => setSwapLesson({ picked: null, slotIds: [] })}
          onOtherTeacher={() => onView('teacher')}
        />
      </>
    );
  } else {
    body = (
      <SwapCheckView source={swapSource} meId={meId} onChangeLesson={() => onView('lesson')} />
    );
  }

  return (
    <>
      {banner}
      <KeyboardAwareScrollView
        bottomOffset={footer.bottomOffset}
        contentContainerStyle={styles.content}
        keyboardShouldPersistTaps="handled"
      >
        {header}
        {body}
      </KeyboardAwareScrollView>
      <KeyboardStickyView style={styles.footer} offset={footer.offset} onLayout={footer.onLayout}>
        <View style={styles.flex}>
          <Button
            testID="leave-editor-use"
            label={action.label}
            disabled={!action.enabled}
            onPress={action.onPress}
          />
        </View>
      </KeyboardStickyView>
    </>
  );
}

const styles = StyleSheet.create({
  content: { padding: theme.space[4], paddingBottom: theme.space[6], gap: theme.space[4] },
  footer: {
    flexDirection: 'row',
    paddingVertical: theme.space[3],
    paddingHorizontal: theme.space[4],
    backgroundColor: theme.color.bg.surface,
    borderTopWidth: 1,
    borderTopColor: theme.color.border.subtle,
  },
  flex: { flex: 1 },
  lesson: {
    gap: 2,
    padding: theme.space[3],
    borderRadius: theme.radius.md,
    backgroundColor: theme.color.bg.surfacePressed,
  },
});
