export const logger = {
  warn(message: string, details?: Record<string, unknown>): void {
    if (__DEV__) {
      console.warn(`[subdoc] ${message}`, details ?? '');
    }
  },
};
