import type { ReactNode } from 'react';
import { Image, StyleSheet, View } from 'react-native';

import { radius, spacing } from '@/theme/colors';
import { useAppTheme } from '@/theme/theme';

import { AppText } from './AppText';

const SYMBOL = require('../../assets/brand/simbolo.png');

/** Card "Olá, ..." no topo da lista de projetos, com o degradê da marca. */
export function GreetingCard({ name, subtitle, children }: { name: string; subtitle: string; children?: ReactNode }) {
  const { colors } = useAppTheme();
  return (
    <View
      style={[styles.card, { backgroundImage: colors.gradients.hero, backgroundColor: colors.chrome }]}
      accessibilityRole="summary"
    >
      {/* Marca d'água: o símbolo grande, quase transparente, no canto. */}
      <Image source={SYMBOL} style={styles.watermark} resizeMode="contain" accessible={false} />
      <AppText variant="tiny" weight="600" color="rgba(255, 255, 255, 0.75)" style={styles.kicker}>
        PORTAL DO CLIENTE
      </AppText>
      <AppText variant="title" color="#FFFFFF">
        Olá, {name}
      </AppText>
      <AppText color="rgba(255, 255, 255, 0.85)">{subtitle}</AppText>
      {children}
    </View>
  );
}

const styles = StyleSheet.create({
  card: {
    borderRadius: radius.lg,
    padding: spacing.lg,
    paddingRight: 96,
    gap: spacing.xs,
    overflow: 'hidden',
    borderWidth: 1,
    borderColor: 'rgba(255, 255, 255, 0.18)',
  },
  watermark: { position: 'absolute', right: -24, bottom: -28, width: 132, height: 132, opacity: 0.22 },
  kicker: { letterSpacing: 2 },
});
