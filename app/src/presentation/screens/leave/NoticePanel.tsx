import CircleAlert from 'lucide-react-native/icons/circle-alert';
import TriangleAlert from 'lucide-react-native/icons/triangle-alert';
import type { ReactNode } from 'react';
import { Pressable, StyleSheet, View } from 'react-native';

import { AppText } from '@/presentation/components';
import { theme } from '@/presentation/theme';

export function NoticePanel({
  kind,
  title,
  lines = [],
  actions = [],
  testID,
  children,
}: {
  kind: 'warning' | 'error';
  title: string;
  lines?: readonly string[];
  actions?: readonly { label: string; onPress: () => void; testID?: string }[];
  testID?: string;
  children?: ReactNode;
}) {
  const tone = theme.color.feedback[kind];
  const Icon = kind === 'warning' ? TriangleAlert : CircleAlert;
  return (
    <View
      style={[styles.panel, { backgroundColor: tone.bg }]}
      accessibilityRole={kind === 'error' ? 'alert' : undefined}
      testID={testID}
    >
      <View style={styles.head}>
        <Icon size={theme.size.icon.md} color={tone.fg} />
        <AppText variant="bodyStrong" style={[styles.flex, { color: tone.fg }]}>
          {title}
        </AppText>
      </View>
      {children}
      {lines.map((line, index) => (
        <AppText key={`${index}-${line}`} variant="bodySm" style={{ color: tone.fg }}>
          {line}
        </AppText>
      ))}
      {actions.length > 0 ? (
        <View style={styles.actions}>
          {actions.map((action) => (
            <Pressable
              key={action.label}
              testID={action.testID}
              accessibilityRole="button"
              hitSlop={12}
              onPress={action.onPress}
            >
              <AppText variant="labelMd" style={[styles.link, { color: tone.fg }]}>
                {action.label}
              </AppText>
            </Pressable>
          ))}
        </View>
      ) : null}
    </View>
  );
}

const styles = StyleSheet.create({
  panel: { gap: theme.space[2], padding: theme.space[4], borderRadius: theme.radius.md },
  head: { flexDirection: 'row', alignItems: 'center', gap: theme.space[2] },
  flex: { flex: 1 },
  actions: { flexDirection: 'row', flexWrap: 'wrap', gap: theme.space[4] },
  link: { textDecorationLine: 'underline' },
});
