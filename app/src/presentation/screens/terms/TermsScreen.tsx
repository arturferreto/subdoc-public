import CircleCheck from 'lucide-react-native/icons/circle-check';
import { ScrollView, StyleSheet, View } from 'react-native';
import { SafeAreaView } from 'react-native-safe-area-context';

import type { TermsAcceptance } from '@/domain/models/terms';
import { AppText } from '@/presentation/components';
import { formatDateTime } from '@/presentation/format/date-time';
import { t } from '@/presentation/i18n';
import type { TermsSection } from '@/presentation/i18n/terms-of-use';
import { theme } from '@/presentation/theme';

import { TermsDocument } from './TermsDocument';

export interface TermsScreenProps {
  acceptance: TermsAcceptance;
  sections: TermsSection[];
}

export function TermsScreen({ acceptance, sections }: TermsScreenProps) {
  return (
    <SafeAreaView style={styles.safeArea} edges={['bottom']}>
      <ScrollView contentContainerStyle={styles.content}>
        <View style={styles.accepted}>
          <CircleCheck size={theme.size.icon.md} color={theme.color.action.primary} />
          <AppText variant="bodySm" style={styles.flex}>
            {t.termsOfUse.accepted(
              acceptance.version,
              formatDateTime(new Date(acceptance.acceptedAt)),
            )}
          </AppText>
        </View>
        <TermsDocument sections={sections} />
      </ScrollView>
    </SafeAreaView>
  );
}

const styles = StyleSheet.create({
  safeArea: { flex: 1, backgroundColor: theme.color.bg.canvas },
  flex: { flex: 1 },
  content: {
    paddingHorizontal: theme.space[4],
    paddingTop: theme.space[4],
    paddingBottom: theme.space[6],
    gap: theme.space[3],
  },
  accepted: {
    flexDirection: 'row',
    alignItems: 'center',
    gap: theme.space[2],
    padding: theme.space[3],
    borderRadius: theme.radius.md,
    backgroundColor: theme.color.bg.surfacePressed,
  },
});
