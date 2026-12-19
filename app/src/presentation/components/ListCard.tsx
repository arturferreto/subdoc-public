import type { LucideIcon } from 'lucide-react-native';
import ChevronRight from 'lucide-react-native/icons/chevron-right';
import Minus from 'lucide-react-native/icons/minus';
import { Children, Fragment, type ReactNode } from 'react';
import { Pressable, StyleSheet, View } from 'react-native';

import { theme } from '@/presentation/theme';

import { AppText } from './AppText';

export function ListCard({ children }: { children: ReactNode }) {
  const rows = Children.toArray(children);
  return (
    <View style={styles.card}>
      {rows.map((row, index) => (
        <Fragment key={index}>
          {index > 0 ? <View style={styles.divider} /> : null}
          {row}
        </Fragment>
      ))}
    </View>
  );
}

export interface ListRowProps {
  title: string;
  subtitle?: string;
  icon?: LucideIcon;
  inactive?: boolean;
  inactiveLabel?: string;
  highlighted?: boolean;
  disabled?: boolean;
  onPress?: () => void;
  testID?: string;
}

export function ListRow({
  title,
  subtitle,
  icon: Icon,
  inactive = false,
  inactiveLabel,
  highlighted = false,
  disabled = false,
  onPress,
  testID,
}: ListRowProps) {
  return (
    <Pressable
      testID={testID}
      accessibilityRole="button"
      accessibilityState={{ disabled }}
      disabled={disabled}
      accessibilityLabel={[title, subtitle, inactive ? inactiveLabel : null]
        .filter(Boolean)
        .join(', ')}
      onPress={onPress}
      style={({ pressed }) => [
        styles.row,
        highlighted && styles.highlighted,
        pressed && styles.pressed,
      ]}
    >
      {Icon ? <Icon size={theme.size.icon.lg} color={theme.color.action.primary} /> : null}
      <View style={[styles.texts, inactive && styles.inactive]}>
        <AppText variant="bodyMd">{title}</AppText>
        {subtitle ? (
          <AppText variant="bodySm" tone="secondary">
            {subtitle}
          </AppText>
        ) : null}
      </View>
      {inactive && inactiveLabel ? <Tag label={inactiveLabel} /> : null}
      {disabled ? null : (
        <ChevronRight size={theme.size.icon.md} color={theme.color.text.secondary} />
      )}
    </Pressable>
  );
}

export function Tag({ label }: { label: string }) {
  return (
    <View style={styles.tag}>
      <Minus size={theme.size.icon.sm} color={theme.color.text.secondary} />
      <AppText variant="labelSm" tone="secondary">
        {label}
      </AppText>
    </View>
  );
}

export function SectionHeader({ title }: { title: string }) {
  return (
    <AppText variant="overline" tone="secondary" accessibilityRole="header" style={styles.section}>
      {title}
    </AppText>
  );
}

const styles = StyleSheet.create({
  card: {
    backgroundColor: theme.color.bg.surface,
    borderRadius: theme.radius.lg,
    borderWidth: 1,
    borderColor: theme.color.border.subtle,
    overflow: 'hidden',
  },
  divider: { height: 1, backgroundColor: theme.color.border.subtle },
  row: {
    minHeight: theme.size.touch.comfortable,
    flexDirection: 'row',
    alignItems: 'center',
    gap: theme.space[3],
    paddingHorizontal: theme.space[4],
    paddingVertical: theme.space[3],
  },
  pressed: { backgroundColor: theme.color.bg.surfacePressed },
  highlighted: { backgroundColor: theme.color.action.primarySubtle },
  texts: { flex: 1, gap: theme.space[1] },
  inactive: { opacity: 0.6 },
  tag: {
    flexDirection: 'row',
    alignItems: 'center',
    gap: theme.space[1],
    paddingHorizontal: theme.space[2],
    paddingVertical: 2,
    borderRadius: theme.radius.pill,
    borderWidth: 1,
    borderColor: theme.color.border.input,
  },
  section: { marginTop: theme.space[2] },
});
