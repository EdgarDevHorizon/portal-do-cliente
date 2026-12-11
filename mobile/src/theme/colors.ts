import type { Tone } from '@/domain/labels';

/** Paleta da marca QWERTY. Azul-índigo de destaque sobre neutros frios. */
export interface Palette {
  background: string;
  surface: string;
  surfaceMuted: string;
  border: string;
  text: string;
  textMuted: string;
  textInverse: string;
  primary: string;
  primaryPressed: string;
  onPrimary: string;
  focus: string;
  overlay: string;
  /** Barra superior e abas: azul no claro, preto no escuro. */
  chrome: string;
  onChrome: string;
  onChromeMuted: string;
  /** Degradês (CSS `linear-gradient`, suportado nativamente pelo React Native). */
  gradients: {
    /** Botão principal: azul no claro; preto com azul no escuro. */
    button: string;
    buttonPressed: string;
    /** Card de destaque ("Olá, ..."), com as cores da marca. */
    hero: string;
  };
  tones: Record<Tone, { bg: string; fg: string }>;
}

export const lightPalette: Palette = {
  background: '#E3E7FF',
  surface: '#FFFFFF',
  surfaceMuted: '#EEF0F6',
  border: '#DCE0EA',
  text: '#11131A',
  textMuted: '#5B6275',
  textInverse: '#FFFFFF',
  primary: '#3B4BF5',
  primaryPressed: '#2E3BD1',
  onPrimary: '#FFFFFF',
  focus: '#3B4BF5',
  overlay: 'rgba(10, 12, 20, 0.55)',
  chrome: '#3B4BF5',
  onChrome: '#FFFFFF',
  onChromeMuted: 'rgba(255, 255, 255, 0.7)',
  gradients: {
    button: 'linear-gradient(135deg, #6C7BFF 0%, #3B4BF5 55%, #2A37C2 100%)',
    buttonPressed: 'linear-gradient(135deg, #5A69F5 0%, #2E3BD1 55%, #222DA6 100%)',
    hero: 'linear-gradient(135deg, #2A37C2 0%, #3B4BF5 50%, #7C88FF 100%)',
  },
  tones: {
    neutral: { bg: '#EEF0F6', fg: '#454B5C' },
    info: { bg: '#E3F0FF', fg: '#0B5CAD' },
    success: { bg: '#E2F6EA', fg: '#17713F' },
    warning: { bg: '#FFF1DB', fg: '#8A4B00' },
    danger: { bg: '#FDE6E6', fg: '#B42323' },
    brand: { bg: '#E7E9FF', fg: '#2A37C2' },
  },
};

export const darkPalette: Palette = {
  background: '#07080E',
  surface: '#151925',
  surfaceMuted: '#1D2231',
  border: '#2A3042',
  text: '#ECEEF5',
  textMuted: '#A0A7BA',
  textInverse: '#11131A',
  primary: '#7C88FF',
  primaryPressed: '#6673F2',
  onPrimary: '#0B0D14',
  focus: '#A5AEFF',
  overlay: 'rgba(0, 0, 0, 0.65)',
  chrome: '#07080E',
  onChrome: '#ECEEF5',
  onChromeMuted: '#7D85A0',
  gradients: {
    button: 'linear-gradient(135deg, #0B0D14 0%, #1A2370 60%, #3B4BF5 100%)',
    buttonPressed: 'linear-gradient(135deg, #07080E 0%, #141C5C 60%, #2E3BD1 100%)',
    hero: 'linear-gradient(135deg, #0B0D14 0%, #1E2799 55%, #3B4BF5 85%, #8B5CF6 100%)',
  },
  tones: {
    neutral: { bg: '#262C3C', fg: '#C9CEDC' },
    info: { bg: '#11304F', fg: '#8EC5FF' },
    success: { bg: '#123824', fg: '#7FDBA5' },
    warning: { bg: '#3D2A0C', fg: '#FFC46B' },
    danger: { bg: '#43191B', fg: '#FF9B9B' },
    brand: { bg: '#232A5E', fg: '#B9C0FF' },
  },
};

export const spacing = { xs: 4, sm: 8, md: 12, lg: 16, xl: 24, xxl: 32 } as const;
export const radius = { sm: 8, md: 12, lg: 16, pill: 999 } as const;
export const font = {
  title: 24,
  heading: 18,
  body: 15,
  small: 13,
  tiny: 11,
} as const;
