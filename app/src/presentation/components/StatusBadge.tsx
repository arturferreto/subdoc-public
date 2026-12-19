import type { LucideIcon } from 'lucide-react-native';
import Ban from 'lucide-react-native/icons/ban';
import CalendarClock from 'lucide-react-native/icons/calendar-clock';
import CalendarX from 'lucide-react-native/icons/calendar-x';
import CheckCheck from 'lucide-react-native/icons/check-check';
import CircleCheck from 'lucide-react-native/icons/circle-check';
import Hourglass from 'lucide-react-native/icons/hourglass';
import UserRoundSearch from 'lucide-react-native/icons/user-round-search';
import { StyleSheet, View } from 'react-native';

import type { SubstitutionStatus } from '@/domain/enums';
import { statusLabel, t } from '@/presentation/i18n';
import { theme } from '@/presentation/theme';

import { AppText } from './AppText';

const looks: Record<
  SubstitutionStatus,
  { icon: LucideIcon; tone: (typeof theme.color.status)[keyof typeof theme.color.status] }
> = {
  PENDING_SUBSTITUTE: { icon: UserRoundSearch, tone: theme.color.status.pending },
  WAITING_CONFIRMATION: { icon: Hourglass, tone: theme.color.status.waiting },
  CONFIRMED: { icon: CircleCheck, tone: theme.color.status.confirmed },
  COMPLETED: { icon: CheckCheck, tone: theme.color.status.completed },
  CANCELLED: { icon: Ban, tone: theme.color.status.cancelled },
};

export function StatusBadge({
  status,
  size = 'lg',
}: {
  status: SubstitutionStatus;
  size?: 'md' | 'lg';
}) {
  const { icon: Icon, tone } = looks[status];
  return (
    <View style={[styles.badge, size === 'md' && styles.badgeMd, { backgroundColor: tone.bg }]}>
      <Icon size={size === 'md' ? 16 : 18} color={tone.fg} />
      <AppText variant={size === 'md' ? 'labelSm' : 'labelMd'} style={{ color: tone.fg }}>
        {statusLabel[status]}
      </AppText>
    </View>
  );
}

function TagBadge({
  tone,
  icon: Icon,
  label,
}: {
  tone: { bg: string; fg: string; border: string };
  icon: LucideIcon;
  label: string;
}) {
  return (
    <View
      style={[
        styles.badge,
        styles.badgeMd,
        styles.outlined,
        { backgroundColor: tone.bg, borderColor: tone.border },
      ]}
    >
      <Icon size={16} color={tone.fg} />
      <AppText variant="labelSm" style={{ color: tone.fg }}>
        {label}
      </AppText>
    </View>
  );
}

export function ReviewBadge() {
  return <TagBadge tone={theme.color.tag.review} icon={CalendarClock} label={t.review.badge} />;
}

export function OverdueBadge() {
  return <TagBadge tone={theme.color.tag.overdue} icon={CalendarX} label={t.week.overdue} />;
}

const styles = StyleSheet.create({
  badge: {
    alignSelf: 'flex-start',
    flexDirection: 'row',
    alignItems: 'center',
    gap: 6,
    height: 34,
    paddingHorizontal: theme.space[3],
    borderRadius: theme.radius.pill,
  },
  badgeMd: { height: 28, paddingHorizontal: 10 },
  outlined: { borderWidth: 1 },
});
