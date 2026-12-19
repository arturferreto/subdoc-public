import { useEffect, useState } from 'react';
import { AccessibilityInfo, Animated, Easing, StyleSheet, View } from 'react-native';

import { theme } from '@/presentation/theme';

export function ProgressBar({
  value,
  label,
  height = 8,
}: {
  value: number | null;
  label: string;
  height?: number;
}) {
  const [still, setStill] = useState(false);
  const [sweep] = useState(() => new Animated.Value(0));

  useEffect(() => {
    let active = true;
    AccessibilityInfo.isReduceMotionEnabled()
      .then((reduce) => {
        if (active) setStill(reduce);
      })
      .catch(() => undefined);
    return () => {
      active = false;
    };
  }, []);

  useEffect(() => {
    if (value !== null || still) return undefined;
    const loop = Animated.loop(
      Animated.timing(sweep, {
        toValue: 1,
        duration: 1200,
        easing: Easing.inOut(Easing.ease),
        useNativeDriver: true,
      }),
    );
    loop.start();
    return () => loop.stop();
  }, [sweep, still, value]);

  const [width, setWidth] = useState(0);
  const translateX = sweep.interpolate({ inputRange: [0, 1], outputRange: [-width * 0.4, width] });

  return (
    <View
      accessible
      accessibilityRole="progressbar"
      accessibilityLabel={label}
      accessibilityValue={
        value === null ? undefined : { min: 0, max: 100, now: Math.round(value * 100) }
      }
      style={[styles.track, { height }]}
      onLayout={(event) => setWidth(event.nativeEvent.layout.width)}
    >
      {value === null ? (
        <Animated.View
          style={[styles.fill, styles.segment, still ? null : { transform: [{ translateX }] }]}
        />
      ) : (
        <View style={[styles.fill, { width: `${Math.min(1, Math.max(0, value)) * 100}%` }]} />
      )}
    </View>
  );
}

const styles = StyleSheet.create({
  track: {
    overflow: 'hidden',
    borderRadius: theme.radius.pill,
    backgroundColor: theme.color.bg.disabled,
  },
  fill: {
    height: '100%',
    borderRadius: theme.radius.pill,
    backgroundColor: theme.color.action.primary,
  },
  segment: { width: '40%' },
});
