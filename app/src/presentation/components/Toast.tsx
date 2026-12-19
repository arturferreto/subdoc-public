import CircleCheck from 'lucide-react-native/icons/circle-check';
import TriangleAlert from 'lucide-react-native/icons/triangle-alert';
import {
  createContext,
  useCallback,
  useContext,
  useEffect,
  useMemo,
  useRef,
  useState,
  type ReactNode,
} from 'react';
import { AccessibilityInfo, StyleSheet, View } from 'react-native';
import { useSafeAreaInsets } from 'react-native-safe-area-context';

import { theme } from '@/presentation/theme';

import { AppText } from './AppText';

export type ToastKind = 'success' | 'error';

interface ToastMessage {
  id: number;
  kind: ToastKind;
  text: string;
}

export const TOAST_DURATION_MS = 4000;

type ShowToast = (text: string, kind?: ToastKind) => void;

const ToastContext = createContext<ShowToast | null>(null);

export function ToastProvider({ children }: { children: ReactNode }) {
  const [message, setMessage] = useState<ToastMessage | null>(null);
  const nextId = useRef(1);

  const show = useCallback<ShowToast>((text, kind = 'success') => {
    setMessage({ id: nextId.current++, kind, text });
    AccessibilityInfo.announceForAccessibility(text);
  }, []);

  useEffect(() => {
    if (!message) {
      return;
    }
    const timer = setTimeout(() => setMessage(null), TOAST_DURATION_MS);
    return () => clearTimeout(timer);
  }, [message]);

  return (
    <ToastContext.Provider value={show}>
      {children}
      {message ? <ToastView key={message.id} kind={message.kind} text={message.text} /> : null}
    </ToastContext.Provider>
  );
}

export function useToast(): ShowToast {
  const show = useContext(ToastContext);
  return useMemo(() => show ?? (() => undefined), [show]);
}

function ToastView({ kind, text }: { kind: ToastKind; text: string }) {
  const insets = useSafeAreaInsets();
  const Icon = kind === 'success' ? CircleCheck : TriangleAlert;
  const colors = theme.color.feedback[kind];
  return (
    <View
      pointerEvents="none"
      style={[styles.container, { bottom: insets.bottom + 72 }]}
      accessibilityLiveRegion="polite"
    >
      <View style={[styles.toast, { backgroundColor: colors.bg }]} testID="toast">
        <Icon size={theme.size.icon.md} color={colors.fg} />
        <AppText variant="bodySm" style={[styles.text, { color: colors.fg }]}>
          {text}
        </AppText>
      </View>
    </View>
  );
}

const styles = StyleSheet.create({
  container: { position: 'absolute', left: theme.space[4], right: theme.space[4] },
  toast: {
    flexDirection: 'row',
    alignItems: 'center',
    gap: theme.space[2],
    paddingHorizontal: theme.space[4],
    paddingVertical: theme.space[3],
    borderRadius: theme.radius.md,
    ...theme.elevation[2],
  },
  text: { flex: 1 },
});
