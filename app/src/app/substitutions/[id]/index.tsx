import { useLocalSearchParams } from 'expo-router';

import { SubstitutionDetailScreen } from '@/presentation/screens/substitution-detail/SubstitutionDetailScreen';

export default function SubstitutionDetailRoute() {
  const { id } = useLocalSearchParams<{ id: string }>();
  return <SubstitutionDetailScreen substitutionId={id} />;
}
