import { useRouter } from 'expo-router';
import Calendar1 from 'lucide-react-native/icons/calendar-1';
import CalendarRange from 'lucide-react-native/icons/calendar-range';
import { StyleSheet, View } from 'react-native';

import { BottomSheet, ListRow } from '@/presentation/components';
import { t } from '@/presentation/i18n';
import { theme } from '@/presentation/theme';

const texts = t.leave.choice;

export function RecordChoiceSheet({ isAdmin, onClose }: { isAdmin: boolean; onClose: () => void }) {
  const router = useRouter();
  const open = (pathname: '/substitutions/new' | '/leaves/new') => {
    onClose();
    router.push(pathname);
  };
  return (
    <BottomSheet visible title={texts.title} onClose={onClose} closeLabel={t.leave.close}>
      <View style={styles.options}>
        <View style={styles.option}>
          <ListRow
            testID="new-lesson"
            icon={Calendar1}
            title={texts.lesson}
            subtitle={texts.lessonText}
            onPress={() => open('/substitutions/new')}
          />
        </View>
        <View style={styles.option}>
          <ListRow
            testID="new-leave"
            icon={CalendarRange}
            title={texts.leave}
            subtitle={isAdmin ? texts.leaveTextOther : texts.leaveText}
            onPress={() => open('/leaves/new')}
          />
        </View>
      </View>
    </BottomSheet>
  );
}

const styles = StyleSheet.create({
  options: { gap: theme.space[4] },
  option: { borderBottomWidth: 1, borderBottomColor: theme.color.border.subtle },
});
