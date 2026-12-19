import { useState } from 'react';
import { ScrollView, StyleSheet, View } from 'react-native';

import { SubstitutionStatus, SubstitutionType } from '@/domain/enums';
import { shortcutRange, type RangeShortcut } from '@/domain/policies/history-range';
import { NO_FILTERS, type SubstitutionFilters } from '@/domain/policies/substitution-filters';
import { monthOf } from '@/domain/time/month-grid';
import {
  AppText,
  Banner,
  BottomSheet,
  Button,
  DateField,
  FilterChips,
  SelectField,
  SwitchRow,
  ToggleChips,
  type SheetOption,
} from '@/presentation/components';
import { useLiveList } from '@/presentation/hooks/useLiveList';
import { statusLabel, substitutionTypeLabel, t } from '@/presentation/i18n';
import { useRepositories } from '@/presentation/session/RepositoriesContext';
import { theme } from '@/presentation/theme';

const texts = t.filters;

export interface FilterLabels {
  teacher?: string;
  course?: string;
  class?: string;
  subject?: string;
}

const ALL = '';

const named = (item: { name: string; isActive: boolean }) =>
  item.isActive ? item.name : texts.inactive(item.name);
const byLabel = (a: SheetOption<string>, b: SheetOption<string>) =>
  a.label.localeCompare(b.label, 'pt-BR');
export const labelOf = (options: readonly SheetOption<string>[], id: string | null) =>
  options.find((option) => option.value === id)?.label;
const items = <T,>(list: { state: { status: string; items?: T[] } }): T[] =>
  list.state.status === 'ready' ? (list.state.items ?? []) : [];

export function useTeacherOptions() {
  const { teacherDirectory } = useRepositories();
  const list = useLiveList(teacherDirectory, true);
  const options = (list.state.status === 'ready' ? list.state.items : [])
    .map((teacher) => ({ value: teacher.id, label: named(teacher), description: teacher.email }))
    .sort(byLabel);
  return { list, options };
}

export function TeacherSelect({
  teachers,
  value,
  onChange,
  testID,
}: {
  teachers: ReturnType<typeof useTeacherOptions>;
  value: string | null;
  onChange: (teacherId: string | null) => void;
  testID: string;
}) {
  return (
    <Select
      testID={testID}
      label={texts.teacher}
      all={texts.allTeachers}
      options={teachers.options}
      value={value}
      loading={teachers.list.state.status === 'loading'}
      onChange={onChange}
      search
    />
  );
}

export function Select({
  testID,
  label,
  all,
  options,
  value,
  loading,
  onChange,
  disabled = false,
  helper = null,
  search = false,
}: {
  testID: string;
  label: string;
  all: string;
  options: SheetOption<string>[];
  value: string | null;
  loading: boolean;
  onChange: (id: string | null) => void;
  disabled?: boolean;
  helper?: string | null;
  search?: boolean;
}) {
  return (
    <SelectField
      testID={testID}
      label={label}
      value={value ?? ALL}
      valueLabel={labelOf(options, value) ?? null}
      placeholder={loading ? texts.loading : all}
      options={[{ value: ALL, label: all }, ...options]}
      onChange={(picked) => onChange(picked === ALL ? null : picked)}
      disabled={loading || disabled}
      helper={helper}
      search={
        search ? { label: texts.searchTeacher, clearLabel: t.catalog.clearSearch } : undefined
      }
      closeLabel={t.actions.close}
      emptyText={texts.noOptions}
    />
  );
}

type Scope = Pick<SubstitutionFilters, 'courseId' | 'classId' | 'subjectId'>;

export function useScopeOptions(courseId: string | null, classId: string | null) {
  const repositories = useRepositories();
  const courseList = useLiveList(repositories.courses, true);
  const classList = useLiveList(repositories.classes, true);
  const offeringList = useLiveList(repositories.offerings, true);
  const courses = items(courseList)
    .map((course) => ({ value: course.id, label: named(course) }))
    .sort(byLabel);
  const classes = items(classList)
    .filter((item) => item.courseId === courseId)
    .map((item) => ({ value: item.id, label: named(item) }))
    .sort(byLabel);
  const subjects = [
    ...new Map(
      items(offeringList)
        .filter(
          (offering) =>
            offering.courseId === courseId && (classId === null || offering.classId === classId),
        )
        .map((offering) => [offering.subjectId, offering.subjectName]),
    ),
  ]
    .map(([id, name]) => ({ value: id, label: name }))
    .sort(byLabel);
  return {
    courses,
    classes,
    subjects,
    loading: {
      courses: courseList.state.status === 'loading',
      classes: classList.state.status === 'loading',
      subjects: offeringList.state.status === 'loading',
    },
    lists: [courseList, classList, offeringList],
  };
}

export function ScopeSelects({
  options,
  value,
  onChange,
}: {
  options: ReturnType<typeof useScopeOptions>;
  value: Scope;
  onChange: (patch: Scope) => void;
}) {
  return (
    <>
      <Select
        testID="filter-course"
        label={texts.course}
        all={texts.allCourses}
        options={options.courses}
        value={value.courseId}
        loading={options.loading.courses}
        onChange={(courseId) => onChange({ courseId, classId: null, subjectId: null })}
      />
      <Select
        testID="filter-class"
        label={texts.class}
        all={texts.allClasses}
        options={options.classes}
        value={value.classId}
        loading={options.loading.classes}
        onChange={(classId) => onChange({ ...value, classId, subjectId: null })}
        disabled={value.courseId === null}
        helper={value.courseId === null ? texts.pickCourseFirst : null}
      />
      <Select
        testID="filter-subject"
        label={texts.subject}
        all={texts.allSubjects}
        options={options.subjects}
        value={value.subjectId}
        loading={options.loading.subjects}
        onChange={(subjectId) => onChange({ ...value, subjectId })}
        disabled={value.courseId === null}
        helper={value.courseId === null ? texts.pickCourseFirst : null}
      />
    </>
  );
}

const SHORTCUTS: { kind: RangeShortcut; label: string }[] = [
  { kind: 'week', label: texts.thisWeek },
  { kind: 'month', label: texts.thisMonth },
  { kind: 'semester', label: texts.thisSemester },
  { kind: 'last30', label: texts.last30 },
];

export function FiltersSheet({
  value,
  scope,
  isAdmin,
  today,
  defaults = NO_FILTERS,
  onApply,
  onClose,
}: {
  value: SubstitutionFilters;
  scope: 'week' | 'history';
  isAdmin: boolean;
  today: string;
  defaults?: SubstitutionFilters;
  onApply: (filters: SubstitutionFilters, labels: FilterLabels) => void;
  onClose: () => void;
}) {
  const repositories = useRepositories();
  const teachers = useTeacherOptions();
  const termList = useLiveList(repositories.academicTerms, scope === 'history');
  const [draft, setDraft] = useState(value);
  const scopeOptions = useScopeOptions(draft.courseId, draft.classId);
  const { courses, classes, subjects } = scopeOptions;
  const lists = [teachers.list, ...scopeOptions.lists];
  const [custom, setCustom] = useState(false);
  const change = (patch: Partial<SubstitutionFilters>) =>
    setDraft((current) => ({ ...current, ...patch }));

  const statuses = Object.values(SubstitutionStatus)
    .filter((status) => scope === 'history' || status !== 'CANCELLED')
    .map((status) => ({ value: status, label: statusLabel[status] }));
  const types = Object.values(SubstitutionType).map((type) => ({
    value: type,
    label: substitutionTypeLabel[type],
  }));

  const shortcuts = SHORTCUTS.flatMap((shortcut) => {
    const range = shortcutRange(shortcut.kind, today, items(termList));
    return range ? [{ ...shortcut, range }] : [];
  });
  const matched = shortcuts.find(
    ({ range }) => range.dateFrom === draft.dateFrom && range.dateTo === draft.dateTo,
  );
  const hasRange = draft.dateFrom !== null || draft.dateTo !== null;
  const rangeKind = custom ? 'custom' : (matched?.kind ?? (hasRange ? 'custom' : ''));
  const rangeError =
    draft.dateFrom && draft.dateTo && draft.dateFrom > draft.dateTo ? texts.rangeError : null;
  const dateField = (which: 'dateFrom' | 'dateTo') => (
    <View style={styles.flex}>
      <DateField
        short
        testID={which === 'dateFrom' ? 'filter-from' : 'filter-to'}
        label={which === 'dateFrom' ? texts.from : texts.to}
        value={draft[which]}
        placeholder={texts.datePlaceholder}
        onChange={(date) => change({ [which]: date })}
        initialMonth={monthOf(draft[which] ?? today)}
        today={today}
        texts={t.calendarSheet}
        error={which === 'dateTo' ? rangeError : null}
      />
    </View>
  );

  return (
    <BottomSheet
      visible
      title={scope === 'week' ? texts.weekTitle : texts.title}
      onClose={onClose}
      closeLabel={t.actions.close}
      footer={
        <View style={styles.footer}>
          <View style={styles.flex}>
            <Button
              testID="filters-clear"
              variant="secondary"
              label={texts.clear}
              onPress={() => {
                setDraft(defaults);
                setCustom(false);
              }}
            />
          </View>
          <View style={styles.flex}>
            <Button
              testID="filters-apply"
              label={texts.apply}
              disabled={rangeError !== null}
              onPress={() =>
                onApply(draft, {
                  teacher: labelOf(teachers.options, draft.teacherId),
                  course: labelOf(courses, draft.courseId),
                  class: labelOf(classes, draft.classId),
                  subject: labelOf(subjects, draft.subjectId),
                })
              }
            />
          </View>
        </View>
      }
    >
      <ScrollView keyboardShouldPersistTaps="handled" contentContainerStyle={styles.content}>
        {lists.some((list) => list.state.status === 'error') ? (
          <Banner
            kind="error"
            text={texts.optionsError}
            action={{ label: t.states.retry, onPress: () => lists.forEach((list) => list.retry()) }}
          />
        ) : null}
        {scope === 'history' ? (
          <View style={styles.group}>
            <AppText variant="labelMd">{texts.range}</AppText>
            <FilterChips<RangeShortcut | 'custom' | ''>
              label={texts.range}
              options={[
                ...shortcuts.map(({ kind, label }) => ({ value: kind, label })),
                { value: 'custom', label: texts.custom },
              ]}
              value={rangeKind}
              onChange={(kind) => {
                setCustom(kind === 'custom');
                const range = shortcuts.find((shortcut) => shortcut.kind === kind)?.range;
                if (range) change(range);
              }}
            />
            {rangeKind === 'custom' ? (
              <View style={styles.dates}>
                {dateField('dateFrom')}
                {dateField('dateTo')}
              </View>
            ) : null}
          </View>
        ) : null}
        <TeacherSelect
          testID="filter-teacher"
          teachers={teachers}
          value={draft.teacherId}
          onChange={(teacherId) => change({ teacherId })}
        />
        <ScopeSelects options={scopeOptions} value={draft} onChange={change} />
        <View style={styles.group}>
          <AppText variant="labelMd">{scope === 'week' ? texts.statusWeek : texts.status}</AppText>
          <ToggleChips
            label={texts.status}
            options={statuses}
            values={draft.statuses}
            onToggle={(status) =>
              change({
                statuses: draft.statuses.includes(status)
                  ? draft.statuses.filter((item) => item !== status)
                  : [...draft.statuses, status],
              })
            }
          />
          {scope === 'week' ? (
            <AppText variant="bodySm" tone="secondary">
              {texts.cancelledOut}
            </AppText>
          ) : null}
        </View>
        <View style={styles.group}>
          <AppText variant="labelMd">{texts.type}</AppText>
          <ToggleChips
            label={texts.type}
            options={types}
            values={draft.type ? [draft.type] : []}
            onToggle={(type) => change({ type: draft.type === type ? null : type })}
          />
        </View>
        <SwitchRow
          testID="filter-review"
          label={texts.reviewOnly}
          description={texts.reviewOnlyText}
          value={draft.reviewOnly}
          onValueChange={(reviewOnly) => change({ reviewOnly })}
        />
        {isAdmin ? (
          <SwitchRow
            testID="filter-overdue"
            label={texts.overdueOnly}
            description={texts.overdueOnlyText}
            value={draft.overdueOnly}
            onValueChange={(overdueOnly) => change({ overdueOnly })}
          />
        ) : null}
      </ScrollView>
    </BottomSheet>
  );
}

const styles = StyleSheet.create({
  content: { gap: theme.space[4], paddingBottom: theme.space[4] },
  group: { gap: theme.space[2] },
  dates: { flexDirection: 'row', gap: theme.space[3] },
  footer: { flexDirection: 'row', gap: theme.space[3] },
  flex: { flex: 1 },
});
