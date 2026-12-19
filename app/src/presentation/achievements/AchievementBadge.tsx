import type { LucideIcon } from 'lucide-react-native';
import AlarmClockCheck from 'lucide-react-native/icons/alarm-clock-check';
import ArrowLeftRight from 'lucide-react-native/icons/arrow-left-right';
import CalendarCheck from 'lucide-react-native/icons/calendar-check';
import CalendarRange from 'lucide-react-native/icons/calendar-range';
import Gem from 'lucide-react-native/icons/gem';
import GraduationCap from 'lucide-react-native/icons/graduation-cap';
import HandHelping from 'lucide-react-native/icons/hand-helping';
import LifeBuoy from 'lucide-react-native/icons/life-buoy';
import Lock from 'lucide-react-native/icons/lock';
import Medal from 'lucide-react-native/icons/medal';
import SunMoon from 'lucide-react-native/icons/sun-moon';
import Users from 'lucide-react-native/icons/users';
import Zap from 'lucide-react-native/icons/zap';
import { StyleSheet, View } from 'react-native';

import {
  milestoneLevel,
  type AchievementCode,
  type AchievementLevel,
} from '@/domain/models/achievement';
import { theme } from '@/presentation/theme';

const icons: Record<AchievementCode, LucideIcon> = {
  FIRST_SUBSTITUTION: HandHelping,
  FIRST_SWAP: ArrowLeftRight,
  LEVEL_BRONZE: Medal,
  LEVEL_SILVER: Medal,
  LEVEL_GOLD: Medal,
  LEVEL_DIAMOND: Gem,
  LIFESAVER: LifeBuoy,
  LAST_MINUTE: AlarmClockCheck,
  QUICK_RESPONSE: Zap,
  SUPPORT_NETWORK: Users,
  MULTI_COURSE: GraduationCap,
  ALL_SHIFTS: SunMoon,
  SATURDAY_CLASS: CalendarCheck,
  PLANNER: CalendarRange,
};

const levelColors: Record<AchievementLevel, { bg: string; fg: string; ring: string }> = {
  BRONZE: theme.color.achievement.bronze,
  SILVER: theme.color.achievement.silver,
  GOLD: theme.color.achievement.gold,
  DIAMOND: theme.color.achievement.diamond,
};

const unlockedColors = { bg: theme.color.action.primarySubtle, fg: theme.color.action.primary };
const lockedColors = { bg: theme.color.bg.surfacePressed, fg: theme.color.text.tertiary };

export type BadgeSize = 32 | 40 | 48 | 64 | 96;

export function AchievementBadge({
  code,
  unlocked,
  size,
  lockMark = false,
}: {
  code: AchievementCode;
  unlocked: boolean;
  size: BadgeSize;
  lockMark?: boolean;
}) {
  const level = milestoneLevel(code);
  const colors = !unlocked ? lockedColors : level ? levelColors[level] : unlockedColors;
  const Icon = icons[code];
  const mark = size >= 64 ? 28 : 20;
  return (
    <View
      accessible={false}
      importantForAccessibility="no-hide-descendants"
      style={[
        styles.badge,
        { width: size, height: size, backgroundColor: colors.bg },
        unlocked && level
          ? { borderWidth: size >= 64 ? 3 : 2, borderColor: levelColors[level].ring }
          : null,
      ]}
    >
      <Icon size={size / 2} color={colors.fg} />
      {lockMark && !unlocked ? (
        <View style={[styles.mark, { width: mark, height: mark }]}>
          <Lock size={size >= 64 ? 16 : 12} color={theme.color.text.secondary} />
        </View>
      ) : null}
    </View>
  );
}

const styles = StyleSheet.create({
  badge: { borderRadius: theme.radius.pill, alignItems: 'center', justifyContent: 'center' },
  mark: {
    position: 'absolute',
    right: -3,
    bottom: -3,
    borderRadius: theme.radius.pill,
    borderWidth: 1,
    borderColor: theme.color.border.subtle,
    backgroundColor: theme.color.bg.surface,
    alignItems: 'center',
    justifyContent: 'center',
  },
});
