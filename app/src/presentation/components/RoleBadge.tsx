import { StyleSheet, View } from 'react-native';

import type { Role } from '@/domain/enums';
import { roleLabel } from '@/presentation/i18n';
import { theme } from '@/presentation/theme';

import { AppText } from './AppText';

export function RoleBadge({ role }: { role: Role }) {
  return (
    <View style={styles.badge}>
      <AppText variant="labelSm" style={styles.text}>
        {roleLabel[role]}
      </AppText>
    </View>
  );
}

const styles = StyleSheet.create({
  badge: {
    alignSelf: 'center',
    borderRadius: theme.radius.pill,
    paddingHorizontal: 10,
    paddingVertical: 2,
    backgroundColor: theme.color.action.primarySubtle,
  },
  text: { color: theme.color.action.primary },
});
