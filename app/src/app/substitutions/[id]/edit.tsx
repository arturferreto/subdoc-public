import { useLocalSearchParams } from 'expo-router';

import { EditSubstitutionScreen } from '@/presentation/screens/substitution-form/EditSubstitutionScreen';
import { SWAP_ENTRY } from '@/presentation/screens/substitution-form/substitution-form';

export default function EditSubstitutionRoute() {
  const { id, view } = useLocalSearchParams<{ id: string; view?: typeof SWAP_ENTRY }>();
  return <EditSubstitutionScreen substitutionId={id} openSwap={view === SWAP_ENTRY} />;
}
