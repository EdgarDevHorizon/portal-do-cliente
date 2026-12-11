import { Pressable, StyleSheet } from 'react-native';

import { radius, spacing } from '@/theme/colors';
import { useAppTheme } from '@/theme/theme';

import { AppText } from './AppText';

/** Opção selecionável (filtros e escolhas curtas). */
export function Chip({ label, selected, onPress }: { label: string; selected: boolean; onPress: () => void }) {
  const { colors } = useAppTheme();
  return (
    <Pressable
      accessibilityRole="radio"
      accessibilityState={{ selected }}
      accessibilityLabel={label}
      onPress={onPress}
      style={[
        styles.chip,
        {
          borderColor: selected ? colors.primary : colors.border,
          backgroundColor: selected ? colors.tones.brand.bg : colors.surface,
        },
      ]}
    >
      <AppText variant="small" weight={selected ? '600' : undefined} color={selected ? colors.tones.brand.fg : colors.text}>
        {label}
      </AppText>
    </Pressable>
  );
}

const styles = StyleSheet.create({
  chip: { borderWidth: 1, borderRadius: radius.lg, paddingHorizontal: spacing.md, paddingVertical: spacing.sm, minHeight: 36, justifyContent: 'center' },
});
