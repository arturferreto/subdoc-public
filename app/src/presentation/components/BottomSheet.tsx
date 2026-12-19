import X from 'lucide-react-native/icons/x';
import { useEffect, useState, type ReactNode } from 'react';
import {
  AccessibilityInfo,
  Animated,
  Modal,
  Pressable,
  StyleSheet,
  View,
  useWindowDimensions,
} from 'react-native';
import { KeyboardAvoidingView, useKeyboardState } from 'react-native-keyboard-controller';
import { useSafeAreaInsets } from 'react-native-safe-area-context';

import { theme } from '@/presentation/theme';

import { AppText } from './AppText';
import { useModalPresence } from './modal-presence';

export interface BottomSheetProps {
  visible: boolean;
  title?: string;
  onClose: () => void;
  closeLabel: string;
  children: ReactNode;
  footer?: ReactNode;
  showClose?: boolean;
}

export function BottomSheet({
  visible,
  title,
  onClose,
  closeLabel,
  children,
  footer,
  showClose = true,
}: BottomSheetProps) {
  useModalPresence(visible);
  const insets = useSafeAreaInsets();
  const keyboardVisible = useKeyboardState((state) => state.isVisible);
  const { height } = useWindowDimensions();
  const [offset] = useState(() => new Animated.Value(height));

  useEffect(() => {
    if (!visible) {
      return;
    }
    let cancelled = false;
    void AccessibilityInfo.isReduceMotionEnabled().then((reduce) => {
      if (cancelled) return;
      if (reduce) {
        offset.setValue(0);
        return;
      }
      offset.setValue(height);
      Animated.spring(offset, {
        toValue: 0,
        ...theme.motion.spring.sheet,
        useNativeDriver: true,
      }).start();
    });
    return () => {
      cancelled = true;
    };
  }, [visible, height, offset]);

  return (
    <Modal visible={visible} transparent animationType="fade" onRequestClose={onClose}>
      <KeyboardAvoidingView behavior="padding" style={styles.scrim}>
        <Pressable
          style={StyleSheet.absoluteFill}
          accessibilityLabel={closeLabel}
          accessibilityRole="button"
          onPress={onClose}
        />
        <Animated.View
          accessibilityViewIsModal
          style={[
            styles.sheet,
            {
              maxHeight: height * 0.85,
              paddingBottom: (keyboardVisible ? 0 : insets.bottom) + theme.space[4],
              transform: [{ translateY: offset }],
            },
          ]}
        >
          <View style={styles.handle} />
          {title || showClose ? (
            <View style={styles.header}>
              {title ? (
                <AppText variant="titleMd" accessibilityRole="header" style={styles.title}>
                  {title}
                </AppText>
              ) : (
                <View style={styles.title} />
              )}
              {showClose ? (
                <Pressable
                  accessibilityRole="button"
                  accessibilityLabel={closeLabel}
                  onPress={onClose}
                  hitSlop={12}
                  style={styles.close}
                >
                  <X size={theme.size.icon.lg} color={theme.color.text.primary} />
                </Pressable>
              ) : null}
            </View>
          ) : null}
          {children}
          {footer}
        </Animated.View>
      </KeyboardAvoidingView>
    </Modal>
  );
}

const styles = StyleSheet.create({
  scrim: {
    flex: 1,
    justifyContent: 'flex-end',
    backgroundColor: theme.color.overlay.scrim,
  },
  sheet: {
    flexShrink: 1,
    backgroundColor: theme.color.bg.surface,
    borderTopLeftRadius: theme.radius.xl,
    borderTopRightRadius: theme.radius.xl,
    paddingHorizontal: theme.space[4],
    paddingTop: theme.space[2],
    gap: theme.space[3],
    ...theme.elevation[3],
  },
  handle: {
    alignSelf: 'center',
    width: 36,
    height: 4,
    borderRadius: theme.radius.pill,
    backgroundColor: theme.color.border.subtle,
  },
  header: { flexDirection: 'row', alignItems: 'center', gap: theme.space[2] },
  title: { flex: 1 },
  close: {
    minWidth: theme.size.touch.min,
    minHeight: theme.size.touch.min,
    alignItems: 'center',
    justifyContent: 'center',
  },
});
