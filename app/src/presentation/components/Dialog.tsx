import type { ReactNode } from 'react';
import { Modal, StyleSheet, View } from 'react-native';
import { KeyboardAvoidingView } from 'react-native-keyboard-controller';

import { theme } from '@/presentation/theme';

import { AppText } from './AppText';
import { Button, type ButtonVariant } from './Button';
import { useModalPresence } from './modal-presence';

export interface DialogProps {
  visible: boolean;
  title: string;
  text?: string;
  confirmLabel?: string;
  cancelLabel?: string;
  confirmVariant?: ButtonVariant;
  confirmLoading?: boolean;
  onConfirm: () => void;
  onCancel: () => void;
  children?: ReactNode;
  intro?: ReactNode;
}

export function Dialog({
  visible,
  title,
  text,
  confirmLabel,
  cancelLabel,
  confirmVariant = 'primary',
  confirmLoading = false,
  onConfirm,
  onCancel,
  children,
  intro,
}: DialogProps) {
  useModalPresence(visible);
  return (
    <Modal
      visible={visible}
      transparent
      animationType="fade"
      onRequestClose={onCancel}
      statusBarTranslucent
    >
      <KeyboardAvoidingView behavior="padding" style={styles.scrim}>
        <View style={styles.card} accessibilityViewIsModal accessibilityRole="alert">
          <AppText variant="titleMd" accessibilityRole="header">
            {title}
          </AppText>
          {intro}
          {text ? (
            <AppText variant="bodyMd" tone="secondary">
              {text}
            </AppText>
          ) : null}
          {children}
          <View style={styles.actions}>
            {confirmLabel ? (
              <Button
                label={confirmLabel}
                variant={confirmVariant}
                loading={confirmLoading}
                onPress={onConfirm}
              />
            ) : null}
            {cancelLabel ? (
              <Button label={cancelLabel} variant="tertiary" onPress={onCancel} />
            ) : null}
          </View>
        </View>
      </KeyboardAvoidingView>
    </Modal>
  );
}

const styles = StyleSheet.create({
  scrim: {
    flex: 1,
    backgroundColor: theme.color.overlay.scrim,
    justifyContent: 'center',
    padding: theme.space[6],
  },
  card: {
    backgroundColor: theme.color.bg.surface,
    borderRadius: theme.radius.xl,
    paddingTop: theme.space[6],
    paddingHorizontal: theme.space[6],
    paddingBottom: theme.space[5],
    gap: theme.space[4],
    ...theme.elevation[3],
  },
  actions: { gap: theme.space[2] },
});
