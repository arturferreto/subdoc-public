import ChevronLeft from 'lucide-react-native/icons/chevron-left';
import ChevronRight from 'lucide-react-native/icons/chevron-right';
import { Pressable, StyleSheet, View } from 'react-native';

import { theme } from '@/presentation/theme';

import { AppText } from './AppText';

export interface YearSwitcherProps {
  year: number;
  onChange: (year: number) => void;
  previousLabel: string;
  nextLabel: string;
  min: number;
  max: number;
}

export function YearSwitcher({
  year,
  onChange,
  previousLabel,
  nextLabel,
  min,
  max,
}: YearSwitcherProps) {
  const atMin = year <= min;
  const atMax = year >= max;
  return (
    <View style={styles.bar}>
      <Pressable
        testID="year-previous"
        accessibilityRole="button"
        accessibilityLabel={previousLabel}
        accessibilityState={{ disabled: atMin }}
        disabled={atMin}
        onPress={() => onChange(year - 1)}
        hitSlop={8}
        style={[styles.arrow, atMin && styles.disabled]}
      >
        <ChevronLeft size={theme.size.icon.lg} color={theme.color.text.primary} />
      </Pressable>
      <AppText variant="titleMd" accessibilityRole="header" accessibilityLiveRegion="polite">
        {String(year)}
      </AppText>
      <Pressable
        testID="year-next"
        accessibilityRole="button"
        accessibilityLabel={nextLabel}
        accessibilityState={{ disabled: atMax }}
        disabled={atMax}
        onPress={() => onChange(year + 1)}
        hitSlop={8}
        style={[styles.arrow, atMax && styles.disabled]}
      >
        <ChevronRight size={theme.size.icon.lg} color={theme.color.text.primary} />
      </Pressable>
    </View>
  );
}

const styles = StyleSheet.create({
  bar: { flexDirection: 'row', alignItems: 'center', justifyContent: 'space-between' },
  arrow: {
    minWidth: theme.size.touch.min,
    minHeight: theme.size.touch.min,
    alignItems: 'center',
    justifyContent: 'center',
  },
  disabled: { opacity: 0.3 },
});
