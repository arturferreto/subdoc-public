import { useLocalSearchParams } from 'expo-router';

import { LeaveDetailScreen } from '@/presentation/screens/leave/LeaveDetailScreen';

type Params = { id: string };

export default function LeaveDetailRoute() {
  const { id } = useLocalSearchParams<Params>();
  return <LeaveDetailScreen leaveId={id ?? ''} />;
}
