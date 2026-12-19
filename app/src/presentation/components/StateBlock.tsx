import type { LucideIcon } from 'lucide-react-native';
import Bell from 'lucide-react-native/icons/bell';
import Inbox from 'lucide-react-native/icons/inbox';
import Lock from 'lucide-react-native/icons/lock';
import Smartphone from 'lucide-react-native/icons/smartphone';
import TriangleAlert from 'lucide-react-native/icons/triangle-alert';
import WifiOff from 'lucide-react-native/icons/wifi-off';
import type { ReactNode } from 'react';
import { StyleSheet, View } from 'react-native';

import { theme } from '@/presentation/theme';

import { AppText } from './AppText';
import { Button } from './Button';

export type StateKind =
  'empty' | 'error' | 'offline' | 'noPermission' | 'locked' | 'update' | 'notifications';

const icons: Record<StateKind, LucideIcon> = {
  empty: Inbox,
  error: TriangleAlert,
  offline: WifiOff,
  noPermission: Lock,
  locked: Lock,
  update: Smartphone,
  notifications: Bell,
};

const neutral = { bg: theme.color.action.primarySubtle, fg: theme.color.action.primary };

const tones: Record<StateKind, { bg: string; fg: string }> = {
  empty: neutral,
  error: theme.color.feedback.error,
  offline: theme.color.feedback.warning,
  noPermission: neutral,
  locked: neutral,
  update: neutral,
  notifications: neutral,
};

const sizes = {
  md: { circle: 80, icon: 40, title: 'titleMd', text: 'bodySm', gap: theme.space[3] },
  lg: { circle: 96, icon: 48, title: 'titleLg', text: 'bodyMd', gap: theme.space[4] },
} as const;

export interface StateBlockProps {
  kind: StateKind;
  title: string;
  description?: string;
  icon?: LucideIcon;
  size?: 'md' | 'lg';
  code?: string;
  children?: ReactNode;
  actionLabel?: string;
  onAction?: () => void;
  actions?: ReactNode;
}

export function StateBlock({
  kind,
  title,
  description,
  icon,
  size = 'md',
  code,
  children,
  actionLabel,
  onAction,
  actions,
}: StateBlockProps) {
  const Icon = icon ?? icons[kind];
  const tone = tones[kind];
  const metrics = sizes[size];

  return (
    <View style={styles.container} accessibilityRole={kind === 'error' ? 'alert' : undefined}>
      <View style={[styles.header, { gap: metrics.gap }]}>
        <View
          style={[
            styles.circle,
            {
              width: metrics.circle,
              height: metrics.circle,
              backgroundColor: tone.bg,
            },
          ]}
          accessible={false}
          importantForAccessibility="no-hide-descendants"
        >
          <Icon size={metrics.icon} color={tone.fg} />
        </View>
        <View style={[styles.texts, { gap: metrics.gap }]}>
          <AppText variant={metrics.title} accessibilityRole="header" style={styles.center}>
            {title}
          </AppText>
          {description ? (
            <AppText variant={metrics.text} tone="secondary" style={styles.center}>
              {description}
            </AppText>
          ) : null}
        </View>
      </View>
      {children ? <View style={styles.children}>{children}</View> : null}
      {actions ? (
        <View
          style={
            children ? styles.actionsAfterChildren : [styles.actions, { marginTop: metrics.gap }]
          }
        >
          {actions}
        </View>
      ) : actionLabel && onAction ? (
        <View style={[styles.actions, { marginTop: metrics.gap }]}>
          <Button variant="secondary" compact label={actionLabel} onPress={onAction} />
        </View>
      ) : null}
      {code ? (
        <AppText
          variant="caption"
          tone="tertiary"
          selectable
          style={[styles.code, { marginTop: metrics.gap }]}
        >
          {code}
        </AppText>
      ) : null}
    </View>
  );
}

const styles = StyleSheet.create({
  container: { paddingVertical: theme.space[8], paddingHorizontal: theme.space[4] },
  header: { alignItems: 'center' },
  circle: { borderRadius: theme.radius.pill, alignItems: 'center', justifyContent: 'center' },
  texts: { alignItems: 'center' },
  center: { textAlign: 'center' },
  children: { marginTop: theme.space[12] },
  actions: { gap: theme.space[2] },
  actionsAfterChildren: { marginTop: theme.space[4], gap: theme.space[2] },
  code: { textAlign: 'center' },
});
