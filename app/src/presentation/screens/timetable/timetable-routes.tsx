import { Stack, useLocalSearchParams, useRouter } from 'expo-router';
import { useEffect, useRef, useState } from 'react';

import type { CatalogItem } from '@/domain/models/academic';
import type { LiveListState } from '@/presentation/hooks/useLiveList';
import { monthOf, todayIn } from '@/domain/time/month-grid';
import {
  DateField,
  HeaderTextButton,
  SelectField,
  StateScreen,
  useToast,
} from '@/presentation/components';
import { byText } from '@/presentation/format/text-search';
import { useLiveList } from '@/presentation/hooks/useLiveList';
import { shiftLabel, t } from '@/presentation/i18n';
import { canAccessManagement } from '@/presentation/navigation/guards';
import { CatalogFormScreen } from '@/presentation/screens/catalog/CatalogFormScreen';
import { useHighlight } from '@/presentation/screens/catalog/routes';
import {
  useCatalogFormModel,
  type CatalogFormModel,
} from '@/presentation/screens/catalog/useCatalogFormModel';
import { NoPermissionScreen } from '@/presentation/screens/users/routes';
import { useRepositories } from '@/presentation/session/RepositoriesContext';
import { useMe, useSessionService } from '@/presentation/session/SessionContext';
import { flaggedHistory, importRoute } from '@/presentation/navigation/routes';
import { useIsOnline } from '@/services/connectivity';

import { TimetableScreen, type TimetableBy, type TimetableScreenProps } from './TimetableScreen';
import { lessonSections, lessonSpec, WEEKDAY_ORDER, type LessonValues } from './timetable';

function itemsOf<T>(state: LiveListState<T>): T[] {
  return state.status === 'ready' ? state.items : [];
}

function combined(...states: LiveListState<unknown>[]): TimetableScreenProps['status'] {
  const failed = states.find((state) => state.status === 'error');
  if (failed?.status === 'error') return failed;
  return states.every((state) => state.status === 'ready')
    ? { status: 'ready' }
    : { status: 'loading' };
}

export function TimetableRoute() {
  const me = useMe();
  const router = useRouter();
  const online = useIsOnline();
  const allowed = canAccessManagement(me);
  const repos = useRepositories();
  const lessons = useLiveList(repos.teachingSchedules, allowed);
  const offerings = useLiveList(repos.offerings, allowed);
  const teachers = useLiveList(repos.teacherDirectory, allowed);
  const slots = useLiveList(repos.timeSlots, allowed);
  const classes = useLiveList(repos.classes, allowed);
  const params = useLocalSearchParams<{ by?: string; id?: string }>();
  const highlightId = useHighlight();
  const [showInactive, setShowInactive] = useState(false);
  if (!allowed) return <NoPermissionScreen />;

  const by: TimetableBy = params.by === 'teacher' ? 'teacher' : 'class';
  const selectedId = params.id ?? null;
  const refs = {
    offerings: itemsOf(offerings.state),
    teachers: itemsOf(teachers.state),
    slots: itemsOf(slots.state),
  };
  const options =
    by === 'class'
      ? itemsOf(classes.state)
          .filter((item) => item.isActive)
          .sort(byText((item) => item.name))
          .map((item) => ({ value: item.id, label: item.name, description: item.courseName }))
      : refs.teachers
          .filter((teacher) => teacher.isActive)
          .sort(byText((teacher) => teacher.name))
          .map((teacher) => ({
            value: teacher.id,
            label: teacher.name,
            description: teacher.email,
          }));
  const sectionsFor = (inactive: boolean) =>
    lessonSections(itemsOf(lessons.state), by, selectedId, refs, inactive);
  const sections = sectionsFor(showInactive);
  const total = sectionsFor(true).reduce((sum, section) => sum + section.rows.length, 0);
  const openNew = () =>
    router.push({
      pathname: '/management/timetable/new',
      params: selectedId ? { by, id: selectedId } : {},
    });
  const retry = () => {
    lessons.retry();
    offerings.retry();
    teachers.retry();
    slots.retry();
    classes.retry();
  };

  return (
    <>
      <Stack.Screen
        options={{
          headerRight: () => (
            <HeaderTextButton
              label={`+ ${t.timetable.add}`}
              accessibilityLabel={t.timetable.addLong}
              onPress={openNew}
              disabled={!online}
            />
          ),
        }}
      />
      <TimetableScreen
        status={combined(
          lessons.state,
          offerings.state,
          teachers.state,
          slots.state,
          classes.state,
        )}
        by={by}
        onByChange={(next) => router.setParams({ by: next, id: undefined })}
        options={options}
        selectedId={selectedId}
        onSelect={(id) => router.setParams({ id })}
        sections={sections}
        total={total}
        showInactive={showInactive}
        onShowInactiveChange={setShowInactive}
        offline={!online}
        highlightId={highlightId}
        onOpen={(id) => router.push({ pathname: '/management/timetable/[id]', params: { id } })}
        onAdd={openNew}
        onRetry={retry}
        onImport={
          lessons.state.status === 'ready' && lessons.state.items.length === 0
            ? () => router.push(importRoute('TEACHING_SCHEDULES'))
            : null
        }
      />
    </>
  );
}

function LessonFields({
  model,
  mode,
}: {
  model: CatalogFormModel<CatalogItem, LessonValues>;
  mode: 'create' | 'edit';
}) {
  const { values, errors } = model;
  const repos = useRepositories();
  const lists = {
    teachers: useLiveList(repos.teacherDirectory, true),
    courses: useLiveList(repos.courses, true),
    classes: useLiveList(repos.classes, true),
    subjects: useLiveList(repos.subjects, true),
    offerings: useLiveList(repos.offerings, true),
    slots: useLiveList(repos.timeSlots, true),
  };
  const locked = mode === 'edit';
  const activeSubjects = new Set(
    itemsOf(lists.subjects.state)
      .filter((subject) => subject.isActive)
      .map((subject) => subject.id),
  );
  const keep = <T extends { id: string; isActive: boolean }>(item: T, chosen: string | null) =>
    item.isActive || (locked && item.id === chosen);
  const teacherOptions = itemsOf(lists.teachers.state)
    .filter((teacher) => keep(teacher, values.teacherId))
    .sort(byText((teacher) => teacher.name))
    .map((teacher) => ({ value: teacher.id, label: teacher.name, description: teacher.email }));
  const courseOptions = itemsOf(lists.courses.state)
    .filter((course) => keep(course, values.courseId))
    .sort(byText((course) => course.name))
    .map((course) => ({ value: course.id, label: course.name, description: course.acronym }));
  const classOptions = itemsOf(lists.classes.state)
    .filter((item) => item.courseId === values.courseId && keep(item, values.classId))
    .sort(byText((item) => item.name))
    .map((item) => ({ value: item.id, label: item.name, description: String(item.year) }));
  const offeringOptions = itemsOf(lists.offerings.state)
    .filter(
      (offering) =>
        offering.classId === values.classId &&
        (locked
          ? offering.id === values.offeringId
          : keep(offering, null) && activeSubjects.has(offering.subjectId)),
    )
    .sort(byText((offering) => offering.subjectName))
    .map((offering) => ({ value: offering.id, label: offering.subjectName }));
  const slotOptions = itemsOf(lists.slots.state)
    .filter((slot) => keep(slot, values.timeSlotId))
    .sort((a, b) => a.startTime.localeCompare(b.startTime))
    .map((slot) => ({
      value: slot.id,
      label: slot.name,
      description: `${shiftLabel[slot.shift]} · ${slot.startTime}–${slot.endTime}`,
    }));
  const weekdayOptions = WEEKDAY_ORDER.slice(0, 5).map((weekday) => ({
    value: weekday,
    label: t.timetable.weekdayTitle[weekday],
  }));
  if (values.weekday && !weekdayOptions.some((option) => option.value === values.weekday)) {
    weekdayOptions.push({ value: values.weekday, label: t.timetable.weekdayTitle[values.weekday] });
  }
  const labelOf = (options: readonly { value: string; label: string }[], id: string | null) =>
    options.find((option) => option.value === id)?.label ?? null;
  const search = { label: t.catalog.filterLabel, clearLabel: t.catalog.clearSearch };
  const today = todayIn();
  const sheet = { today, texts: t.calendarSheet, placeholder: t.calendarSheet.placeholder };
  const clearable = (field: 'validFrom' | 'validUntil') => ({
    label: t.timetable.clearDate,
    onClear: () => model.setField(field, null),
  });

  return (
    <>
      <SelectField
        testID="lesson-teacher"
        label={t.timetable.teacherLabel}
        value={values.teacherId}
        valueLabel={labelOf(teacherOptions, values.teacherId)}
        placeholder={t.timetable.teacherPlaceholder}
        options={teacherOptions}
        onChange={(id) => model.setField('teacherId', id)}
        error={errors.teacherId}
        disabled={locked}
        closeLabel={t.catalog.close}
        emptyText={t.timetable.noTeachers}
        search={search}
      />
      <SelectField
        testID="lesson-course"
        label={t.timetable.courseLabel}
        value={values.courseId}
        valueLabel={labelOf(courseOptions, values.courseId)}
        placeholder={t.timetable.coursePlaceholder}
        options={courseOptions}
        onChange={(id) => {
          model.setField('courseId', id);
          model.setField('classId', null);
          model.setField('offeringId', null);
        }}
        error={errors.courseId}
        disabled={locked}
        closeLabel={t.catalog.close}
        emptyText={t.classes.noActiveCourses}
      />
      <SelectField
        testID="lesson-class"
        label={t.timetable.classLabel}
        value={values.classId}
        valueLabel={labelOf(classOptions, values.classId)}
        placeholder={values.courseId ? t.timetable.classPlaceholder : t.timetable.pickCourseFirst}
        options={classOptions}
        onChange={(id) => {
          model.setField('classId', id);
          model.setField('offeringId', null);
        }}
        error={errors.classId}
        disabled={locked || !values.courseId}
        closeLabel={t.catalog.close}
        emptyText={t.timetable.noClasses}
      />
      <SelectField
        testID="lesson-offering"
        label={t.timetable.subjectLabel}
        value={values.offeringId}
        valueLabel={labelOf(offeringOptions, values.offeringId)}
        placeholder={values.classId ? t.timetable.subjectPlaceholder : t.timetable.pickClassFirst}
        options={offeringOptions}
        onChange={(id) => model.setField('offeringId', id)}
        error={errors.offeringId}
        disabled={locked || !values.classId}
        closeLabel={t.catalog.close}
        emptyText={t.timetable.noOfferings}
        search={offeringOptions.length > 8 ? search : undefined}
      />
      <SelectField
        testID="lesson-weekday"
        label={t.timetable.weekdayLabel}
        value={values.weekday}
        valueLabel={labelOf(weekdayOptions, values.weekday)}
        placeholder={t.timetable.weekdayPlaceholder}
        options={weekdayOptions}
        onChange={(weekday) => model.setField('weekday', weekday as LessonValues['weekday'])}
        error={errors.weekday}
        disabled={locked}
        closeLabel={t.catalog.close}
        emptyText={t.timetable.noSlots}
      />
      <SelectField
        testID="lesson-slot"
        label={t.timetable.slotLabel}
        value={values.timeSlotId}
        valueLabel={labelOf(slotOptions, values.timeSlotId)}
        placeholder={t.timetable.slotPlaceholder}
        options={slotOptions}
        onChange={(id) => model.setField('timeSlotId', id)}
        error={errors.timeSlotId}
        disabled={locked}
        closeLabel={t.catalog.close}
        emptyText={t.timetable.noSlots}
      />
      <DateField
        {...sheet}
        testID="lesson-valid-from"
        label={t.timetable.validFromLabel}
        value={values.validFrom}
        initialMonth={monthOf(values.validFrom ?? today)}
        onChange={(date) => model.setField('validFrom', date)}
        error={errors.validFrom}
        helper={t.timetable.validHelp}
        clear={clearable('validFrom')}
      />
      <DateField
        {...sheet}
        testID="lesson-valid-until"
        label={t.timetable.validUntilLabel}
        value={values.validUntil}
        initialMonth={monthOf(values.validUntil ?? values.validFrom ?? today)}
        onChange={(date) => model.setField('validUntil', date)}
        error={errors.validUntil}
        clear={clearable('validUntil')}
      />
    </>
  );
}

function LessonFormRoute({ mode, id }: { mode: 'create' | 'edit'; id: string | null }) {
  const me = useMe();
  const router = useRouter();
  const showToast = useToast();
  const session = useSessionService();
  const online = useIsOnline();
  const allowed = canAccessManagement(me);
  const { teachingSchedules } = useRepositories();
  const { state, retry } = useLiveList(teachingSchedules, allowed);
  const classes = useLiveList(useRepositories().classes, allowed && mode === 'create');
  const params = useLocalSearchParams<{ by?: string; id?: string }>();
  const lessons = itemsOf(state);
  const item = id ? (lessons.find((lesson) => lesson.id === id) ?? null) : null;
  const from = params.by === 'teacher' ? { teacherId: params.id ?? null } : {};
  const spec = lessonSpec(mode === 'create' ? from : {});
  const model = useCatalogFormModel({
    mode,
    item,
    items: lessons,
    spec,
    repository: teachingSchedules,
    onDone: (toast, savedId) => {
      const back: { by: string; id: string } | null = item
        ? { by: 'class', id: item.classId }
        : params.by && params.id
          ? { by: params.by, id: params.id }
          : null;
      router.dismissTo({
        pathname: '/management/timetable',
        params: { ...back, ...(savedId ? { highlight: savedId } : {}) },
      });
      if (toast) showToast(toast);
    },
    onOpenExisting: () => undefined,
    onSessionError: (error) => session.handleApiError(error),
  });

  const fromClass =
    mode === 'create' && params.by === 'class' && classes.state.status === 'ready'
      ? (classes.state.items.find((c) => c.id === params.id) ?? null)
      : null;
  const started = useRef(false);
  useEffect(() => {
    if (!fromClass || started.current) return;
    started.current = true;
    model.setField('courseId', fromClass.courseId);
    model.setField('classId', fromClass.id);
  }, [fromClass]);

  if (!allowed) return <NoPermissionScreen />;
  if (mode === 'edit') {
    if (state.status === 'error') {
      return (
        <StateScreen
          kind="error"
          title={t.states.errorTitle}
          code={`ERR-TIMETABLE-${state.code}`}
          actionLabel={t.states.retry}
          onAction={retry}
        />
      );
    }
    if (state.status === 'ready' && !item) {
      return <StateScreen kind="empty" title={t.catalog.notFoundTitle} />;
    }
    if (!model.base) return <StateScreen kind="empty" title={t.states.loading} />;
  }

  return (
    <CatalogFormScreen
      mode={mode}
      model={model}
      name=""
      texts={t.timetable}
      offline={!online}
      onViewFlagged={() => router.navigate(flaggedHistory())}
    >
      <LessonFields model={model} mode={mode} />
    </CatalogFormScreen>
  );
}

export function NewLessonRoute() {
  return <LessonFormRoute mode="create" id={null} />;
}

export function EditLessonRoute() {
  const { id } = useLocalSearchParams<{ id: string }>();
  return <LessonFormRoute mode="edit" id={id ?? null} />;
}
