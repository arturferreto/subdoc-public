import { useState } from 'react';
import { Image, StyleSheet, View } from 'react-native';

import { theme } from '@/presentation/theme';

import { AppText } from './AppText';

export function initialsOf(name: string): string {
  const parts = name.trim().split(/\s+/).filter(Boolean);
  const first = parts[0]?.[0] ?? '';
  const last = parts.length > 1 ? (parts[parts.length - 1]?.[0] ?? '') : '';
  return (first + last).toUpperCase();
}

export interface AvatarProps {
  name: string;
  photoUrl: string | null;
  size: 40 | 72;
  disabled?: boolean;
}

export function Avatar({ name, photoUrl, size, disabled = false }: AvatarProps) {
  const [failed, setFailed] = useState(false);
  const shape = { width: size, height: size, borderRadius: size / 2 };

  if (photoUrl && !failed) {
    return (
      <Image
        source={{ uri: photoUrl }}
        style={shape}
        onError={() => setFailed(true)}
        accessible={false}
      />
    );
  }
  return (
    <View style={[styles.initials, disabled && styles.disabled, shape]} accessible={false}>
      <AppText
        variant={size === 72 ? 'titleLg' : 'labelMd'}
        style={disabled ? styles.disabledText : styles.initialsText}
      >
        {initialsOf(name)}
      </AppText>
    </View>
  );
}

const styles = StyleSheet.create({
  initials: {
    backgroundColor: theme.color.action.primarySubtle,
    alignItems: 'center',
    justifyContent: 'center',
  },
  initialsText: { color: theme.color.action.primary },
  disabled: { backgroundColor: theme.color.bg.disabled },
  disabledText: { color: theme.color.text.secondary },
});
