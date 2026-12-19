import { Stack, useLocalSearchParams, useRouter } from 'expo-router';
import CalendarRange from 'lucide-react-native/icons/calendar-range';
import { ActivityIndicator, ScrollView, StyleSheet, View } from 'react-native';

import type { AcademicTerm } from '@/domain/models/academic';
import { todayIn } from '@/domain/time/month-grid';
import {
  AppText,
  Button,
  DateField,
  HeaderTextButton,
  ListCard,
  ListRow,
  OfflineBanner,
  StateBlock,
  StateScreen,
  useToast,
  YearSwitcher,
} from '@/presentation/components';
import { useLiveList, type LiveListState } from '@/presentation/hooks/useLiveList';
import { t } from '@/presentation/i18n';
import { canAccessManagement } from '@/presentation/navigation/guards';
import { CatalogFormScreen } from '@/presentation/screens/catalog/CatalogFormScreen';
import { useHighlight } from '@/presentation/screens/catalog/routes';
import { useCatalogFormModel } from '@/presentation/screens/catalog/useCatalogFormModel';
import { NoPermissionScreen } from '@/presentation/screens/users/routes';
import { useRepositories } from '@/presentation/session/RepositoriesContext';
import { useMe, useSessionService } from '@/presentation/session/SessionContext';
import { theme } from '@/presentation/theme';
import { useIsOnline } from '@/services/connectivity';

import { activeTerm, parseTermId, termId, termRange, termSpec } from './terms';
import { nextNewYear, YEAR_RANGE, yearParam } from './years';

const SEMESTERS = [1, 2] as const;

export interface TermsScreenProps {
  state: LiveListState<AcademicTerm>;
  year: number;
  onYearChange: (year: number) => void;
  offline: boolean;
  highlightId: string | null;
  onOpen: (semester: 1 | 2) => void;
  onRetry: () => void;
}

export function TermsScreen({
  state,
  year,
  onYearChange,
  offline,
  highlightId,
  onOpen,
  onRetry,
}: TermsScreenProps) {
  if (state.status === 'error') {
    return (
      <View style={styles.screen}>
        <StateBlock
          kind="error"
          title={t.states.errorTitle}
          code={`ERR-TERMS-${state.code}`}
          actionLabel={t.states.retry}
          onAction={onRetry}
        />
      </View>
    );
  }
  const terms = state.status === 'ready' ? state.items : [];
  const rows = SEMESTERS.map((semester) => ({ semester, term: activeTerm(terms, year, semester) }));

  return (
    <View style={styles.screen}>
      {offline ? <OfflineBanner /> : null}
      <ScrollView contentContainerStyle={styles.content}>
        <YearSwitcher
          year={year}
          onChange={onYearChange}
          previousLabel={t.terms.previousYear}
          nextLabel={t.terms.nextYear}
          min={YEAR_RANGE.min}
          max={YEAR_RANGE.max}
        />
        {state.status === 'loading' ? (
          <View style={styles.loading} accessibilityLiveRegion="polite">
            <ActivityIndicator color={theme.color.action.primary} />
            <AppText variant="bodySm" tone="secondary">
              {t.states.loading}
            </AppText>
          </View>
        ) : rows.every((row) => row.term === null) ? (
          <StateBlock
            kind="empty"
            icon={CalendarRange}
            title={t.terms.emptyTitle(year)}
            description={t.terms.emptyText}
            actions={
              <Button
                compact
                label={t.terms.addFirst}
                onPress={() => onOpen(1)}
                disabled={offline}
              />
            }
          />
        ) : (
          <ListCard>
            {rows.map(({ semester, term }) => (
              <ListRow
                key={semester}
                testID={`term-${semester}`}
                title={t.terms.semester(semester)}
                subtitle={term ? termRange(term) : t.terms.notConfigured}
                highlighted={termId(year, semester) === highlightId}
                onPress={() => onOpen(semester)}
              />
            ))}
          </ListCard>
        )}
      </ScrollView>
    </View>
  );
}

export function TermsRoute() {
  const me = useMe();
  const router = useRouter();
  const online = useIsOnline();
  const allowed = canAccessManagement(me);
  const { academicTerms } = useRepositories();
  const { state, retry } = useLiveList(academicTerms, allowed);
  const highlightId = useHighlight();
  const params = useLocalSearchParams<{ year?: string }>();
  if (!allowed) return <NoPermissionScreen />;

  const year = yearParam(params.year);
  const setYear = (next: number) => router.setParams({ year: String(next) });
  const nextYear = () => {
    const years = state.status === 'ready' ? state.items.map((term) => term.year) : [];
    setYear(nextNewYear(years));
  };

  return (
    <>
      <Stack.Screen
        options={{
          headerRight: () => <HeaderTextButton label={`+ ${t.terms.newYear}`} onPress={nextYear} />,
        }}
      />
      <TermsScreen
        state={state}
        year={year}
        onYearChange={setYear}
        offline={!online}
        highlightId={highlightId}
        onOpen={(semester) =>
          router.push({
            pathname: '/management/terms/[id]',
            params: { id: termId(year, semester) },
          })
        }
        onRetry={retry}
      />
    </>
  );
}

export function TermFormRoute() {
  const me = useMe();
  const allowed = canAccessManagement(me);
  const { id } = useLocalSearchParams<{ id: string }>();
  const { academicTerms } = useRepositories();
  const { state, retry } = useLiveList(academicTerms, allowed);
  const parsed = parseTermId(id);
  if (!allowed) return <NoPermissionScreen />;
  if (!parsed) return <StateScreen kind="empty" title={t.catalog.notFoundTitle} />;
  if (state.status === 'error') {
    return (
      <StateScreen
        kind="error"
        title={t.states.errorTitle}
        code={`ERR-TERMS-${state.code}`}
        actionLabel={t.states.retry}
        onAction={retry}
      />
    );
  }
  if (state.status === 'loading') return <StateScreen kind="empty" title={t.states.loading} />;
  const terms = state.items;
  const term = activeTerm(terms, parsed.year, parsed.semester);
  return (
    <TermForm
      key={term ? 'edit' : 'create'}
      year={parsed.year}
      semester={parsed.semester}
      term={term}
      terms={terms}
    />
  );
}

function TermForm({
  year,
  semester,
  term,
  terms,
}: {
  year: number;
  semester: 1 | 2;
  term: AcademicTerm | null;
  terms: readonly AcademicTerm[];
}) {
  const router = useRouter();
  const showToast = useToast();
  const session = useSessionService();
  const online = useIsOnline();
  const { academicTerms } = useRepositories();
  const mode = term ? 'edit' : 'create';
  const spec = termSpec(year, semester, terms);
  const model = useCatalogFormModel({
    mode,
    item: term,
    items: terms,
    spec,
    repository: academicTerms,
    onDone: (toast, savedId) => {
      router.dismissTo({
        pathname: '/management/terms',
        params: { year: String(year), ...(savedId ? { highlight: savedId } : {}) },
      });
      if (toast) showToast(toast);
    },
    onOpenExisting: () => undefined,
    onSessionError: (error) => session.handleApiError(error),
  });
  const sheet = {
    today: todayIn(),
    texts: t.calendarSheet,
  };
  const firstMonth = { year, month: semester === 1 ? 2 : 8 };

  return (
    <>
      <Stack.Screen options={{ title: t.terms.formTitle(semester, year) }} />
      <CatalogFormScreen
        mode={mode}
        model={model}
        name={t.terms.semester(semester)}
        texts={{ ...spec.texts, deactivate: '', reactivate: '' }}
        offline={!online}
        onViewFlagged={() => undefined}
        allowDeactivation={false}
      >
        <DateField
          {...sheet}
          testID="term-start"
          label={t.terms.startLabel}
          value={model.values.start}
          placeholder={t.calendarSheet.placeholder}
          initialMonth={firstMonth}
          onChange={(date) => model.setField('start', date)}
          error={model.errors.start}
        />
        <DateField
          {...sheet}
          testID="term-end"
          label={t.terms.endLabel}
          value={model.values.end}
          placeholder={t.calendarSheet.placeholder}
          initialMonth={
            model.values.start
              ? {
                  year: Number(model.values.start.slice(0, 4)),
                  month: Number(model.values.start.slice(5, 7)),
                }
              : firstMonth
          }
          onChange={(date) => model.setField('end', date)}
          error={model.errors.end}
        />
      </CatalogFormScreen>
    </>
  );
}

const styles = StyleSheet.create({
  screen: { flex: 1, backgroundColor: theme.color.bg.canvas },
  content: { padding: theme.space[4], gap: theme.space[3], flexGrow: 1 },
  loading: {
    flexDirection: 'row',
    alignItems: 'center',
    gap: theme.space[3],
    paddingVertical: theme.space[6],
    justifyContent: 'center',
  },
});
