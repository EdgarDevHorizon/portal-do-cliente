import { Image, StyleSheet, View } from 'react-native';

import { useAppTheme } from '@/theme/theme';

import { AppText } from './AppText';

const SYMBOL = require('../../assets/brand/simbolo.png');

const SIZES = {
  sm: { symbol: 28, name: 15, tagline: 0, gap: 6 },
  md: { symbol: 40, name: 20, tagline: 9, gap: 10 },
  lg: { symbol: 72, name: 30, tagline: 12, gap: 14 },
} as const;

/**
 * Logo do Portal do Cliente QWERTY: a tecla com o "Q" cuja perna é um check,
 * ao lado do nome. O texto usa a fonte do app e acompanha o tema claro/escuro.
 * Arte-fonte em `design/logo/`.
 */
export function Wordmark({
  size = 'md',
  tagline = true,
  inverse = false,
}: {
  size?: 'sm' | 'md' | 'lg';
  tagline?: boolean;
  /** Texto branco, para usar sobre azul (barra superior, login no tema claro). */
  inverse?: boolean;
}) {
  const { colors, scheme } = useAppTheme();
  const s = SIZES[size];
  const showTagline = tagline && s.tagline > 0;
  return (
    <View style={[styles.row, { gap: s.gap }]} accessible accessibilityRole="image" accessibilityLabel="QWERTY Portal do Cliente">
      <Image source={SYMBOL} style={{ width: s.symbol, height: s.symbol }} resizeMode="contain" />
      <View>
        <AppText
          weight="700"
          color={inverse ? '#FFFFFF' : colors.text}
          style={{ fontSize: s.name, lineHeight: Math.round(s.name * 1.15), letterSpacing: s.name * 0.05 }}
        >
          QWERTY
        </AppText>
        {showTagline ? (
          <AppText
            weight="600"
            color={inverse ? 'rgba(255, 255, 255, 0.8)' : scheme === 'dark' ? '#A5AEFF' : colors.primary}
            style={{ fontSize: s.tagline, lineHeight: Math.round(s.tagline * 1.3), letterSpacing: s.tagline * 0.22 }}
          >
            PORTAL DO CLIENTE
          </AppText>
        ) : null}
      </View>
    </View>
  );
}

const styles = StyleSheet.create({
  row: { flexDirection: 'row', alignItems: 'center' },
});
