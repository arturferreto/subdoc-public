import { useQuery } from '@tanstack/react-query';
import { useLocalSearchParams } from 'expo-router';
import Download from 'lucide-react-native/icons/download';
import { useState } from 'react';
import { ActivityIndicator, Pressable, ScrollView, StyleSheet, View } from 'react-native';
import { SafeAreaView } from 'react-native-safe-area-context';

import type { ExportQuery } from '@/data/repositories/export-repository';
import type { SubstitutionFilters } from '@/domain/policies/substitution-filters';
import { SubstitutionStatus, SubstitutionType } from '@/domain/enums';
import type { AcademicTerm } from '@/domain/models/academic';
import { semesterToDate } from '@/domain/policies/history-range';
import { monthOf, todayIn } from '@/domain/time/month-grid';
import {
  AppText,
  Banner,
  Button,
  DateField,
  SwitchRow,
  ToggleChips,
  useToast,
} from '@/presentation/components';
import { useLiveList } from '@/presentation/hooks/useLiveList';
import { useNow } from '@/presentation/hooks/useNow';
import { statusLabel, substitutionTypeLabel, t } from '@/presentation/i18n';
import { canAccessManagement } from '@/presentation/navigation/guards';
import {
  ScopeSelects,
  TeacherSelect,
  useScopeOptions,
  useTeacherOptions,
} from '@/presentation/screens/filters/FiltersSheet';
import { NoPermissionScreen } from '@/presentation/screens/users/routes';
import { useRepositories } from '@/presentation/session/RepositoriesContext';
import { useMe, useSessionService } from '@/presentation/session/SessionContext';
import { theme } from '@/presentation/theme';
import { useIsOnline } from '@/services/connectivity';
import { shareTextFile } from '@/services/share-file';

const texts = t.export;
const TYPES = Object.values(SubstitutionType);
const STATUSES = Object.values(SubstitutionStatus);

export type ExportParams = {
  from?: string;
  to?: string;
  teacher?: string;
  course?: string;
  class?: string;
  subject?: string;
  type?: string;
  status?: string;
};

type ExportForm = Omit<ExportQuery, 'statuses'> & { statuses: SubstitutionStatus[] };

export function exportParams(filters: SubstitutionFilters): ExportParams {
  const params: ExportParams = {
    from: filters.dateFrom ?? undefined,
    to: filters.dateTo ?? undefined,
    teacher: filters.teacherId ?? undefined,
    course: filters.courseId ?? undefined,
    class: filters.classId ?? undefined,
    subject: filters.subjectId ?? undefined,
    type: filters.type ?? undefined,
    status: filters.statuses.length > 0 ? filters.statuses.join(',') : undefined,
  };
  return Object.fromEntries(Object.entries(params).filter(([, value]) => value !== undefined));
}

function initialForm(
  params: ExportParams,
  today: string,
  terms: readonly AcademicTerm[],
): ExportForm {
  const range = semesterToDate(today, terms);
  const type = TYPES.find((value) => value === params.type) ?? null;
  const handed = (params.status ?? '').split(',');
  const statuses = STATUSES.filter((status) => handed.includes(status));
  return {
    dateFrom: params.from ?? range.dateFrom,
    dateTo: params.to ?? range.dateTo,
    teacherId: params.teacher ?? null,
    courseId: params.course ?? null,
    classId: params.course ? (params.class ?? null) : null,
    subjectId: params.course ? (params.subject ?? null) : null,
    type,
    statuses: statuses.length > 0 ? statuses : STATUSES,
    includeCancelled: true,
  };
}

const visibleStatuses = (form: ExportForm) =>
  form.includeCancelled ? STATUSES : STATUSES.filter((status) => status !== 'CANCELLED');

function queryOf(form: ExportForm): ExportQuery {
  const visible = visibleStatuses(form);
  const on = form.statuses.filter((status) => visible.includes(status));
  return { ...form, statuses: on.length === visible.length ? null : on };
}

function CountCard({
  count,
  fileName,
  onRetry,
}: {
  count: { isPending: boolean; isError: boolean; data?: number };
  fileName: string;
  onRetry: () => void;
}) {
  if (count.isError) {
    return (
      <View style={styles.card}>
        <AppText variant="bodySm" tone="error">
          {texts.countError}
        </AppText>
        <Pressable accessibilityRole="button" hitSlop={12} onPress={onRetry}>
          <AppText variant="labelMd" tone="link" style={styles.underline}>
            {texts.retry}
          </AppText>
        </Pressable>
      </View>
    );
  }
  if (count.data === undefined) {
    return (
      <View style={[styles.card, styles.row]} accessibilityLiveRegion="polite">
        <ActivityIndicator color={theme.color.action.primary} />
        <AppText variant="bodySm" tone="secondary">
          {texts.counting}
        </AppText>
      </View>
    );
  }
  return (
    <View style={styles.card} accessibilityLiveRegion="polite">
      <AppText variant="titleMd">{count.data === 0 ? texts.none : texts.count(count.data)}</AppText>
      <AppText variant="bodySm" tone="secondary">
        {count.data === 0 ? texts.noneText : texts.file(fileName)}
      </AppText>
    </View>
  );
}

function AdminExport() {
  const params = useLocalSearchParams<ExportParams>();
  const today = todayIn(useNow());
  const fromHub = params.from === undefined && params.to === undefined;
  const { academicTerms } = useRepositories();
  const termList = useLiveList(academicTerms, fromHub);
  const termsKnown = !fromHub || termList.state.status !== 'loading';
  const [form, setForm] = useState<ExportForm | null>(null);
  if (form === null && termsKnown) {
    setForm(
      initialForm(params, today, termList.state.status === 'ready' ? termList.state.items : []),
    );
  }
  return form ? (
    <ExportFields form={form} onChange={(patch) => setForm({ ...form, ...patch })} />
  ) : (
    <View style={styles.loading}>
      <ActivityIndicator color={theme.color.action.primary} />
    </View>
  );
}

function ExportFields({
  form,
  onChange,
}: {
  form: ExportForm;
  onChange: (patch: Partial<ExportForm>) => void;
}) {
  const today = todayIn(useNow());
  const online = useIsOnline();
  const { exports } = useRepositories();
  const session = useSessionService();
  const showToast = useToast();
  const teachers = useTeacherOptions();
  const query = queryOf(form);
  const scope = useScopeOptions(form.courseId, form.classId);
  const [generating, setGenerating] = useState(false);
  const [failed, setFailed] = useState(false);
  const change = onChange;
  const visible = visibleStatuses(form);
  const statusesOn = form.statuses.filter((status) => visible.includes(status));

  const rangeError = query.dateFrom > query.dateTo ? t.filters.rangeError : null;
  const count = useQuery({
    queryKey: ['export-count', query],
    queryFn: () => exports.count(query),
    enabled: online && rangeError === null,
  });
  const fileName = `substituicoes_${query.dateFrom}_${query.dateTo}.csv`;
  const types = query.type ? [query.type] : TYPES;

  async function generate() {
    setGenerating(true);
    setFailed(false);
    try {
      const file = await exports.csv(query);
      await shareTextFile(file.fileName, file.content, 'text/csv', texts.share);
      showToast(texts.generated(count.data ?? 0));
    } catch (error) {
      if (!session.handleApiError(error)) setFailed(true);
    } finally {
      setGenerating(false);
    }
  }

  const dateField = (which: 'dateFrom' | 'dateTo') => (
    <View style={styles.flex}>
      <DateField
        short
        testID={which === 'dateFrom' ? 'export-from' : 'export-to'}
        label={which === 'dateFrom' ? t.filters.from : t.filters.to}
        value={form[which]}
        placeholder={t.filters.datePlaceholder}
        onChange={(date) => change({ [which]: date })}
        initialMonth={monthOf(form[which])}
        today={today}
        texts={t.calendarSheet}
        error={which === 'dateTo' ? rangeError : null}
      />
    </View>
  );

  return (
    <SafeAreaView style={styles.safeArea} edges={['bottom']}>
      <ScrollView contentContainerStyle={styles.content} keyboardShouldPersistTaps="handled">
        {!online ? <Banner kind="offline" text={texts.offline} /> : null}
        {online && failed ? (
          <Banner
            kind="error"
            text={texts.error}
            action={{ label: texts.retry, onPress: () => void generate() }}
          />
        ) : null}
        <View style={styles.dates}>
          {dateField('dateFrom')}
          {dateField('dateTo')}
        </View>
        <TeacherSelect
          testID="export-teacher"
          teachers={teachers}
          value={form.teacherId}
          onChange={(teacherId) => change({ teacherId })}
        />
        <ScopeSelects options={scope} value={form} onChange={change} />
        <View style={styles.group}>
          <AppText variant="labelMd">{t.filters.status}</AppText>
          <ToggleChips
            label={t.filters.status}
            options={visible.map((status) => ({ value: status, label: statusLabel[status] }))}
            values={statusesOn}
            onToggle={(status) => {
              if (!statusesOn.includes(status)) {
                change({ statuses: [...form.statuses, status] });
              } else if (statusesOn.length > 1) {
                change({ statuses: form.statuses.filter((item) => item !== status) });
              }
            }}
          />
        </View>
        <View style={styles.group}>
          <AppText variant="labelMd">{t.filters.type}</AppText>
          <ToggleChips
            label={t.filters.type}
            options={TYPES.map((type) => ({ value: type, label: substitutionTypeLabel[type] }))}
            values={types}
            onToggle={(type) => {
              if (types.length === 1) {
                if (types[0] !== type) change({ type: null });
                return;
              }
              change({ type: TYPES.find((other) => other !== type) ?? null });
            }}
          />
        </View>
        <SwitchRow
          testID="export-cancelled"
          label={texts.includeCancelled}
          value={form.includeCancelled}
          onValueChange={(includeCancelled) => change({ includeCancelled })}
        />
        {online && rangeError === null ? (
          <CountCard count={count} fileName={fileName} onRetry={() => void count.refetch()} />
        ) : null}
        <Banner kind="info" text={texts.privacy} />
      </ScrollView>
      <View style={styles.footer}>
        <Button
          testID="export-generate"
          label={texts.generate}
          icon={
            <Download
              size={theme.size.icon.md}
              color={
                online && count.data ? theme.color.action.onPrimary : theme.color.text.disabled
              }
            />
          }
          onPress={() => void generate()}
          loading={generating}
          disabled={!online || !count.data || rangeError !== null}
          accessibilityHint={!online ? t.offline.writeDisabled : undefined}
        />
      </View>
    </SafeAreaView>
  );
}

export function ExportScreen() {
  const me = useMe();
  return canAccessManagement(me) ? <AdminExport /> : <NoPermissionScreen />;
}

const styles = StyleSheet.create({
  safeArea: { flex: 1, backgroundColor: theme.color.bg.canvas },
  content: { padding: theme.space[4], gap: theme.space[4] },
  dates: { flexDirection: 'row', gap: theme.space[3] },
  flex: { flex: 1 },
  group: { gap: theme.space[2] },
  card: {
    gap: theme.space[1],
    padding: theme.space[4],
    borderRadius: theme.radius.lg,
    borderWidth: 1,
    borderColor: theme.color.border.subtle,
    backgroundColor: theme.color.bg.surface,
  },
  row: { flexDirection: 'row', alignItems: 'center', gap: theme.space[2] },
  underline: { textDecorationLine: 'underline' },
  loading: { flex: 1, alignItems: 'center', justifyContent: 'center' },
  footer: {
    paddingVertical: theme.space[3],
    paddingHorizontal: theme.space[4],
    backgroundColor: theme.color.bg.surface,
    borderTopWidth: 1,
    borderTopColor: theme.color.border.subtle,
  },
});
