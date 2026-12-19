import type { LucideIcon } from 'lucide-react-native';
import CircleAlert from 'lucide-react-native/icons/circle-alert';
import Hourglass from 'lucide-react-native/icons/hourglass';
import Info from 'lucide-react-native/icons/info';
import TriangleAlert from 'lucide-react-native/icons/triangle-alert';
import WifiOff from 'lucide-react-native/icons/wifi-off';
import X from 'lucide-react-native/icons/x';
import { Pressable, StyleSheet, View } from 'react-native';

import { theme } from '@/presentation/theme';

import { AppText } from './AppText';

export type BannerKind = 'info' | 'action' | 'warning' | 'error' | 'offline';

const icons: Record<BannerKind, LucideIcon> = {
  info: Info,
  action: Hourglass,
  warning: TriangleAlert,
  error: CircleAlert,
  offline: WifiOff,
};

const tones: Record<BannerKind, { bg: string; fg: string }> = {
  info: theme.color.feedback.info,
  action: theme.color.status.waiting,
  warning: theme.color.feedback.warning,
  error: theme.color.feedback.error,
  offline: theme.color.feedback.warning,
};

export interface BannerProps {
  kind: BannerKind;
  text: string;
  action?: { label: string; onPress: () => void } | null;
  icon?: LucideIcon;
  dismiss?: { label: string; onPress: () => void } | null;
  title?: string;
  announce?: boolean;
}

export function Banner({ kind, text, action, icon, dismiss, title, announce = true }: BannerProps) {
  const Icon = icon ?? icons[kind];
  const tone = tones[kind];
  return (
    <View
      style={[styles.banner, { backgroundColor: tone.bg }]}
      accessibilityRole="alert"
      accessibilityLiveRegion={announce ? 'polite' : 'none'}
    >
      <Icon size={theme.size.icon.md} color={tone.fg} />
      <View style={styles.body}>
        {title ? (
          <AppText variant="bodyStrong" style={{ color: tone.fg }}>
            {title}
          </AppText>
        ) : null}
        {text.split('\n\n').map((paragraph) => (
          <AppText key={paragraph} variant="bodySm" style={{ color: tone.fg }}>
            {paragraph}
          </AppText>
        ))}
        {action ? (
          <Pressable
            accessibilityRole="button"
            onPress={action.onPress}
            hitSlop={12}
            style={styles.action}
          >
            <AppText variant="labelMd" style={{ color: tone.fg }}>
              {action.label}
            </AppText>
          </Pressable>
        ) : null}
      </View>
      {dismiss ? (
        <Pressable
          accessibilityRole="button"
          accessibilityLabel={dismiss.label}
          onPress={dismiss.onPress}
          hitSlop={12}
        >
          <X size={theme.size.icon.md} color={tone.fg} />
        </Pressable>
      ) : null}
    </View>
  );
}

const styles = StyleSheet.create({
  banner: {
    flexDirection: 'row',
    alignItems: 'flex-start',
    gap: theme.space[2],
    paddingHorizontal: theme.space[4],
    paddingVertical: theme.space[3],
    borderRadius: theme.radius.md,
  },
  body: { flex: 1, gap: theme.space[2] },
  action: { alignSelf: 'flex-start', minHeight: theme.size.touch.min, justifyContent: 'center' },
});
