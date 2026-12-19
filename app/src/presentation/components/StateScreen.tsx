import type { ReactNode } from 'react';
import { ScrollView, StyleSheet } from 'react-native';
import { SafeAreaView } from 'react-native-safe-area-context';

import { theme } from '@/presentation/theme';

import { StateBlock, type StateBlockProps } from './StateBlock';

export interface StateScreenProps extends StateBlockProps {
  banner?: ReactNode;
}

export function StateScreen({ banner, ...block }: StateScreenProps) {
  return (
    <SafeAreaView style={styles.safeArea} edges={['top', 'bottom']}>
      {banner}
      <ScrollView contentContainerStyle={styles.content}>
        <StateBlock {...block} />
      </ScrollView>
    </SafeAreaView>
  );
}

const styles = StyleSheet.create({
  safeArea: { flex: 1, backgroundColor: theme.color.bg.surface },
  content: { flexGrow: 1, justifyContent: 'center' },
});
