import { useState } from 'react';
import type { LayoutChangeEvent } from 'react-native';
import { useSafeAreaInsets } from 'react-native-safe-area-context';

import { theme } from '@/presentation/theme';

export function useStickyFooter() {
  const insets = useSafeAreaInsets();
  const [height, setHeight] = useState(0);
  return {
    bottomOffset: height + theme.space[4],
    offset: { closed: 0, opened: insets.bottom },
    onLayout: (event: LayoutChangeEvent) => setHeight(event.nativeEvent.layout.height),
  };
}
