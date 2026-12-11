import { StyleSheet, View } from 'react-native';

import { env } from '@/config/env';
import { spacing } from '@/theme/colors';
import { useAppTheme } from '@/theme/theme';

import { AppText } from './AppText';

/** Faixa discreta lembrando que os dados são fictícios. */
export function MockBanner() {
  const { colors } = useAppTheme();
  if (!env.useMock) {
    return null;
  }
  return (
    <View style={[styles.banner, { backgroundColor: colors.tones.warning.bg }]}>
      <AppText variant="tiny" color={colors.tones.warning.fg}>
        Modo demonstração: dados fictícios, sem servidor
      </AppText>
    </View>
  );
}

const styles = StyleSheet.create({
  banner: { paddingVertical: spacing.xs, alignItems: 'center' },
});
