import { useColorScheme } from 'react-native';

const light = {
  background: '#EDF0F3',
  card: '#FFFFFF',
  ink: '#14202B',
  muted: '#5A6875',
  line: '#DDE3E8',
  accent: '#0A5FCC',
  onAccent: '#FFFFFF',
  good: '#0B7A4B',
  bad: '#B3261E',
};

const dark: Theme = {
  background: '#0D1217',
  card: '#1A2129',
  ink: '#E9EFF4',
  muted: '#98A6B3',
  line: '#2B353F',
  accent: '#6CABFF',
  onAccent: '#0D1217',
  good: '#5FCB97',
  bad: '#FF8A80',
};

export type Theme = typeof light;

export function useTheme(): Theme {
  return useColorScheme() === 'dark' ? dark : light;
}
