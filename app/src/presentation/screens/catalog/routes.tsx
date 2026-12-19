import { Stack, useLocalSearchParams, useRouter } from 'expo-router';
import Clock from 'lucide-react-native/icons/clock';
import GraduationCap from 'lucide-react-native/icons/graduation-cap';
import Layers from 'lucide-react-native/icons/layers';
import School from 'lucide-react-native/icons/school';
import { useEffect, useState, type ReactNode } from 'react';

import type { CatalogRepository } from '@/data/repositories/academic-repository';
import type { CatalogItem } from '@/domain/models/academic';
import type { ImportType } from '@/domain/models/import';
import {
  AppText,
  Button,
  HeaderTextButton,
  StateScreen,
  useToast,
} from '@/presentation/components';
import { useLiveList, type LiveListState } from '@/presentation/hooks/useLiveList';
import { t } from '@/presentation/i18n';
import { canAccessManagement } from '@/presentation/navigation/guards';
import { NoPermissionScreen } from '@/presentation/screens/users/routes';
import { useRepositories } from '@/presentation/session/RepositoriesContext';
import { useMe, useSessionService } from '@/presentation/session/SessionContext';
import { flaggedHistory, importRoute } from '@/presentation/navigation/routes';
import { useIsOnline } from '@/services/connectivity';

import { CatalogFormScreen, type CatalogFormTexts } from './CatalogFormScreen';
import {
  CatalogListScreen,
  type CatalogListStatus,
  type CatalogSection,
} from './CatalogListScreen';
import { ClassFields, CourseFields, SubjectFields, TimeSlotFields } from './fields';
import { OfferingsSection } from './OfferingsSection';
import {
  classSections,
  counts,
  courseSections,
  subjectSections,
  timeSlotSections,
} from './sections';
import { classSpec, courseSpec, subjectSpec, timeSlotSpec } from './specs';
import {
  useCatalogFormModel,
  type CatalogFormModel,
  type CatalogFormSpec,
  type FormValues,
} from './useCatalogFormModel';

type ListPath =
  '/management/courses' | '/management/classes' | '/management/subjects' | '/management/time-slots';

export const HIGHLIGHT_MS = 3000;

export function useHighlight(): string | null {
  const router = useRouter();
  const { highlight } = useLocalSearchParams<{ highlight?: string }>();
  useEffect(() => {
    if (!highlight) return undefined;
    const timer = setTimeout(() => router.setParams({ highlight: undefined }), HIGHLIGHT_MS);
    return () => clearTimeout(timer);
  }, [highlight, router]);
  return highlight ?? null;
}

function listStatus<T extends { isActive: boolean }>(state: LiveListState<T>): CatalogListStatus {
  if (state.status === 'ready') {
    return { status: 'ready', ...counts(state.items) };
  }
  return state;
}

function itemsOf<T>(state: LiveListState<T>): T[] {
  return state.status === 'ready' ? state.items : [];
}

interface ListRouteProps {
  path: ListPath;
  addLabel: string;
  errorPrefix: string;
  status: CatalogListStatus;
  sectionsFor: (filter: { query: string; showInactive: boolean }) => CatalogSection[];
  onRetry: () => void;
  empty: {
    icon: typeof GraduationCap;
    title: string;
    text: string;
    action?: ReactNode;
    importType: ImportType;
  };
}

function ListRoute({
  path,
  addLabel,
  errorPrefix,
  status,
  sectionsFor,
  onRetry,
  empty,
}: ListRouteProps) {
  const router = useRouter();
  const online = useIsOnline();
  const highlightId = useHighlight();
  const [query, setQuery] = useState('');
  const [showInactive, setShowInactive] = useState(false);
  const openNew = () => router.push(`${path}/new`);

  return (
    <>
      <Stack.Screen
        options={{
          headerRight: () => (
            <HeaderTextButton
              label={`+ ${t.catalog.add}`}
              accessibilityLabel={addLabel}
              onPress={openNew}
              disabled={!online}
            />
          ),
        }}
      />
      <CatalogListScreen
        list={status}
        sections={sectionsFor({ query, showInactive })}
        query={query}
        onQueryChange={setQuery}
        showInactive={showInactive}
        onShowInactiveChange={setShowInactive}
        offline={!online}
        highlightId={highlightId}
        onOpen={(id) => router.push({ pathname: `${path}/[id]`, params: { id } })}
        onRetry={onRetry}
        errorPrefix={errorPrefix}
        empty={{
          icon: empty.icon,
          title: empty.title,
          text: empty.text,
          action: empty.action ?? (
            <Button
              compact
              label={t.imports.importCsv}
              onPress={() => router.push(importRoute(empty.importType))}
            />
          ),
        }}
      />
    </>
  );
}

interface FormRouteProps<TItem extends CatalogItem, TValues extends FormValues, TInput, TChanges> {
  mode: 'create' | 'edit';
  id: string | null;
  path: ListPath;
  state: LiveListState<TItem>;
  onRetry: () => void;
  errorPrefix: string;
  spec: CatalogFormSpec<TItem, TValues, TInput, TChanges>;
  repository: CatalogRepository<TItem, TInput, TChanges>;
  texts: CatalogFormTexts;
  fields: (model: CatalogFormModel<TItem, TValues>) => ReactNode;
}

function FormRoute<TItem extends CatalogItem, TValues extends FormValues, TInput, TChanges>({
  mode,
  id,
  path,
  state,
  onRetry,
  errorPrefix,
  spec,
  repository,
  texts,
  fields,
}: FormRouteProps<TItem, TValues, TInput, TChanges>) {
  const router = useRouter();
  const showToast = useToast();
  const session = useSessionService();
  const online = useIsOnline();
  const items = itemsOf(state);
  const item = id ? (items.find((candidate) => candidate.id === id) ?? null) : null;

  const model = useCatalogFormModel({
    mode,
    item,
    items,
    spec,
    repository,
    onDone: (toast, savedId) => {
      if (savedId) {
        router.dismissTo({ pathname: path, params: { highlight: savedId } });
      } else {
        router.back();
      }
      if (toast) showToast(toast);
    },
    onOpenExisting: (existingId) =>
      router.replace({ pathname: `${path}/[id]`, params: { id: existingId } }),
    onSessionError: (error) => session.handleApiError(error),
  });

  if (mode === 'edit') {
    if (state.status === 'error') {
      return (
        <StateScreen
          kind="error"
          title={t.states.errorTitle}
          code={`${errorPrefix}-${state.code}`}
          actionLabel={t.states.retry}
          onAction={onRetry}
        />
      );
    }
    if (state.status === 'ready' && !item) {
      return <StateScreen kind="empty" title={t.catalog.notFoundTitle} />;
    }
    if (!model.base) {
      return <StateScreen kind="empty" title={t.states.loading} />;
    }
  }

  const name = model.base ? spec.nameOf(spec.valuesOf(model.base)) : '';
  return (
    <>
      {mode === 'edit' && model.base ? <Stack.Screen options={{ title: name }} /> : null}
      <CatalogFormScreen
        mode={mode}
        model={model}
        name={name}
        texts={texts}
        offline={!online}
        onViewFlagged={() => router.navigate(flaggedHistory())}
      >
        {fields(model)}
      </CatalogFormScreen>
    </>
  );
}

function useEditId(): string | null {
  const { id } = useLocalSearchParams<{ id: string }>();
  return id ?? null;
}

export function CoursesListRoute() {
  const me = useMe();
  const allowed = canAccessManagement(me);
  const { courses, classes } = useRepositories();
  const coursesList = useLiveList(courses, allowed);
  const classesList = useLiveList(classes, allowed);
  if (!allowed) return <NoPermissionScreen />;
  return (
    <ListRoute
      path="/management/courses"
      addLabel={t.courses.addLong}
      errorPrefix="ERR-COURSES"
      status={listStatus(coursesList.state)}
      sectionsFor={(filter) =>
        courseSections(itemsOf(coursesList.state), itemsOf(classesList.state), filter)
      }
      onRetry={coursesList.retry}
      empty={{
        icon: GraduationCap,
        title: t.courses.emptyTitle,
        text: t.courses.emptyText,
        importType: 'COURSES',
      }}
    />
  );
}

function CourseFormRoute({ mode, id }: { mode: 'create' | 'edit'; id: string | null }) {
  const me = useMe();
  const allowed = canAccessManagement(me);
  const { courses } = useRepositories();
  const { state, retry } = useLiveList(courses, allowed);
  if (!allowed) return <NoPermissionScreen />;
  return (
    <FormRoute
      mode={mode}
      id={id}
      path="/management/courses"
      state={state}
      onRetry={retry}
      errorPrefix="ERR-COURSES"
      spec={courseSpec}
      repository={courses}
      texts={t.courses}
      fields={(model) => <CourseFields model={model} />}
    />
  );
}

export function NewCourseRoute() {
  return <CourseFormRoute mode="create" id={null} />;
}

export function EditCourseRoute() {
  return <CourseFormRoute mode="edit" id={useEditId()} />;
}

export function ClassesListRoute() {
  const me = useMe();
  const router = useRouter();
  const online = useIsOnline();
  const allowed = canAccessManagement(me);
  const { courses, classes, offerings } = useRepositories();
  const classesList = useLiveList(classes, allowed);
  const coursesList = useLiveList(courses, allowed);
  const offeringsList = useLiveList(offerings, allowed);
  if (!allowed) return <NoPermissionScreen />;
  const noCourse =
    coursesList.state.status === 'ready' && !coursesList.state.items.some((c) => c.isActive);
  return (
    <ListRoute
      path="/management/classes"
      addLabel={t.classes.addLong}
      errorPrefix="ERR-CLASSES"
      status={listStatus(classesList.state)}
      sectionsFor={(filter) =>
        classSections(itemsOf(classesList.state), itemsOf(offeringsList.state), filter)
      }
      onRetry={classesList.retry}
      empty={{
        icon: School,
        title: t.classes.emptyTitle,
        text: noCourse ? t.classes.noCoursesText : t.classes.emptyText,
        action: noCourse ? (
          <Button
            compact
            label={t.classes.openCourses}
            onPress={() => router.push('/management/courses')}
            disabled={!online}
          />
        ) : undefined,
        importType: 'CLASSES',
      }}
    />
  );
}

function ClassFormRoute({ mode, id }: { mode: 'create' | 'edit'; id: string | null }) {
  const me = useMe();
  const router = useRouter();
  const showToast = useToast();
  const session = useSessionService();
  const online = useIsOnline();
  const allowed = canAccessManagement(me);
  const { courses, classes, subjects, offerings } = useRepositories();
  const { state, retry } = useLiveList(classes, allowed);
  const coursesList = useLiveList(courses, allowed);
  const subjectsList = useLiveList(subjects, allowed && mode === 'edit');
  const offeringsList = useLiveList(offerings, allowed && mode === 'edit');
  const [spec] = useState(() => classSpec(new Date().getFullYear()));
  if (!allowed) return <NoPermissionScreen />;
  return (
    <FormRoute
      mode={mode}
      id={id}
      path="/management/classes"
      state={state}
      onRetry={retry}
      errorPrefix="ERR-CLASSES"
      spec={spec}
      repository={classes}
      texts={t.classes}
      fields={(model) => (
        <>
          <ClassFields model={model} mode={mode} courses={itemsOf(coursesList.state)} />
          {model.base ? (
            <OfferingsSection
              schoolClass={model.base}
              offerings={itemsOf(offeringsList.state)}
              subjects={itemsOf(subjectsList.state)}
              repository={offerings}
              offline={!online}
              onToast={showToast}
              onSessionError={(error) => session.handleApiError(error)}
              onViewFlagged={() => router.navigate(flaggedHistory())}
            />
          ) : (
            <AppText variant="bodySm" tone="secondary">
              {t.offerings.saveFirst}
            </AppText>
          )}
        </>
      )}
    />
  );
}

export function NewClassRoute() {
  return <ClassFormRoute mode="create" id={null} />;
}

export function EditClassRoute() {
  return <ClassFormRoute mode="edit" id={useEditId()} />;
}

export function SubjectsListRoute() {
  const me = useMe();
  const allowed = canAccessManagement(me);
  const { subjects, offerings } = useRepositories();
  const { state, retry } = useLiveList(subjects, allowed);
  const offeringsList = useLiveList(offerings, allowed);
  if (!allowed) return <NoPermissionScreen />;
  return (
    <ListRoute
      path="/management/subjects"
      addLabel={t.subjects.addLong}
      errorPrefix="ERR-SUBJECTS"
      status={listStatus(state)}
      sectionsFor={(filter) =>
        subjectSections(itemsOf(state), itemsOf(offeringsList.state), filter)
      }
      onRetry={retry}
      empty={{
        icon: Layers,
        title: t.subjects.emptyTitle,
        text: t.subjects.emptyText,
        importType: 'SUBJECTS',
      }}
    />
  );
}

function SubjectFormRoute({ mode, id }: { mode: 'create' | 'edit'; id: string | null }) {
  const me = useMe();
  const allowed = canAccessManagement(me);
  const { subjects } = useRepositories();
  const { state, retry } = useLiveList(subjects, allowed);
  if (!allowed) return <NoPermissionScreen />;
  return (
    <FormRoute
      mode={mode}
      id={id}
      path="/management/subjects"
      state={state}
      onRetry={retry}
      errorPrefix="ERR-SUBJECTS"
      spec={subjectSpec}
      repository={subjects}
      texts={t.subjects}
      fields={(model) => <SubjectFields model={model} />}
    />
  );
}

export function NewSubjectRoute() {
  return <SubjectFormRoute mode="create" id={null} />;
}

export function EditSubjectRoute() {
  return <SubjectFormRoute mode="edit" id={useEditId()} />;
}

export function TimeSlotsListRoute() {
  const me = useMe();
  const allowed = canAccessManagement(me);
  const { timeSlots } = useRepositories();
  const { state, retry } = useLiveList(timeSlots, allowed);
  if (!allowed) return <NoPermissionScreen />;
  return (
    <ListRoute
      path="/management/time-slots"
      addLabel={t.timeSlots.addLong}
      errorPrefix="ERR-TIME-SLOTS"
      status={listStatus(state)}
      sectionsFor={(filter) => timeSlotSections(itemsOf(state), filter)}
      onRetry={retry}
      empty={{
        icon: Clock,
        title: t.timeSlots.emptyTitle,
        text: t.timeSlots.emptyText,
        importType: 'TIME_SLOTS',
      }}
    />
  );
}

function TimeSlotFormRoute({ mode, id }: { mode: 'create' | 'edit'; id: string | null }) {
  const me = useMe();
  const allowed = canAccessManagement(me);
  const { timeSlots } = useRepositories();
  const { state, retry } = useLiveList(timeSlots, allowed);
  if (!allowed) return <NoPermissionScreen />;
  return (
    <FormRoute
      mode={mode}
      id={id}
      path="/management/time-slots"
      state={state}
      onRetry={retry}
      errorPrefix="ERR-TIME-SLOTS"
      spec={timeSlotSpec}
      repository={timeSlots}
      texts={t.timeSlots}
      fields={(model) => <TimeSlotFields model={model} mode={mode} />}
    />
  );
}

export function NewTimeSlotRoute() {
  return <TimeSlotFormRoute mode="create" id={null} />;
}

export function EditTimeSlotRoute() {
  return <TimeSlotFormRoute mode="edit" id={useEditId()} />;
}
