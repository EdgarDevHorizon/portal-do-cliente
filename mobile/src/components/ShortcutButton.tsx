import Ionicons from '@expo/vector-icons/Ionicons';
import type { ComponentProps } from 'react';
import { Pressable, StyleSheet, View } from 'react-native';

import { spacing } from '@/theme/colors';
import { useAppTheme } from '@/theme/theme';

import { AppText } from './AppText';

type IconName = ComponentProps<typeof Ionicons>['name'];

/**
 * Atalho redondo com rótulo embaixo (estilo app de banco).
 * gradient: degradê do círculo; sem ele, o círculo usa a superfície do tema.
 */
export function ShortcutButton({
  icon,
  label,
  onPress,
  gradient,
  badge,
  accessibilityHint,
}: {
  icon: IconName;
  label: string;
  onPress: () => void;
  gradient?: string;
  /** Número pequeno no canto (ex.: itens pendentes). */
  badge?: number;
  accessibilityHint?: string;
}) {
  const { colors } = useAppTheme();
  const filled = !!gradient;
  return (
    <Pressable
      accessibilityRole="button"
      accessibilityLabel={badge ? `${label}, ${badge} pendente${badge > 1 ? 's' : ''}` : label}
      accessibilityHint={accessibilityHint}
      onPress={onPress}
      style={({ pressed }) => [styles.wrap, { opacity: pressed ? 0.7 : 1 }]}
    >
      <View
        style={[
          styles.circle,
          filled
            ? { backgroundImage: gradient, backgroundColor: colors.chrome, borderColor: 'rgba(255, 255, 255, 0.25)' }
            : { backgroundColor: colors.surface, borderColor: colors.border },
        ]}
      >
        <Ionicons name={icon} size={24} color={filled ? '#FFFFFF' : colors.primary} />
        {badge ? (
          <View style={[styles.badge, { backgroundColor: colors.tones.danger.fg, borderColor: colors.surface }]}>
            <AppText variant="tiny" weight="700" color="#FFFFFF">
              {badge > 9 ? '9+' : badge}
            </AppText>
          </View>
        ) : null}
      </View>
      <AppText variant="tiny" weight="600" numberOfLines={2} style={styles.label}>
        {label}
      </AppText>
    </Pressable>
  );
}

const styles = StyleSheet.create({
  wrap: { width: 76, alignItems: 'center', gap: spacing.xs },
  circle: {
    width: 60,
    height: 60,
    borderRadius: 30,
    alignItems: 'center',
    justifyContent: 'center',
    borderWidth: 1,
  },
  badge: {
    position: 'absolute',
    top: -2,
    right: -2,
    minWidth: 20,
    height: 20,
    borderRadius: 10,
    paddingHorizontal: 4,
    alignItems: 'center',
    justifyContent: 'center',
    borderWidth: 2,
  },
  label: { textAlign: 'center' },
});
