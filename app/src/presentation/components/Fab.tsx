import Plus from 'lucide-react-native/icons/plus';
import { Pressable, StyleSheet } from 'react-native';

import { theme } from '@/presentation/theme';

import { AppText } from './AppText';

export function Fab({
  label,
  onPress,
  testID,
}: {
  label: string;
  onPress: () => void;
  testID?: string;
}) {
  return (
    <Pressable
      testID={testID}
      accessibilityRole="button"
      accessibilityLabel={label}
      onPress={onPress}
      style={({ pressed }) => [styles.fab, pressed && styles.pressed]}
    >
      <Plus size={theme.size.icon.lg} color={theme.color.text.onPrimary} />
      <AppText variant="labelMd" tone="onPrimary">
        {label}
      </AppText>
    </Pressable>
  );
}

const styles = StyleSheet.create({
  fab: {
    position: 'absolute',
    right: theme.space[4],
    bottom: theme.space[4],
    flexDirection: 'row',
    alignItems: 'center',
    gap: theme.space[2],
    height: 56,
    paddingHorizontal: theme.space[5],
    borderRadius: theme.radius.pill,
    backgroundColor: theme.color.action.primary,
    ...theme.elevation[2],
  },
  pressed: { backgroundColor: theme.color.action.primaryPressed },
});
