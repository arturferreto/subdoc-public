import { Stack } from 'expo-router';
import X from 'lucide-react-native/icons/x';
import { Pressable, StyleSheet } from 'react-native';

import { AppText } from '@/presentation/components';
import { t } from '@/presentation/i18n';
import { theme } from '@/presentation/theme';

export function FormHeader({
  testID,
  onClose,
  step,
}: {
  testID: string;
  onClose: () => void;
  step?: string;
}) {
  return (
    <Stack.Screen
      options={{
        headerLeft: () => (
          <Pressable
            testID={testID}
            accessibilityRole="button"
            accessibilityLabel={t.newSubstitution.close}
            onPress={onClose}
            hitSlop={8}
            style={styles.close}
          >
            <X size={theme.size.icon.lg} color={theme.color.text.primary} />
          </Pressable>
        ),
        headerRight: step
          ? () => (
              <AppText variant="labelSm" tone="secondary">
                {step}
              </AppText>
            )
          : undefined,
      }}
    />
  );
}

const styles = StyleSheet.create({
  close: {
    minWidth: theme.size.touch.min,
    minHeight: theme.size.touch.min,
    alignItems: 'center',
    justifyContent: 'center',
  },
});
