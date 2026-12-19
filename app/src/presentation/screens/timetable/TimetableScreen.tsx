import CalendarRange from 'lucide-react-native/icons/calendar-range';
import UserRound from 'lucide-react-native/icons/user-round';
import { ActivityIndicator, ScrollView, StyleSheet, View } from 'react-native';

import {
  AppText,
  Button,
  ListCard,
  ListRow,
  OfflineBanner,
  SectionHeader,
  SegmentedControl,
  SelectField,
  StateBlock,
  SwitchRow,
  type SheetOption,
} from '@/presentation/components';
import { t } from '@/presentation/i18n';
import { theme } from '@/presentation/theme';

import type { CatalogSection } from '../catalog/CatalogListScreen';

export type TimetableBy = 'class' | 'teacher';

export interface TimetableScreenProps {
  status: { status: 'loading' } | { status: 'error'; code: string } | { status: 'ready' };
  by: TimetableBy;
  onByChange: (by: TimetableBy) => void;
  options: readonly SheetOption<string>[];
  selectedId: string | null;
  onSelect: (id: string) => void;
  sections: readonly CatalogSection[];
  total: number;
  showInactive: boolean;
  onShowInactiveChange: (value: boolean) => void;
  offline: boolean;
  highlightId: string | null;
  onOpen: (id: string) => void;
  onAdd: () => void;
  onRetry: () => void;
  onImport: (() => void) | null;
}

export function TimetableScreen({
  status,
  by,
  onByChange,
  options,
  selectedId,
  onSelect,
  sections,
  total,
  showInactive,
  onShowInactiveChange,
  offline,
  highlightId,
  onOpen,
  onAdd,
  onRetry,
  onImport,
}: TimetableScreenProps) {
  if (status.status === 'error') {
    return (
      <View style={styles.screen}>
        <StateBlock
          kind="error"
          title={t.states.errorTitle}
          code={`ERR-TIMETABLE-${status.code}`}
          actionLabel={t.states.retry}
          onAction={onRetry}
        />
      </View>
    );
  }

  const shown = sections.reduce((sum, section) => sum + section.rows.length, 0);
  const byClass = by === 'class';

  function body() {
    if (status.status === 'loading') {
      return (
        <View style={styles.loading} accessibilityLiveRegion="polite">
          <ActivityIndicator color={theme.color.action.primary} />
          <AppText variant="bodySm" tone="secondary">
            {t.states.loading}
          </AppText>
        </View>
      );
    }
    if (!selectedId && onImport) {
      return (
        <StateBlock
          kind="empty"
          icon={CalendarRange}
          title={t.timetable.noneTitle}
          description={t.timetable.noneText}
          actions={<Button compact label={t.imports.importCsv} onPress={onImport} />}
        />
      );
    }
    if (!selectedId) {
      return (
        <StateBlock
          kind="empty"
          icon={byClass ? CalendarRange : UserRound}
          title={byClass ? t.timetable.pickClassTitle : t.timetable.pickTeacherTitle}
          description={byClass ? t.timetable.pickClassText : t.timetable.pickTeacherText}
        />
      );
    }
    if (total === 0) {
      return (
        <StateBlock
          kind="empty"
          icon={CalendarRange}
          title={
            byClass
              ? t.timetable.emptyClassTitle
              : t.timetable.emptyTeacherTitle(
                  options.find((option) => option.value === selectedId)?.label ?? null,
                )
          }
          description={t.timetable.emptyText}
          actions={<Button compact label={t.timetable.add} onPress={onAdd} disabled={offline} />}
        />
      );
    }
    if (shown === 0) {
      return (
        <StateBlock
          kind="empty"
          title={t.catalog.allInactiveTitle}
          description={t.catalog.allInactiveText}
          actions={
            <Button
              compact
              variant="secondary"
              label={t.catalog.showInactive}
              onPress={() => onShowInactiveChange(true)}
            />
          }
        />
      );
    }
    return sections.map((section) =>
      section.rows.length === 0 ? null : (
        <View key={section.key} style={styles.section}>
          <SectionHeader title={section.title ?? ''} />
          <ListCard>
            {section.rows.map((row) => (
              <ListRow
                key={row.id}
                testID={`row-${row.id}`}
                title={row.title}
                subtitle={row.subtitle}
                inactive={row.inactive}
                inactiveLabel={t.catalog.inactive}
                highlighted={row.id === highlightId}
                onPress={() => onOpen(row.id)}
              />
            ))}
          </ListCard>
        </View>
      ),
    );
  }

  return (
    <View style={styles.screen}>
      {offline ? <OfflineBanner /> : null}
      <ScrollView contentContainerStyle={styles.content} keyboardShouldPersistTaps="handled">
        <SegmentedControl<TimetableBy>
          label={t.timetable.byLabel}
          value={by}
          onChange={onByChange}
          options={[
            { value: 'class', label: t.timetable.by.class },
            { value: 'teacher', label: t.timetable.by.teacher },
          ]}
        />
        <SelectField
          testID="timetable-select"
          label={byClass ? t.timetable.classLabel : t.timetable.teacherLabel}
          value={selectedId}
          valueLabel={options.find((option) => option.value === selectedId)?.label ?? null}
          placeholder={byClass ? t.timetable.classPlaceholder : t.timetable.teacherPlaceholder}
          options={options}
          onChange={onSelect}
          closeLabel={t.catalog.close}
          emptyText={byClass ? t.timetable.noClasses : t.timetable.noTeachers}
          search={
            options.length > 8
              ? { label: t.catalog.filterLabel, clearLabel: t.catalog.clearSearch }
              : undefined
          }
        />
        {selectedId && total > 0 ? (
          <SwitchRow
            testID="show-inactive"
            label={t.catalog.showInactive}
            value={showInactive}
            onValueChange={onShowInactiveChange}
          />
        ) : null}
        {body()}
      </ScrollView>
    </View>
  );
}

const styles = StyleSheet.create({
  screen: { flex: 1, backgroundColor: theme.color.bg.canvas },
  content: { padding: theme.space[4], gap: theme.space[3], flexGrow: 1 },
  section: { gap: theme.space[2] },
  loading: {
    flexDirection: 'row',
    alignItems: 'center',
    gap: theme.space[3],
    paddingVertical: theme.space[6],
    justifyContent: 'center',
  },
});
