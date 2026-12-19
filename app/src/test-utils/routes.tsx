import { useLocalSearchParams } from 'expo-router';
import { Text } from 'react-native';

export function ImportRouteStub() {
  const { type } = useLocalSearchParams<{ type?: string }>();
  return <Text>{`import ${type ?? ''}`}</Text>;
}
