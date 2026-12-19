import type { LucideIcon } from 'lucide-react-native';
import AlarmClock from 'lucide-react-native/icons/alarm-clock';
import Award from 'lucide-react-native/icons/award';
import Ban from 'lucide-react-native/icons/ban';
import Bell from 'lucide-react-native/icons/bell';
import CalendarClock from 'lucide-react-native/icons/calendar-clock';
import CircleCheck from 'lucide-react-native/icons/circle-check';
import CircleX from 'lucide-react-native/icons/circle-x';
import FilePlus from 'lucide-react-native/icons/file-plus';
import FileUser from 'lucide-react-native/icons/file-user';
import HandHelping from 'lucide-react-native/icons/hand-helping';
import Megaphone from 'lucide-react-native/icons/megaphone';
import Medal from 'lucide-react-native/icons/medal';
import Pencil from 'lucide-react-native/icons/pencil';
import RotateCcw from 'lucide-react-native/icons/rotate-ccw';
import Timer from 'lucide-react-native/icons/timer';
import UserCheck from 'lucide-react-native/icons/user-check';
import UserMinus from 'lucide-react-native/icons/user-minus';
import UserPlus from 'lucide-react-native/icons/user-plus';
import UserSearch from 'lucide-react-native/icons/user-search';
import UserX from 'lucide-react-native/icons/user-x';

const icons: Record<string, LucideIcon> = {
  SUBSTITUTE_REQUESTED: UserPlus,
  ADMIN_NEW_SUBSTITUTION: FilePlus,
  SUBSTITUTION_CREATED_FOR_YOU: FileUser,
  ADMIN_PENDING_SUBSTITUTE: UserSearch,
  SUBSTITUTE_ACCEPTED: CircleCheck,
  ACTED_ON_YOUR_BEHALF: UserCheck,
  SUBSTITUTE_DECLINED: CircleX,
  SUBSTITUTE_WITHDRAWN: UserMinus,
  SUBSTITUTE_REMOVED: UserX,
  SUBSTITUTION_UPDATED: Pencil,
  SUBSTITUTION_CANCELLED: Ban,
  SUBSTITUTION_AUTO_CANCELLED: Ban,
  SUBSTITUTION_REOPENED: RotateCcw,
  REVIEW_REQUIRED: CalendarClock,
  DAILY_REMINDER: AlarmClock,
  ACHIEVEMENT_UNLOCKED: Award,
  LEVEL_UP: Medal,
  SUBSTITUTE_NEEDED: Megaphone,
  SUBSTITUTE_VOLUNTEERED: HandHelping,
  SUBSTITUTION_STARTING_SOON: Timer,
};

export function NotificationIcon({
  type,
  size,
  color,
}: {
  type: string;
  size: number;
  color: string;
}) {
  const Icon = icons[type] ?? Bell;
  return <Icon size={size} color={color} />;
}
