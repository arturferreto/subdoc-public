const palette = {
  white: '#FFFFFF',
  green700: '#1B6E2B',
  green800: '#185F26',
  green50: '#E6F4EA',
  greenFg: '#1A6B2E',
  red600: '#C8191E',
  red700: '#A3161A',
  red50: '#FDECEC',
  amber900: '#7A4500',
  amber50: '#FFF1D6',
  blue800: '#1D4F91',
  blue50: '#E8F0FB',
  grey900: '#1A1D1B',
  grey700: '#3F4743',
} as const;

export const color = {
  brand: {
    green: '#32A041',
    red: '#C8191E',
  },
  action: {
    primary: palette.green700,
    primaryPressed: palette.green800,
    onPrimary: palette.white,
    primarySubtle: palette.green50,
    destructive: palette.red600,
    destructivePressed: palette.red700,
  },
  bg: {
    canvas: '#F4F7F5',
    surface: palette.white,
    surfacePressed: '#EEF2EF',
    disabled: '#E3E7E4',
  },
  text: {
    primary: palette.grey900,
    secondary: '#4A524D',
    tertiary: '#5C655F',
    disabled: '#8A938D',
    link: palette.green700,
    error: palette.red700,
    onPrimary: palette.white,
  },
  border: {
    subtle: '#DDE2DE',
    input: '#7C857F',
    focus: palette.green700,
  },
  feedback: {
    info: { bg: palette.blue50, fg: palette.blue800 },
    warning: { bg: palette.amber50, fg: palette.amber900 },
    success: { bg: palette.green50, fg: palette.greenFg },
    error: { bg: palette.red50, fg: palette.red700 },
  },
  status: {
    pending: { bg: palette.amber50, fg: palette.amber900, border: palette.amber900 },
    waiting: { bg: palette.blue50, fg: palette.blue800, border: palette.blue800 },
    confirmed: { bg: palette.green50, fg: palette.greenFg, border: palette.greenFg },
    completed: { bg: '#ECEEED', fg: palette.grey700, border: palette.grey700 },
    cancelled: { bg: palette.red50, fg: palette.red700, border: palette.red700 },
  },
  tag: {
    review: { bg: palette.white, fg: palette.amber900, border: palette.amber900 },
    overdue: { bg: palette.white, fg: palette.red700, border: palette.red700 },
  },
  overlay: {
    scrim: 'rgba(16, 20, 18, 0.48)',
  },
  achievement: {
    bronze: { bg: '#F8E9DC', fg: '#7A3E12', ring: '#B26B35' },
    silver: { bg: '#EAEFF3', fg: '#45525E', ring: '#7A8794' },
    gold: { bg: '#FBF0C7', fg: '#6B4F00', ring: '#A9840F' },
    diamond: { bg: '#DFF4F8', fg: '#0C5867', ring: '#2E9DB3' },
  },
} as const;

export const fontFamily = {
  regular: 'OpenSans_400Regular',
  semibold: 'OpenSans_600SemiBold',
  bold: 'OpenSans_700Bold',
} as const;

export interface TypeToken {
  fontFamily: string;
  fontSize: number;
  lineHeight: number;
  letterSpacing?: number;
  textTransform?: 'uppercase';
}

export const type = {
  display: { fontFamily: fontFamily.bold, fontSize: 28, lineHeight: 34 },
  title: {
    lg: { fontFamily: fontFamily.bold, fontSize: 22, lineHeight: 28 },
    md: { fontFamily: fontFamily.semibold, fontSize: 18, lineHeight: 24 },
  },
  body: {
    md: { fontFamily: fontFamily.regular, fontSize: 16, lineHeight: 24 },
    strong: { fontFamily: fontFamily.semibold, fontSize: 16, lineHeight: 24 },
    sm: { fontFamily: fontFamily.regular, fontSize: 14, lineHeight: 20 },
  },
  label: {
    md: { fontFamily: fontFamily.semibold, fontSize: 15, lineHeight: 20 },
    sm: { fontFamily: fontFamily.semibold, fontSize: 13, lineHeight: 16 },
  },
  overline: {
    fontFamily: fontFamily.bold,
    fontSize: 12,
    lineHeight: 16,
    letterSpacing: 0.6,
    textTransform: 'uppercase',
  },
  caption: { fontFamily: fontFamily.regular, fontSize: 12, lineHeight: 16 },
} as const satisfies Record<string, TypeToken | Record<string, TypeToken>>;

export const space = {
  0: 0,
  1: 4,
  2: 8,
  3: 12,
  4: 16,
  5: 20,
  6: 24,
  8: 32,
  10: 40,
  12: 48,
} as const;

export const radius = {
  sm: 6,
  md: 10,
  lg: 14,
  xl: 20,
  pill: 999,
} as const;

const shadowColor = '#101412';

export const elevation = {
  0: {
    shadowColor,
    shadowOffset: { width: 0, height: 0 },
    shadowOpacity: 0,
    shadowRadius: 0,
    elevation: 0,
  },
  1: {
    shadowColor,
    shadowOffset: { width: 0, height: 1 },
    shadowOpacity: 0.08,
    shadowRadius: 2,
    elevation: 1,
  },
  2: {
    shadowColor,
    shadowOffset: { width: 0, height: 4 },
    shadowOpacity: 0.12,
    shadowRadius: 12,
    elevation: 4,
  },
  3: {
    shadowColor,
    shadowOffset: { width: 0, height: 12 },
    shadowOpacity: 0.18,
    shadowRadius: 32,
    elevation: 12,
  },
} as const;

export const size = {
  touch: { min: 44, comfortable: 48 },
  icon: { sm: 16, md: 20, lg: 24, xl: 48 },
  avatar: { sm: 40, lg: 72 },
} as const;

export const motion = {
  fast: 150,
  base: 220,
  slow: 320,
  spring: {
    sheet: { stiffness: 380, damping: 39, mass: 1 },
  },
} as const;

export const fontScale = {
  maxMultiplier: 2,
  tabBarMaxMultiplier: 1.5,
} as const;
