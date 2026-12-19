import Search from 'lucide-react-native/icons/search';
import X from 'lucide-react-native/icons/x';
import { Pressable, StyleSheet, TextInput, View } from 'react-native';

import { theme } from '@/presentation/theme';

export interface SearchFieldProps {
  label: string;
  value: string;
  onChangeText: (text: string) => void;
  clearLabel: string;
}

export function SearchField({ label, value, onChangeText, clearLabel }: SearchFieldProps) {
  return (
    <View style={styles.box}>
      <Search size={theme.size.icon.md} color={theme.color.text.secondary} />
      <TextInput
        accessibilityLabel={label}
        placeholder={label}
        placeholderTextColor={theme.color.text.tertiary}
        value={value}
        onChangeText={onChangeText}
        autoCapitalize="none"
        autoCorrect={false}
        returnKeyType="search"
        maxFontSizeMultiplier={theme.fontScale.maxMultiplier}
        style={styles.input}
      />
      {value ? (
        <Pressable
          accessibilityRole="button"
          accessibilityLabel={clearLabel}
          onPress={() => onChangeText('')}
          hitSlop={12}
        >
          <X size={theme.size.icon.md} color={theme.color.text.secondary} />
        </Pressable>
      ) : null}
    </View>
  );
}

const styles = StyleSheet.create({
  box: {
    minHeight: theme.size.touch.min,
    flexDirection: 'row',
    alignItems: 'center',
    gap: theme.space[2],
    paddingHorizontal: theme.space[3],
    borderRadius: theme.radius.md,
    backgroundColor: theme.color.bg.surfacePressed,
  },
  input: { ...theme.type.body.md, flex: 1, color: theme.color.text.primary },
});
