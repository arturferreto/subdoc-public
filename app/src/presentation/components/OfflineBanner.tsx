import WifiOff from 'lucide-react-native/icons/wifi-off';
import { StyleSheet, View } from 'react-native';

import { t } from '@/presentation/i18n';
import { theme } from '@/presentation/theme';

import { AppText } from './AppText';

export function OfflineBanner({ text = t.offline.banner }: { text?: string }) {
  return (
    <View style={styles.banner} accessibilityRole="alert" accessibilityLiveRegion="polite">
      <WifiOff size={theme.size.icon.md} color={theme.color.feedback.warning.fg} />
      <AppText variant="bodySm" style={styles.text}>
        {text}
      </AppText>
    </View>
  );
}

const styles = StyleSheet.create({
  banner: {
    flexDirection: 'row',
    alignItems: 'center',
    gap: theme.space[2],
    paddingHorizontal: theme.space[4],
    paddingVertical: theme.space[3],
    backgroundColor: theme.color.feedback.warning.bg,
  },
  text: { flex: 1, color: theme.color.feedback.warning.fg },
});
