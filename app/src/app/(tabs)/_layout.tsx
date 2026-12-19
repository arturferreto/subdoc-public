import { Tabs } from 'expo-router';
import Bell from 'lucide-react-native/icons/bell';
import CalendarDays from 'lucide-react-native/icons/calendar-days';
import CircleUser from 'lucide-react-native/icons/circle-user';
import LayoutGrid from 'lucide-react-native/icons/layout-grid';
import History from 'lucide-react-native/icons/rotate-ccw-clock';
import { StyleSheet } from 'react-native';

import { Celebration } from '@/presentation/achievements/Celebration';
import { unreadBadge, useUnreadCount } from '@/presentation/hooks/useNotifications';
import { t } from '@/presentation/i18n';
import { canAccessManagement } from '@/presentation/navigation/guards';
import { theme } from '@/presentation/theme';
import { useMe } from '@/presentation/session/SessionContext';

const iconSize = theme.size.icon.lg;

export default function TabsLayout() {
  const me = useMe();
  const showManagement = canAccessManagement(me);
  const unread = useUnreadCount(me?.id);

  return (
    <>
      <Tabs
        screenOptions={{
          headerTintColor: theme.color.text.primary,
          headerTitleStyle: { fontFamily: theme.type.title.md.fontFamily },
          headerStyle: { backgroundColor: theme.color.bg.surface },
          sceneStyle: { backgroundColor: theme.color.bg.canvas },
          tabBarActiveTintColor: theme.color.action.primary,
          tabBarInactiveTintColor: theme.color.text.secondary,
          tabBarLabelStyle: { fontFamily: theme.type.label.sm.fontFamily },
          tabBarAllowFontScaling: true,
          tabBarStyle: { backgroundColor: theme.color.bg.surface },
        }}
      >
        <Tabs.Screen
          name="index"
          options={{
            title: t.tabs.week,
            headerShown: false,
            tabBarIcon: ({ color }) => <CalendarDays color={color} size={iconSize} />,
          }}
        />
        <Tabs.Screen
          name="history"
          options={{
            title: t.tabs.history,
            headerShown: false,
            tabBarIcon: ({ color }) => <History color={color} size={iconSize} />,
          }}
        />
        <Tabs.Screen
          name="notifications"
          options={{
            title: t.tabs.notifications,
            headerShown: false,
            tabBarBadge: unreadBadge(unread),
            tabBarBadgeStyle: styles.badge,
            tabBarAccessibilityLabel: unread === 0 ? undefined : t.notifications.tabUnread(unread),
            tabBarIcon: ({ color }) => <Bell color={color} size={iconSize} />,
          }}
        />
        <Tabs.Screen
          name="management"
          options={{
            title: t.tabs.management,
            headerShown: false,
            href: showManagement ? undefined : null,
            tabBarIcon: ({ color }) => <LayoutGrid color={color} size={iconSize} />,
          }}
        />
        <Tabs.Screen
          name="profile"
          options={{
            title: t.tabs.profile,
            headerShown: false,
            tabBarIcon: ({ color }) => <CircleUser color={color} size={iconSize} />,
          }}
        />
      </Tabs>
      {me ? <Celebration meId={me.id} /> : null}
    </>
  );
}

const styles = StyleSheet.create({
  badge: {
    backgroundColor: theme.color.action.destructive,
    color: theme.color.text.onPrimary,
    fontFamily: theme.type.label.sm.fontFamily,
  },
});
