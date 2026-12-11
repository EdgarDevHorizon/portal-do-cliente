import type { ReactNode } from 'react';
import { ImageBackground, StyleSheet } from 'react-native';

import { useAppTheme } from '@/theme/theme';

const BACKGROUNDS = {
  light: require('../../assets/brand/fundo-app-claro.png'),
  dark: require('../../assets/brand/fundo-app-escuro.png'),
};

/**
 * Fundo padrão de todas as telas (degradê da marca com a grade de teclas).
 * É aplicado pelos navegadores via `screenLayout`; as telas não precisam pintar fundo.
 * Arte-fonte: `design/fundos/fundo-app-*.svg`.
 */
export function AppBackground({ children }: { children: ReactNode }) {
  const { colors, scheme } = useAppTheme();
  return (
    <ImageBackground
      source={BACKGROUNDS[scheme]}
      resizeMode="cover"
      style={[styles.fill, { backgroundColor: colors.background }]}
    >
      {children}
    </ImageBackground>
  );
}

const styles = StyleSheet.create({ fill: { flex: 1 } });
