import { StyleSheet, View } from 'react-native';

import { AppText } from '@/presentation/components';
import type { TermsSection } from '@/presentation/i18n/terms-of-use';
import { theme } from '@/presentation/theme';

function Paragraph({ text }: { text: string }) {
  return (
    <AppText style={styles.flex}>
      {text.split('**').map((part, index) =>
        index % 2 === 1 ? (
          <AppText key={index} variant="bodyStrong">
            {part}
          </AppText>
        ) : (
          part
        ),
      )}
    </AppText>
  );
}

export function TermsDocument({ sections }: { sections: TermsSection[] }) {
  return sections.map((section, index) => (
    <View key={index} style={styles.section}>
      {section.title ? (
        <AppText variant="bodyStrong" accessibilityRole="header">
          {section.title}
        </AppText>
      ) : null}
      {section.body.map((block, blockIndex) =>
        typeof block === 'string' ? (
          <Paragraph key={blockIndex} text={block} />
        ) : (
          <View key={blockIndex} style={styles.section}>
            {block.map((item) => (
              <View key={item} style={styles.item}>
                <AppText>•</AppText>
                <Paragraph text={item} />
              </View>
            ))}
          </View>
        ),
      )}
    </View>
  ));
}

const styles = StyleSheet.create({
  section: { gap: theme.space[1] },
  item: { flexDirection: 'row', gap: theme.space[2] },
  flex: { flex: 1 },
});
