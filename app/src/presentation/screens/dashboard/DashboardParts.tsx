import Minus from 'lucide-react-native/icons/minus';
import TrendingDown from 'lucide-react-native/icons/trending-down';
import TrendingUp from 'lucide-react-native/icons/trending-up';
import { useState, type ReactNode } from 'react';
import { Pressable, ScrollView, StyleSheet, View } from 'react-native';

import type { Dashboard } from '@/domain/models/dashboard';
import { AppText, BottomSheet, ListCard, ListRow } from '@/presentation/components';
import { t } from '@/presentation/i18n';
import { theme } from '@/presentation/theme';

import { barLabel } from './dashboard-format';

const texts = t.dashboard;

export function Trend({ change, text }: { change: number; text: string }) {
  const Icon = change > 0 ? TrendingUp : change < 0 ? TrendingDown : Minus;
  return (
    <View style={styles.trend}>
      <Icon size={theme.size.icon.sm} color={theme.color.text.secondary} />
      <AppText variant="bodySm" tone="secondary" style={styles.flex}>
        {text}
      </AppText>
    </View>
  );
}

export function StatCard({
  label,
  value,
  note,
  onPress,
  testID,
}: {
  label: string;
  value: number;
  note: ReactNode;
  onPress?: () => void;
  testID?: string;
}) {
  const body = (
    <>
      <AppText variant="bodySm" tone="secondary">
        {label}
      </AppText>
      <AppText variant="display">{value}</AppText>
      {typeof note === 'string' ? (
        <AppText variant="bodySm" tone={onPress ? 'link' : 'secondary'}>
          {note}
        </AppText>
      ) : (
        note
      )}
    </>
  );
  return onPress ? (
    <Pressable
      testID={testID}
      accessibilityRole="button"
      accessibilityLabel={`${label}: ${value}. ${typeof note === 'string' ? note : ''}`}
      onPress={onPress}
      style={({ pressed }) => [styles.card, styles.flex, pressed && styles.pressed]}
    >
      {body}
    </Pressable>
  ) : (
    <View testID={testID} style={[styles.card, styles.flex]}>
      {body}
    </View>
  );
}

export function TeacherCard({ teacher }: { teacher: NonNullable<Dashboard['teacher']> }) {
  return (
    <View style={[styles.card, styles.teacher]}>
      <AppText variant="titleMd">{teacher.teacherName}</AppText>
      <View style={styles.row}>
        <View style={[styles.inner, styles.flex]}>
          <AppText variant="bodySm" tone="secondary">
            {texts.requested}
          </AppText>
          <AppText variant="display">{teacher.requestedCount}</AppText>
          <AppText variant="bodySm" tone="secondary">
            {texts.requestedNote}
          </AppText>
        </View>
        <View style={[styles.inner, styles.flex]}>
          <AppText variant="bodySm" tone="secondary">
            {texts.performed}
          </AppText>
          <AppText variant="display">{teacher.performedCount}</AppText>
          <AppText variant="bodySm" tone="secondary">
            {texts.performedNote}
          </AppText>
        </View>
      </View>
    </View>
  );
}

const CHART_HEIGHT = 120;

export function DashboardChart({ dashboard }: { dashboard: Dashboard }) {
  const [asTable, setAsTable] = useState(false);
  const max = Math.max(1, ...dashboard.series.map((bar) => bar.count));
  const bars = dashboard.series.map((bar) => ({
    ...bar,
    label: barLabel(dashboard.bucket, bar.start),
  }));
  const crowded = bars.length > 7;
  const chart = (
    <View style={[styles.bars, crowded && styles.barsCrowded]}>
      {bars.map((bar) => (
        <View
          key={bar.start}
          style={[styles.barColumn, crowded ? styles.barFixed : styles.flex]}
          accessible
          accessibilityLabel={texts.bar(bar.label, bar.count)}
        >
          <AppText variant="caption">{bar.count}</AppText>
          <View
            style={[
              styles.bar,
              bar.count === 0
                ? styles.barEmpty
                : { height: Math.max(4, (bar.count / max) * CHART_HEIGHT) },
            ]}
          />
          <AppText variant="caption" tone="secondary">
            {bar.label}
          </AppText>
        </View>
      ))}
    </View>
  );

  return (
    <View style={styles.card}>
      <View style={styles.chartHeader}>
        <AppText variant="bodyStrong" style={styles.flex}>
          {texts.chartTitle[dashboard.bucket]}
        </AppText>
        <Pressable accessibilityRole="button" hitSlop={12} onPress={() => setAsTable(!asTable)}>
          <AppText variant="labelMd" tone="link" style={styles.link}>
            {asTable ? texts.asChart : texts.asTable}
          </AppText>
        </Pressable>
      </View>
      {asTable ? (
        <View accessibilityRole="list">
          <View style={styles.tableRow}>
            <AppText variant="labelSm" tone="secondary" style={styles.flex}>
              {texts.tableBucket[dashboard.bucket]}
            </AppText>
            <AppText variant="labelSm" tone="secondary">
              {texts.tableCount}
            </AppText>
          </View>
          {bars.map((bar) => (
            <View key={bar.start} style={styles.tableRow}>
              <AppText variant="bodySm" style={styles.flex}>
                {bar.label}
              </AppText>
              <AppText variant="bodySm">{bar.count}</AppText>
            </View>
          ))}
        </View>
      ) : crowded ? (
        <ScrollView horizontal showsHorizontalScrollIndicator={false}>
          {chart}
        </ScrollView>
      ) : (
        chart
      )}
    </View>
  );
}

export function RequestersSheet({
  dashboard,
  onClose,
}: {
  dashboard: Dashboard;
  onClose: () => void;
}) {
  return (
    <BottomSheet
      visible
      title={texts.requestersTitle(dashboard.requestersCount)}
      onClose={onClose}
      closeLabel={t.actions.close}
    >
      <ScrollView>
        <ListCard>
          {dashboard.requesters.map((requester) => (
            <ListRow
              key={requester.teacherId}
              title={requester.teacherName}
              subtitle={texts.requesterCount(requester.count)}
            />
          ))}
        </ListCard>
      </ScrollView>
    </BottomSheet>
  );
}

export function CardSkeleton() {
  return (
    <View style={styles.card}>
      <View style={[styles.skeletonBar, styles.skeletonTitle]} />
      <View style={[styles.skeletonBar, styles.skeletonMeta]} />
      <View style={[styles.skeletonBar, styles.skeletonPill]} />
    </View>
  );
}

const styles = StyleSheet.create({
  flex: { flex: 1 },
  row: { flexDirection: 'row', gap: theme.space[3] },
  card: {
    gap: theme.space[1],
    padding: theme.space[4],
    borderRadius: theme.radius.lg,
    borderWidth: 1,
    borderColor: theme.color.border.subtle,
    backgroundColor: theme.color.bg.surface,
  },
  pressed: { backgroundColor: theme.color.bg.surfacePressed },
  teacher: { gap: theme.space[3] },
  inner: {
    gap: theme.space[1],
    padding: theme.space[3],
    borderRadius: theme.radius.md,
    borderWidth: 1,
    borderColor: theme.color.border.subtle,
  },
  trend: { flexDirection: 'row', alignItems: 'flex-start', gap: theme.space[1] },
  chartHeader: { flexDirection: 'row', alignItems: 'center', gap: theme.space[2] },
  link: { textDecorationLine: 'underline' },
  bars: {
    flexDirection: 'row',
    alignItems: 'flex-end',
    gap: theme.space[2],
    paddingTop: theme.space[3],
  },
  barsCrowded: { paddingRight: theme.space[2] },
  barColumn: { alignItems: 'center', justifyContent: 'flex-end', gap: theme.space[1] },
  barFixed: { width: 40 },
  bar: {
    alignSelf: 'stretch',
    marginHorizontal: theme.space[2],
    borderTopLeftRadius: theme.radius.sm,
    borderTopRightRadius: theme.radius.sm,
    backgroundColor: theme.color.brand.green,
  },
  barEmpty: { height: 2, backgroundColor: theme.color.border.subtle },
  tableRow: {
    flexDirection: 'row',
    paddingVertical: theme.space[2],
    borderBottomWidth: 1,
    borderBottomColor: theme.color.border.subtle,
  },
  skeletonBar: {
    height: 12,
    borderRadius: theme.radius.sm,
    backgroundColor: theme.color.bg.surfacePressed,
  },
  skeletonTitle: { width: '70%', height: 16 },
  skeletonMeta: { width: '45%' },
  skeletonPill: { width: 112, height: 24, borderRadius: theme.radius.pill },
});
