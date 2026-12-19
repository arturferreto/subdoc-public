import type { CatalogItem, Course, SchoolClass } from '@/domain/models/academic';
import { LIMITS } from '@/domain/validation/catalog-form';
import { StyleSheet, View } from 'react-native';

import type { Shift } from '@/domain/enums';
import { AppText, SegmentedControl, SelectField, TextField } from '@/presentation/components';
import { shiftLabel, t } from '@/presentation/i18n';
import { theme } from '@/presentation/theme';
import { byText } from '@/presentation/format/text-search';

import type { ClassValues, CourseValues, SubjectValues, TimeSlotValues } from './specs';
import type { CatalogFormModel } from './useCatalogFormModel';

export function CourseFields({ model }: { model: CatalogFormModel<CatalogItem, CourseValues> }) {
  return (
    <>
      <TextField
        testID="course-name"
        label={t.courses.nameLabel}
        value={model.values.name}
        onChangeText={(value) => model.setField('name', value)}
        error={model.errors.name}
        inputProps={{ autoCapitalize: 'sentences', maxLength: LIMITS.courseName }}
      />
      <TextField
        testID="course-acronym"
        label={t.courses.acronymLabel}
        value={model.values.acronym}
        onChangeText={(value) => model.setField('acronym', value)}
        error={model.errors.acronym}
        inputProps={{
          autoCapitalize: 'characters',
          autoCorrect: false,
          maxLength: LIMITS.courseAcronym,
        }}
      />
    </>
  );
}

export function SubjectFields({ model }: { model: CatalogFormModel<CatalogItem, SubjectValues> }) {
  return (
    <TextField
      testID="subject-name"
      label={t.subjects.nameLabel}
      value={model.values.name}
      onChangeText={(value) => model.setField('name', value)}
      error={model.errors.name}
      inputProps={{ autoCapitalize: 'sentences', maxLength: LIMITS.subjectName }}
    />
  );
}

type SemesterChoice = 'none' | '1' | '2';

export function ClassFields({
  model,
  mode,
  courses,
}: {
  model: CatalogFormModel<SchoolClass, ClassValues>;
  mode: 'create' | 'edit';
  courses: readonly Course[];
}) {
  const { values, errors } = model;
  const current = courses.find((course) => course.id === values.courseId) ?? null;
  const choices = courses
    .filter((course) => course.isActive)
    .sort(byText((course) => course.name))
    .map((course) => ({ value: course.id, label: course.name, description: course.acronym }));
  const semester: SemesterChoice =
    values.semester === '1' || values.semester === '2' ? values.semester : 'none';

  return (
    <>
      {mode === 'edit' ? (
        <TextField
          testID="class-course"
          label={t.classes.courseLabel}
          value={current?.name ?? model.base?.courseName ?? ''}
          locked
          helper={t.classes.courseLocked}
          error={errors.courseId}
        />
      ) : (
        <SelectField
          testID="class-course"
          label={t.classes.courseLabel}
          value={values.courseId}
          valueLabel={current?.name ?? null}
          placeholder={t.classes.coursePlaceholder}
          options={choices}
          onChange={(id) => model.setField('courseId', id)}
          error={errors.courseId}
          closeLabel={t.catalog.close}
          emptyText={t.classes.noActiveCourses}
          search={
            choices.length > 8
              ? { label: t.catalog.filterLabel, clearLabel: t.catalog.clearSearch }
              : undefined
          }
        />
      )}
      <TextField
        testID="class-name"
        label={t.classes.nameLabel}
        value={values.name}
        onChangeText={(value) => model.setField('name', value)}
        error={errors.name}
        inputProps={{ autoCapitalize: 'sentences', maxLength: LIMITS.className }}
      />
      <TextField
        testID="class-year"
        label={t.classes.yearLabel}
        value={values.year}
        onChangeText={(value) => model.setField('year', value)}
        error={errors.year}
        inputProps={{ keyboardType: 'number-pad', maxLength: 4 }}
      />
      <SelectField<SemesterChoice>
        testID="class-semester"
        label={t.classes.semesterLabel}
        value={semester}
        valueLabel={
          semester === 'none'
            ? t.classes.semesterNone
            : t.classes.semester(semester === '1' ? 1 : 2)
        }
        placeholder={t.classes.semesterNone}
        options={[
          { value: 'none', label: t.classes.semesterNoneOption },
          { value: '1', label: t.classes.semester(1) },
          { value: '2', label: t.classes.semester(2) },
        ]}
        onChange={(choice) => model.setField('semester', choice === 'none' ? '' : choice)}
        error={errors.semester}
        closeLabel={t.catalog.close}
        emptyText=""
      />
    </>
  );
}

export function formatTimeInput(text: string): string {
  const digits = text.replace(/\D/g, '').slice(0, 4);
  return digits.length > 2 ? `${digits.slice(0, 2)}:${digits.slice(2)}` : digits;
}

export function TimeSlotFields({
  model,
  mode,
}: {
  model: CatalogFormModel<CatalogItem, TimeSlotValues>;
  mode: 'create' | 'edit';
}) {
  const { values, errors } = model;
  return (
    <>
      <TextField
        testID="slot-name"
        label={t.timeSlots.nameLabel}
        value={values.name}
        onChangeText={(value) => model.setField('name', value)}
        error={errors.name}
        inputProps={{ autoCapitalize: 'sentences', maxLength: LIMITS.timeSlotName }}
      />
      <View style={styles.group}>
        <AppText variant="labelMd">{t.timeSlots.shiftLabel}</AppText>
        <SegmentedControl<Shift>
          label={t.timeSlots.shiftLabel}
          value={values.shift}
          onChange={(shift) => model.setField('shift', shift)}
          options={(['MORNING', 'AFTERNOON', 'EVENING'] as const).map((shift) => ({
            value: shift,
            label: shiftLabel[shift],
          }))}
        />
      </View>
      <View style={styles.group}>
        <View style={styles.row}>
          <View style={styles.half}>
            <TextField
              testID="slot-start"
              label={t.timeSlots.startLabel}
              value={values.start}
              onChangeText={(value) => model.setField('start', formatTimeInput(value))}
              error={errors.start}
              inputProps={{ keyboardType: 'number-pad', maxLength: 5 }}
            />
          </View>
          <View style={styles.half}>
            <TextField
              testID="slot-end"
              label={t.timeSlots.endLabel}
              value={values.end}
              onChangeText={(value) => model.setField('end', formatTimeInput(value))}
              error={errors.end}
              inputProps={{ keyboardType: 'number-pad', maxLength: 5 }}
            />
          </View>
        </View>
        {mode === 'edit' ? (
          <AppText variant="bodySm" tone="secondary">
            {t.timeSlots.timesInUseHint}
          </AppText>
        ) : null}
      </View>
      <TextField
        testID="slot-order"
        label={t.timeSlots.orderLabel}
        value={values.order}
        onChangeText={(value) => model.setField('order', value.replace(/\D/g, ''))}
        error={errors.order}
        inputProps={{ keyboardType: 'number-pad', maxLength: 2 }}
      />
    </>
  );
}

const styles = StyleSheet.create({
  group: { gap: theme.space[2] },
  row: { flexDirection: 'row', gap: theme.space[3] },
  half: { flex: 1 },
});
