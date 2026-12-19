import ArrowLeftRight from 'lucide-react-native/icons/arrow-left-right';
import Ban from 'lucide-react-native/icons/ban';
import ClipboardList from 'lucide-react-native/icons/clipboard-list';
import Hourglass from 'lucide-react-native/icons/hourglass';
import type { LucideIcon } from 'lucide-react-native';
import PartyPopper from 'lucide-react-native/icons/party-popper';
import UserIcon from 'lucide-react-native/icons/user';
import UserSearch from 'lucide-react-native/icons/user-search';
import { Pressable, StyleSheet, View } from 'react-native';

import type { CalendarEvent } from '@/domain/models/academic';
import type { LeaveLesson, LessonDecision } from '@/domain/models/leave';
import { lessonKey, lessonsByDay, type LessonDecisions } from '@/domain/policies/leave';
import { AppText, Button } from '@/presentation/components';
import { formatCardDay, formatDayMonth } from '@/presentation/format/date-time';
import { useSubstitution } from '@/presentation/hooks/useSubstitution';
import { statusLabel, substitutionTypeLabel, t } from '@/presentation/i18n';
import { timeRanges } from '@/presentation/screens/substitution-form/substitution-form';
import { theme } from '@/presentation/theme';

import { dayRange, lessonHeadline, lessonSubline, saturdayWeekday } from './leave-format';

const texts = t.leave;

export interface ReviewStepProps {
  lessons: LeaveLesson[];
  outside: LeaveLesson[];
  skipped: CalendarEvent[];
  saturdays: CalendarEvent[];
  decisions: LessonDecisions;
  missing: number;
  onEdit: (lesson: LeaveLesson) => void;
  onLaterAll: () => void;
  onOpenSubstitution: (id: string) => void;
}

export function ReviewStep({
  lessons,
  outside,
  skipped,
  saturdays,
  decisions,
  missing,
  onEdit,
  onLaterAll,
  onOpenSubstitution,
}: ReviewStepProps) {
  const days = lessonsByDay([...lessons, ...outside]);
  return (
    <>
      <AppText variant="titleMd" accessibilityRole="header">
        {texts.reviewTitle}
      </AppText>
      <AppText variant="bodySm" tone="secondary">
        {texts.reviewText}
      </AppText>
      {missing > 0 ? (
        <Button
          testID="leave-later-all"
          variant="secondary"
          icon={<Hourglass size={theme.size.icon.md} color={theme.color.text.primary} />}
          label={missing === lessons.length ? texts.laterAll(missing) : texts.laterRest(missing)}
          onPress={onLaterAll}
        />
      ) : null}
      {skipped.map((event) => (
        <View key={event.id} style={styles.calendarLine}>
          <PartyPopper size={16} color={theme.color.feedback.warning.fg} />
          <AppText variant="bodySm" style={[styles.flex, styles.warningText]}>
            {texts.noLessonsDay(
              dayRange(event.startDate, event.endDate),
              texts.closedKind[event.type] ?? '',
              event.description,
            )}
          </AppText>
        </View>
      ))}
      {days.map((day) => {
        const saturday = saturdays.find((event) => event.startDate === day.date);
        return (
          <View key={day.date} style={styles.day}>
            <View style={styles.dayHeader} accessibilityRole="header">
              <AppText variant="overline" tone="secondary">
                {t.week.dayHeader(dayName(day.date), formatDayMonth(day.date))}
              </AppText>
              {saturday ? (
                <AppText variant="caption" style={styles.warningText}>
                  {`· ${texts.saturdayDay(saturdayWeekday(saturday))}`}
                </AppText>
              ) : null}
            </View>
            {day.lessons.map((lesson) =>
              lesson.openSubstitutionId ? (
                <OutsideCard
                  key={lessonKey(lesson)}
                  lesson={lesson}
                  substitutionId={lesson.openSubstitutionId}
                  onOpen={onOpenSubstitution}
                />
              ) : (
                <LessonCard
                  key={lessonKey(lesson)}
                  lesson={lesson}
                  decision={decisions[lessonKey(lesson)] ?? null}
                  onEdit={() => onEdit(lesson)}
                />
              ),
            )}
          </View>
        );
      })}
    </>
  );
}

const dayName = (date: string) => t.week.weekdayNames[new Date(`${date}T12:00:00Z`).getUTCDay()]!;

function LessonCard({
  lesson,
  decision,
  onEdit,
}: {
  lesson: LeaveLesson;
  decision: LessonDecision | null;
  onEdit: () => void;
}) {
  const swap = decision?.kind === 'swap';
  const person: { icon: LucideIcon; title: string; note?: string; pending?: boolean } = !decision
    ? { icon: UserSearch, title: texts.substitutePending, pending: true }
    : decision.kind === 'substitute'
      ? { icon: UserIcon, title: decision.name }
      : decision.kind === 'later'
        ? { icon: Hourglass, title: texts.laterTitle, note: texts.laterNote }
        : {
            icon: UserIcon,
            title: decision.teacherName,
            note: texts.swapLesson(
              `${formatCardDay(decision.lesson.date)} · ${timeRanges(decision.lesson.timeSlots)} · ${
                decision.lesson.subjectName
              }`,
            ),
          };
  const action = decision ? texts.change : texts.choose;
  const when = `${formatCardDay(lesson.date)}, ${timeRanges(lesson.timeSlots)}`;
  return (
    <View style={styles.card} testID={`leave-lesson-${lessonKey(lesson)}`}>
      <View style={styles.texts}>
        <AppText variant="bodyStrong">{lessonHeadline(lesson)}</AppText>
        <AppText variant="bodySm" tone="secondary">
          {lessonSubline(lesson)}
        </AppText>
      </View>
      <View style={styles.divider} />
      <View style={styles.mode}>
        {swap ? (
          <ArrowLeftRight size={18} color={theme.color.text.secondary} />
        ) : (
          <ClipboardList size={18} color={theme.color.text.secondary} />
        )}
        <AppText variant="bodySm" tone="secondary">
          {swap ? substitutionTypeLabel.CLASS_SWAP : substitutionTypeLabel.ACTIVITY_APPLICATION}
        </AppText>
      </View>
      <View style={styles.person}>
        <person.icon size={theme.size.icon.md} color={theme.color.text.secondary} />
        <View style={styles.flex}>
          <AppText
            variant={person.pending ? 'bodyMd' : 'bodyStrong'}
            tone={person.pending ? 'secondary' : 'primary'}
            style={person.pending ? styles.italic : null}
          >
            {person.title}
          </AppText>
          {person.note ? (
            <AppText variant="bodySm" tone="secondary">
              {person.note}
            </AppText>
          ) : null}
        </View>
        <Pressable
          testID="leave-lesson-edit"
          accessibilityRole="button"
          accessibilityLabel={`${action}: ${when}`}
          hitSlop={12}
          onPress={onEdit}
        >
          <AppText variant="labelMd" tone="link">
            {action}
          </AppText>
        </Pressable>
      </View>
    </View>
  );
}

function OutsideCard({
  lesson,
  substitutionId,
  onOpen,
}: {
  lesson: LeaveLesson;
  substitutionId: string;
  onOpen: (id: string) => void;
}) {
  const { state } = useSubstitution(substitutionId);
  const open = state.status === 'ready' ? state.substitution : null;
  return (
    <View style={[styles.card, styles.outside]} testID="leave-lesson-outside">
      <View style={styles.texts}>
        <AppText variant="bodyStrong" tone="secondary">
          {lessonHeadline(lesson)}
        </AppText>
        <AppText variant="bodySm" tone="secondary">
          {lessonSubline(lesson)}
        </AppText>
      </View>
      <View style={styles.pill}>
        <Ban size={14} color={theme.color.text.secondary} />
        <AppText variant="labelSm" tone="secondary">
          {texts.outsideTag}
        </AppText>
      </View>
      {open ? (
        <AppText variant="bodySm" tone="secondary">
          {texts.outsideText(statusLabel[open.status], open.substituteName)}
        </AppText>
      ) : null}
      <Pressable
        accessibilityRole="link"
        hitSlop={12}
        onPress={() => onOpen(substitutionId)}
        style={styles.link}
      >
        <AppText variant="labelMd" tone="link" style={styles.underline}>
          {texts.seeSubstitution}
        </AppText>
      </Pressable>
    </View>
  );
}

const styles = StyleSheet.create({
  flex: { flex: 1 },
  warningText: { color: theme.color.feedback.warning.fg },
  calendarLine: { flexDirection: 'row', alignItems: 'center', gap: theme.space[2] },
  day: { gap: theme.space[2] },
  dayHeader: {
    flexDirection: 'row',
    alignItems: 'center',
    flexWrap: 'wrap',
    gap: theme.space[1],
    paddingTop: theme.space[2],
  },
  card: {
    gap: theme.space[3],
    padding: theme.space[4],
    borderRadius: theme.radius.lg,
    borderWidth: 1,
    borderColor: theme.color.border.subtle,
    backgroundColor: theme.color.bg.surface,
  },
  outside: { backgroundColor: theme.color.bg.canvas },
  texts: { gap: 2 },
  divider: { height: 1, backgroundColor: theme.color.border.subtle },
  mode: { flexDirection: 'row', alignItems: 'center', gap: theme.space[2] },
  person: { flexDirection: 'row', alignItems: 'center', gap: theme.space[2] },
  italic: { fontStyle: 'italic' },
  pill: {
    alignSelf: 'flex-start',
    flexDirection: 'row',
    alignItems: 'center',
    gap: 6,
    paddingVertical: theme.space[1],
    paddingLeft: theme.space[2],
    paddingRight: 10,
    borderRadius: theme.radius.pill,
    backgroundColor: theme.color.bg.surfacePressed,
  },
  link: { alignSelf: 'flex-start' },
  underline: { textDecorationLine: 'underline' },
});
