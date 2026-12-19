import { useLocalSearchParams, useRouter } from 'expo-router';
import { usePreventRemove } from 'expo-router/react-navigation';
import CircleCheck from 'lucide-react-native/icons/circle-check';
import { useState } from 'react';
import { ScrollView, StyleSheet, View } from 'react-native';
import { SafeAreaView } from 'react-native-safe-area-context';

import {
  IMPORT_ORDER,
  rowsToWrite,
  unchangedRows,
  type ImportJob,
  type ImportRow,
  type ImportType,
} from '@/domain/models/import';
import {
  AppText,
  Banner,
  Button,
  Dialog,
  ProgressBar,
  StateBlock,
  useToast,
} from '@/presentation/components';
import { useLiveList } from '@/presentation/hooks/useLiveList';
import { useUsers } from '@/presentation/hooks/useUsers';
import { t } from '@/presentation/i18n';
import { canAccessManagement } from '@/presentation/navigation/guards';
import { NoPermissionScreen } from '@/presentation/screens/users/routes';
import { useRepositories } from '@/presentation/session/RepositoriesContext';
import { useMe } from '@/presentation/session/SessionContext';
import { theme } from '@/presentation/theme';
import { copyText } from '@/services/clipboard';
import { useIsOnline } from '@/services/connectivity';
import { shareTextFile } from '@/services/share-file';

import {
  ErrorsStep,
  FileStep,
  PreviewStep,
  reportOf,
  TypesStep,
  ValidatingStep,
  WritingStep,
} from './ImportSteps';
import { nextType, rateText, useImportWizard } from './useImportWizard';

const texts = t.imports;

const LIST_ROUTE: Record<ImportType, string> = {
  USERS: '/management/users',
  COURSES: '/management/courses',
  SUBJECTS: '/management/subjects',
  CLASSES: '/management/classes',
  SUBJECT_OFFERINGS: '/management/classes',
  TIME_SLOTS: '/management/time-slots',
  TEACHING_SCHEDULES: '/management/timetable',
  ACADEMIC_CALENDAR: '/management/calendar',
  LEGACY_SUBSTITUTIONS: '/history',
};

function useRegisteredCounts(): Partial<Record<ImportType, number | null>> {
  const repositories = useRepositories();
  const users = useUsers(repositories.users, true).state;
  const lists = {
    COURSES: useLiveList(repositories.courses, true).state,
    SUBJECTS: useLiveList(repositories.subjects, true).state,
    CLASSES: useLiveList(repositories.classes, true).state,
    SUBJECT_OFFERINGS: useLiveList(repositories.offerings, true).state,
    TIME_SLOTS: useLiveList(repositories.timeSlots, true).state,
  };
  const counts: Partial<Record<ImportType, number | null>> = {
    USERS: users.status === 'ready' ? users.users.length : null,
  };
  for (const [type, state] of Object.entries(lists)) {
    counts[type as ImportType] = state.status === 'ready' ? state.items.length : null;
  }
  return counts;
}

function StoppedStep({ job, why }: { job: ImportJob; why: string }) {
  const total = rowsToWrite(job);
  if (why === 'busy') {
    return (
      <View style={styles.stack}>
        <Banner kind="info" text={texts.busyText} />
        <ProgressBar
          value={total === 0 ? null : job.persistedRows / total}
          label={texts.progress(job.persistedRows, total)}
        />
        <AppText variant="bodySm" tone="secondary">
          {texts.progress(job.persistedRows, total)}
        </AppText>
      </View>
    );
  }
  return why === 'partial' ? (
    <Banner
      kind="error"
      title={texts.partialTitle}
      text={texts.partialText(job.type, job.persistedRows, total)}
    />
  ) : (
    <Banner
      kind="error"
      title={texts.failedTitle}
      text={why === 'unknown' ? texts.failedUnknown : texts.failedNothing}
    />
  );
}

function AdminImport() {
  const router = useRouter();
  const online = useIsOnline();
  const showToast = useToast();
  const { imports } = useRepositories();
  const { type: wanted } = useLocalSearchParams<{ type?: string }>();
  const initial = IMPORT_ORDER.find((type) => type === wanted) ?? null;
  const wizard = useImportWizard(initial);
  const { stage, rate } = wizard;
  const counts = useRegisteredCounts();
  const [downloading, setDownloading] = useState(false);
  const blocked = !online || rate !== null;
  const blockedHint = !online ? t.offline.writeDisabled : undefined;

  usePreventRemove(stage.kind !== 'types' && stage.kind !== 'done', () => {
    if (stage.kind === 'file' || stage.kind === 'stopped') wizard.toTypes();
    else if (stage.kind === 'preview' || stage.kind === 'errors') wizard.backToFile(stage.job.type);
    else if (stage.kind === 'confirming') wizard.toPreview(stage.job);
  });

  const download = async (type: ImportType) => {
    setDownloading(true);
    try {
      const file = await imports.template(type);
      await shareTextFile(file.fileName, file.content, 'text/csv', t.export.share);
    } catch {
      showToast(texts.templateError, 'error');
    } finally {
      setDownloading(false);
    }
  };
  const copy = async (job: ImportJob, loaded: readonly ImportRow[]) => {
    let rows = [...loaded];
    try {
      let page = await imports.rows(job.id, true, null);
      rows = [...page.items];
      while (page.nextCursor) {
        page = await imports.rows(job.id, true, page.nextCursor);
        rows.push(...page.items);
      }
    } catch {}
    await copyText(reportOf(rows.filter((row) => row.errors.length > 0)));
    showToast(texts.reportCopied);
  };

  let body;
  let footer = null;
  switch (stage.kind) {
    case 'types':
      body = <TypesStep counts={counts} onChoose={wizard.chooseType} />;
      break;
    case 'file': {
      const { type, file, problem } = stage;
      body = (
        <FileStep
          type={type}
          file={file}
          problem={problem}
          online={online}
          downloading={downloading}
          onDownload={() => void download(type)}
          onPick={() => void wizard.pickFile(type, file)}
        />
      );
      footer = (
        <Button
          testID="import-continue"
          label={texts.continue}
          disabled={!file || blocked || problem?.blocking === true}
          accessibilityHint={blockedHint}
          onPress={() => {
            if (file) void wizard.send(type, file);
          }}
        />
      );
      break;
    }
    case 'validating':
      body = <ValidatingStep />;
      footer = <Button label={texts.continue} loading onPress={() => undefined} />;
      break;
    case 'preview':
    case 'confirming': {
      const { job } = stage;
      body = <PreviewStep job={job} />;
      footer = (
        <Button
          testID="import-next"
          label={texts.continue}
          disabled={job.errorRows === 0 && blocked}
          accessibilityHint={job.errorRows === 0 ? blockedHint : undefined}
          onPress={() => (job.errorRows > 0 ? wizard.toErrors(job) : wizard.askConfirm(job))}
        />
      );
      break;
    }
    case 'errors': {
      const { job } = stage;
      body = (
        <ErrorsStep
          job={job}
          changedSince={stage.changedSince}
          onCopy={(rows) => void copy(job, rows)}
        />
      );
      footer = (
        <Button
          testID="import-send-fixed"
          label={job.validRows === 0 ? texts.sendAnother : texts.sendFixed}
          onPress={() => wizard.backToFile(job.type)}
        />
      );
      break;
    }
    case 'writing':
      body = <WritingStep job={stage.job} />;
      break;
    case 'done': {
      const { job } = stage;
      const next = nextType(job.type);
      body = (
        <StateBlock
          kind="empty"
          icon={CircleCheck}
          title={texts.doneTitle(job.type, rowsToWrite(job))}
          description={[
            texts.doneText(job.newRows, job.updateRows, unchangedRows(job)),
            next ? texts.nextInOrder(next) : null,
          ]
            .filter(Boolean)
            .join(' ')}
          actionLabel={texts.view(job.type)}
          onAction={() => router.push(LIST_ROUTE[job.type] as never)}
        />
      );
      footer = next ? (
        <Button
          testID="import-next-type"
          label={texts.importNext(next)}
          onPress={() => wizard.chooseType(next)}
        />
      ) : null;
      break;
    }
    case 'stopped': {
      const { job, why, stale } = stage;
      body = <StoppedStep job={job} why={why} />;
      footer = (
        <Button
          testID="import-retry"
          label={texts.retry}
          disabled={blocked || (why === 'busy' && !stale)}
          accessibilityHint={blockedHint}
          onPress={() => void wizard.retry(job)}
        />
      );
      break;
    }
  }

  return (
    <SafeAreaView style={styles.safeArea} edges={['bottom']}>
      <ScrollView contentContainerStyle={styles.content} keyboardShouldPersistTaps="handled">
        {rate ? <Banner kind="error" announce={false} text={rateText(rate)} /> : null}
        {body}
      </ScrollView>
      {footer ? <View style={styles.footer}>{footer}</View> : null}
      {stage.kind === 'confirming' ? (
        <Dialog
          visible
          title={texts.confirmTitle(stage.job.type, rowsToWrite(stage.job))}
          text={texts.confirmText(
            stage.job.newRows,
            stage.job.updateRows,
            unchangedRows(stage.job),
          )}
          confirmLabel={texts.importButton}
          cancelLabel={texts.back}
          onConfirm={() => void wizard.confirm(stage.job)}
          onCancel={() => wizard.toPreview(stage.job)}
        />
      ) : null}
    </SafeAreaView>
  );
}

export function ImportScreen() {
  const me = useMe();
  return canAccessManagement(me) ? <AdminImport /> : <NoPermissionScreen />;
}

const styles = StyleSheet.create({
  safeArea: { flex: 1, backgroundColor: theme.color.bg.canvas },
  content: { padding: theme.space[4], gap: theme.space[4] },
  stack: { gap: theme.space[4] },
  footer: {
    paddingVertical: theme.space[3],
    paddingHorizontal: theme.space[4],
    backgroundColor: theme.color.bg.surface,
    borderTopWidth: 1,
    borderTopColor: theme.color.border.subtle,
  },
});
