export const SubstitutionStatus = {
  PENDING_SUBSTITUTE: 'PENDING_SUBSTITUTE',
  WAITING_CONFIRMATION: 'WAITING_CONFIRMATION',
  CONFIRMED: 'CONFIRMED',
  COMPLETED: 'COMPLETED',
  CANCELLED: 'CANCELLED',
} as const;
export type SubstitutionStatus = (typeof SubstitutionStatus)[keyof typeof SubstitutionStatus];

export const SubstitutionType = {
  CLASS_SWAP: 'CLASS_SWAP',
  ACTIVITY_APPLICATION: 'ACTIVITY_APPLICATION',
} as const;
export type SubstitutionType = (typeof SubstitutionType)[keyof typeof SubstitutionType];

export const Role = {
  TEACHER: 'TEACHER',
  ADMIN: 'ADMIN',
} as const;
export type Role = (typeof Role)[keyof typeof Role];

export const Shift = {
  MORNING: 'MORNING',
  AFTERNOON: 'AFTERNOON',
  EVENING: 'EVENING',
} as const;
export type Shift = (typeof Shift)[keyof typeof Shift];
