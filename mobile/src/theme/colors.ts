export const colors = {
  primary: '#4A90E2',
  primaryDark: '#357ABD',
  secondary: '#7ED321',
  background: '#FFFFFF',
  surface: '#F5F7FA',
  text: '#1A1A1A',
  textSecondary: '#666666',
  textLight: '#999999',
  border: '#E5E5E5',
  error: '#E74C3C',
  success: '#27AE60',
  warning: '#F39C12',
  white: '#FFFFFF',
  black: '#000000',
} as const;

export type Colors = typeof colors;
