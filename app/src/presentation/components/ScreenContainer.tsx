import type { ReactNode } from 'react';
import { ScrollView, StyleSheet } from 'react-native';
import { SafeAreaView, type Edge } from 'react-native-safe-area-context';

import { theme } from '@/presentation/theme';

export interface ScreenContainerProps {
  children: ReactNode;
  edges?: Edge[];
}

export function ScreenContainer({ children, edges = ['bottom'] }: ScreenContainerProps) {
  return (
    <SafeAreaView style={styles.safeArea} edges={edges}>
      <ScrollView contentContainerStyle={styles.content} contentInsetAdjustmentBehavior="automatic">
        {children}
      </ScrollView>
    </SafeAreaView>
  );
}

const styles = StyleSheet.create({
  safeArea: { flex: 1, backgroundColor: theme.color.bg.canvas },
  content: { flexGrow: 1, padding: theme.space[4], gap: theme.space[4] },
});
