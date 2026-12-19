import { color, elevation, fontScale, motion, radius, size, space, type } from './tokens';

export const theme = {
  color,
  type,
  space,
  radius,
  elevation,
  size,
  motion,
  fontScale,
} as const;

export type Theme = typeof theme;

export type { TypeToken } from './tokens';
