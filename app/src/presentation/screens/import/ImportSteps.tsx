import { useInfiniteQuery } from '@tanstack/react-query';
import CircleCheck from 'lucide-react-native/icons/circle-check';
import Download from 'lucide-react-native/icons/download';
import FileSpreadsheet from 'lucide-react-native/icons/file-spreadsheet';
import FileText from 'lucide-react-native/icons/file-text';
import TriangleAlert from 'lucide-react-native/icons/triangle-alert';
import Upload from 'lucide-react-native/icons/upload';
import { useState } from 'react';
import { ActivityIndicator, Pressable, StyleSheet, View } from 'react-native';

import {
  IMPORT_NEEDS,
  IMPORT_ORDER,
  rowsToWrite,
  unchangedRows,
  type ImportJob,
  type ImportRow,
  type ImportType,
  type PickedFile,
} from '@/domain/models/import';
import { AppText, Banner, Button, FilterChips, ProgressBar } from '@/presentation/components';
import { t } from '@/presentation/i18n';
import { useRepositories } from '@/presentation/session/RepositoriesContext';
import { theme } from '@/presentation/theme';

import type { FileProblem } from './useImportWizard';

const texts = t.imports;

export function formatSize(bytes: number): string {
  if (bytes < 1024 * 1024) return `${Math.max(1, Math.round(bytes / 1024))} KB`;
  return `${(bytes / (1024 * 1024)).toFixed(1).replace('.', ',')} MB`;
}

type TypeState =
  | { kind: 'loading' }
  | { kind: 'registered'; count: number }
  | { kind: 'ready' }
  | { kind: 'needs'; first: ImportType }
  | { kind: 'calendar' }
  | { kind: 'legacy' };

export function typeStates(
  counts: Partial<Record<ImportType, number | null>>,
): Record<ImportType, TypeState> {
  const has = (type: ImportType) => (counts[type] ?? 0) > 0;
  return Object.fromEntries(
    IMPORT_ORDER.map((type): [ImportType, TypeState] => {
      if (type === 'ACADEMIC_CALENDAR') return [type, { kind: 'calendar' }];
      if (type === 'LEGACY_SUBSTITUTIONS') return [type, { kind: 'legacy' }];
      const missing = IMPORT_NEEDS[type].find((need) => !has(need));
      if (missing) return [type, { kind: 'needs', first: missing }];
      if (type === 'TEACHING_SCHEDULES') return [type, { kind: 'ready' }];
      const count = counts[type];
      if (count === undefined || count === null) return [type, { kind: 'loading' }];
      return [type, count > 0 ? { kind: 'registered', count } : { kind: 'ready' }];
    }),
  ) as Record<ImportType, TypeState>;
}

export function TypesStep({
  counts,
  onChoose,
}: {
  counts: Partial<Record<ImportType, number | null>>;
  onChoose: (type: ImportType) => void;
}) {
  const states = typeStates(counts);
  const next = IMPORT_ORDER.find((type) => states[type].kind === 'ready');
  return (
    <View style={styles.stack}>
      <AppText variant="bodySm" tone="secondary">
        {texts.intro}
      </AppText>
      {IMPORT_ORDER.map((type, index) => {
        const state = states[type];
        const marked = type === next;
        const [line, tone, Icon, color] =
          state.kind === 'registered'
            ? [
                texts.registered(type, state.count),
                'secondary',
                CircleCheck,
                theme.color.action.primary,
              ]
            : state.kind === 'ready'
              ? [texts.ready, 'secondary', marked ? Upload : null, theme.color.action.primary]
              : state.kind === 'needs'
                ? [
                    texts.needsFirst(state.first),
                    'warning',
                    TriangleAlert,
                    theme.color.feedback.warning.fg,
                  ]
                : state.kind === 'calendar'
                  ? [texts.calendarHint, 'secondary', FileText, theme.color.text.secondary]
                  : state.kind === 'legacy'
                    ? [texts.legacyHint, 'warning', TriangleAlert, theme.color.feedback.warning.fg]
                    : [t.filters.loading, 'secondary', null, theme.color.text.secondary];
        return (
          <Pressable
            key={type}
            testID={`import-type-${type}`}
            accessibilityRole="button"
            accessibilityLabel={`${index + 1}. ${texts.types[type].title}. ${line}`}
            onPress={() => onChoose(type)}
            style={({ pressed }) => [
              styles.typeRow,
              marked && styles.typeMarked,
              pressed && styles.pressed,
            ]}
          >
            <View style={styles.number}>
              <AppText variant="labelSm" tone="secondary">
                {index + 1}
              </AppText>
            </View>
            <View style={styles.flex}>
              <AppText variant="bodyStrong">{texts.types[type].title}</AppText>
              <AppText
                variant="bodySm"
                style={{
                  color:
                    tone === 'warning'
                      ? theme.color.feedback.warning.fg
                      : theme.color.text.secondary,
                }}
              >
                {line}
              </AppText>
            </View>
            {Icon ? <Icon size={theme.size.icon.md} color={color} /> : null}
          </Pressable>
        );
      })}
    </View>
  );
}

function Columns({ type }: { type: ImportType }) {
  return (
    <View style={styles.card}>
      <AppText variant="bodyStrong">{texts.columnsTitle}</AppText>
      {texts.types[type].columns.map((column) => (
        <AppText key={column} variant="bodySm" tone="secondary">
          {`• ${column}`}
        </AppText>
      ))}
      <AppText variant="bodySm">{texts.columnsHint}</AppText>
      {type === 'TEACHING_SCHEDULES' ? (
        <AppText variant="bodySm" tone="secondary">
          {texts.validUntilHelp}
        </AppText>
      ) : null}
    </View>
  );
}

export function FileStep({
  type,
  file,
  problem,
  online,
  downloading,
  onDownload,
  onPick,
}: {
  type: ImportType;
  file: PickedFile | null;
  problem: FileProblem | null;
  online: boolean;
  downloading: boolean;
  onDownload: () => void;
  onPick: () => void;
}) {
  return (
    <View style={styles.stack}>
      {!online ? <Banner kind="offline" text={texts.offline} /> : null}
      <AppText variant="titleMd">{texts.types[type].title}</AppText>
      {type === 'LEGACY_SUBSTITUTIONS' ? (
        <AppText variant="bodySm" tone="secondary">
          {texts.legacyNote}
        </AppText>
      ) : null}
      <Columns type={type} />
      <Button
        testID="import-template"
        variant="secondary"
        label={texts.downloadTemplate}
        icon={<Download size={theme.size.icon.md} color={theme.color.action.primary} />}
        loading={downloading}
        disabled={!online}
        onPress={onDownload}
      />
      <View style={styles.card}>
        {file ? (
          <View style={styles.row}>
            <FileSpreadsheet size={theme.size.icon.lg} color={theme.color.action.primary} />
            <View style={styles.flex}>
              <AppText variant="bodyStrong" numberOfLines={1}>
                {file.name}
              </AppText>
              <AppText variant="bodySm" tone="secondary">
                {!online
                  ? texts.waitingConnection
                  : file.size !== null
                    ? texts.fileMeta(formatSize(file.size))
                    : ''}
              </AppText>
            </View>
            <Pressable accessibilityRole="button" hitSlop={12} onPress={onPick}>
              <AppText variant="labelMd" tone="link">
                {texts.changeFile}
              </AppText>
            </Pressable>
          </View>
        ) : (
          <Button
            testID="import-pick"
            variant="secondary"
            label={texts.pickFile}
            onPress={onPick}
          />
        )}
      </View>
      {problem ? <Banner kind="error" text={problem.text} /> : null}
    </View>
  );
}

export function ValidatingStep() {
  return (
    <View style={styles.stack} accessibilityLiveRegion="polite">
      <AppText variant="titleMd">{texts.validatingTitle}</AppText>
      <ProgressBar value={null} label={texts.validatingTitle} />
      <AppText variant="bodySm" tone="secondary">
        {texts.validatingText}
      </AppText>
    </View>
  );
}

function CountChips({ job }: { job: ImportJob }) {
  const unchanged = unchangedRows(job);
  const chips = [
    texts.rows(job.totalRows),
    job.newRows > 0 ? texts.newRows(job.newRows) : null,
    job.updateRows > 0 ? texts.updateRows(job.updateRows) : null,
    unchanged > 0 ? texts.unchangedRows(unchanged) : null,
    job.errorRows > 0 ? texts.errorRows(job.errorRows) : null,
  ].filter((chip): chip is string => chip !== null);
  return (
    <View style={styles.chips}>
      {chips.map((chip) => (
        <View key={chip} style={styles.chip}>
          <AppText variant="labelMd">{chip}</AppText>
        </View>
      ))}
    </View>
  );
}

function keyColumns(type: ImportType) {
  return texts.types[type].columns.slice(0, 3).map((column) => {
    const [name, label] = column.split(' · ');
    return { name: name ?? column, label: label ?? column };
  });
}

export function PreviewStep({ job }: { job: ImportJob }) {
  const columns = keyColumns(job.type);
  return (
    <View style={styles.stack}>
      <CountChips job={job} />
      <View style={styles.table}>
        <View style={[styles.tableRow, styles.tableHead]}>
          <AppText variant="labelSm" tone="secondary" style={styles.lineCell}>
            {texts.previewLine}
          </AppText>
          <AppText variant="labelSm" tone="secondary" style={styles.flex}>
            {columns.map((column) => column.label).join(' · ')}
          </AppText>
        </View>
        {job.preview.map((row) => (
          <View key={row.line} style={styles.tableRow}>
            <AppText variant="bodySm" tone="secondary" style={styles.lineCell}>
              {row.line}
            </AppText>
            <AppText
              variant="bodySm"
              tone={row.errors.length > 0 ? 'error' : 'primary'}
              style={styles.flex}
              numberOfLines={1}
            >
              {columns.map((column) => row.data[column.name] ?? '').join(' · ')}
            </AppText>
          </View>
        ))}
      </View>
      {job.totalRows > job.preview.length ? (
        <AppText variant="bodySm" tone="secondary">
          {texts.showingFirst(job.preview.length)}
        </AppText>
      ) : null}
    </View>
  );
}

export function reportOf(rows: readonly ImportRow[]): string {
  return rows
    .flatMap((row) =>
      row.errors.map((error) => `${texts.lineColumn(row.line, error.column)}: ${error.message}`),
    )
    .join('\n');
}

const ACTION_TEXT = { CREATE: 'nova', UPDATE: 'atualização', SKIP: 'sem mudança' } as const;

export function ErrorsStep({
  job,
  changedSince,
  onCopy,
}: {
  job: ImportJob;
  changedSince: boolean;
  onCopy: (rows: readonly ImportRow[]) => void;
}) {
  const { imports } = useRepositories();
  const [onlyErrors, setOnlyErrors] = useState(true);
  const rows = useInfiniteQuery({
    queryKey: ['import-rows', job.id, onlyErrors, job.updatedAt.getTime()],
    queryFn: ({ pageParam }) => imports.rows(job.id, onlyErrors, pageParam),
    initialPageParam: null as string | null,
    getNextPageParam: (page) => page.nextCursor,
  });
  const items = rows.data?.pages.flatMap((page) => page.items) ?? [];

  return (
    <View style={styles.stack}>
      {changedSince ? <Banner kind="error" text={texts.changedSince} /> : null}
      <Banner kind="error" title={texts.errorsTitle(job.errorRows)} text={texts.errorsHint} />
      <FilterChips<'errors' | 'all'>
        label={texts.onlyErrors}
        options={[
          { value: 'errors', label: texts.onlyErrors },
          { value: 'all', label: texts.allRows },
        ]}
        value={onlyErrors ? 'errors' : 'all'}
        onChange={(value) => setOnlyErrors(value === 'errors')}
      />
      {rows.isPending ? (
        <ActivityIndicator color={theme.color.action.primary} />
      ) : rows.isError && items.length === 0 ? (
        <Banner
          kind="error"
          text={texts.rowsError}
          action={{ label: texts.retry, onPress: () => void rows.refetch() }}
        />
      ) : (
        <View style={styles.list}>
          {items.map((row) =>
            row.errors.length > 0 ? (
              row.errors.map((error) => (
                <View key={`${row.line}-${error.column}-${error.code}`} style={styles.listRow}>
                  <AppText variant="labelMd" tone="error">
                    {texts.lineColumn(row.line, error.column)}
                  </AppText>
                  <AppText variant="bodySm">{error.message}</AppText>
                </View>
              ))
            ) : (
              <View key={row.line} style={styles.listRow}>
                <AppText variant="labelMd">{texts.line(row.line)}</AppText>
                <AppText variant="bodySm" tone="secondary">
                  {row.action ? ACTION_TEXT[row.action] : ''}
                </AppText>
              </View>
            ),
          )}
        </View>
      )}
      {rows.hasNextPage ? (
        <Pressable
          accessibilityRole="button"
          hitSlop={12}
          onPress={() => void rows.fetchNextPage()}
          style={styles.center}
        >
          <AppText variant="labelMd" tone="link">
            {texts.loadMore}
          </AppText>
        </Pressable>
      ) : null}
      <Button
        testID="import-copy-report"
        variant="secondary"
        label={texts.copyReport}
        onPress={() => onCopy(items)}
      />
    </View>
  );
}

export function WritingStep({ job }: { job: ImportJob }) {
  const total = rowsToWrite(job);
  return (
    <View style={styles.stack}>
      <AppText variant="titleMd" accessibilityLiveRegion="polite">
        {texts.writingTitle(job.type, total)}
      </AppText>
      <ProgressBar
        value={total === 0 ? null : job.persistedRows / total}
        label={texts.progress(job.persistedRows, total)}
      />
      <AppText variant="bodySm" tone="secondary">
        {texts.progress(job.persistedRows, total)}
      </AppText>
      <AppText variant="bodySm" tone="secondary">
        {texts.writingText}
      </AppText>
    </View>
  );
}

const styles = StyleSheet.create({
  stack: { gap: theme.space[4] },
  flex: { flex: 1 },
  row: { flexDirection: 'row', alignItems: 'center', gap: theme.space[3] },
  center: { alignSelf: 'center', paddingVertical: theme.space[2] },
  pressed: { backgroundColor: theme.color.bg.surfacePressed },
  card: {
    gap: theme.space[2],
    padding: theme.space[4],
    borderRadius: theme.radius.lg,
    borderWidth: 1,
    borderColor: theme.color.border.subtle,
    backgroundColor: theme.color.bg.surface,
  },
  typeRow: {
    flexDirection: 'row',
    alignItems: 'center',
    gap: theme.space[3],
    padding: theme.space[4],
    borderRadius: theme.radius.lg,
    borderWidth: 1,
    borderColor: theme.color.border.subtle,
    backgroundColor: theme.color.bg.surface,
  },
  typeMarked: {
    borderColor: theme.color.action.primary,
    backgroundColor: theme.color.action.primarySubtle,
  },
  number: {
    width: 28,
    height: 28,
    borderRadius: theme.radius.pill,
    alignItems: 'center',
    justifyContent: 'center',
    backgroundColor: theme.color.bg.canvas,
  },
  chips: { flexDirection: 'row', flexWrap: 'wrap', gap: theme.space[2] },
  chip: {
    paddingHorizontal: theme.space[3],
    paddingVertical: theme.space[1],
    borderRadius: theme.radius.pill,
    borderWidth: 1,
    borderColor: theme.color.border.input,
    backgroundColor: theme.color.bg.surface,
  },
  table: {
    borderRadius: theme.radius.lg,
    borderWidth: 1,
    borderColor: theme.color.border.subtle,
    backgroundColor: theme.color.bg.surface,
    overflow: 'hidden',
  },
  tableHead: { backgroundColor: theme.color.bg.canvas },
  tableRow: {
    flexDirection: 'row',
    gap: theme.space[3],
    paddingHorizontal: theme.space[4],
    paddingVertical: theme.space[3],
    borderBottomWidth: 1,
    borderBottomColor: theme.color.border.subtle,
  },
  lineCell: { width: 32 },
  list: {
    borderRadius: theme.radius.lg,
    borderWidth: 1,
    borderColor: theme.color.border.subtle,
    backgroundColor: theme.color.bg.surface,
  },
  listRow: {
    gap: theme.space[1],
    padding: theme.space[4],
    borderBottomWidth: 1,
    borderBottomColor: theme.color.border.subtle,
  },
});
