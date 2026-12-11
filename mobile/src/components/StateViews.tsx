import Ionicons from '@expo/vector-icons/Ionicons';
import type { ComponentProps } from 'react';
import { ActivityIndicator, StyleSheet, View } from 'react-native';

import { userMessage } from '@/api/errors';
import { spacing } from '@/theme/colors';
import { useAppTheme } from '@/theme/theme';

import { AppText } from './AppText';
import { Button } from './Button';

export function LoadingView({ label = 'Carregando...' }: { label?: string }) {
  const { colors } = useAppTheme();
  return (
    <View style={styles.center} accessibilityLiveRegion="polite">
      <ActivityIndicator color={colors.primary} />
      <AppText muted>{label}</AppText>
    </View>
  );
}

export function ErrorView({ error, onRetry }: { error: unknown; onRetry?: () => void }) {
  const { colors } = useAppTheme();
  return (
    <View style={styles.center} accessibilityRole="alert">
      <Ionicons name="cloud-offline-outline" size={32} color={colors.textMuted} />
      <AppText style={styles.text}>{userMessage(error)}</AppText>
      {onRetry ? <Button label="Tentar de novo" variant="secondary" onPress={onRetry} /> : null}
    </View>
  );
}

export function EmptyView({
  title,
  description,
  icon = 'file-tray-outline',
}: {
  title: string;
  description?: string;
  icon?: ComponentProps<typeof Ionicons>['name'];
}) {
  const { colors } = useAppTheme();
  return (
    <View style={styles.center}>
      <Ionicons name={icon} size={32} color={colors.textMuted} />
      <AppText variant="heading" style={styles.text}>
        {title}
      </AppText>
      {description ? (
        <AppText muted style={styles.text}>
          {description}
        </AppText>
      ) : null}
    </View>
  );
}

const styles = StyleSheet.create({
  center: { flex: 1, alignItems: 'center', justifyContent: 'center', padding: spacing.xl, gap: spacing.md },
  text: { textAlign: 'center' },
});
