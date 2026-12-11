import Constants from 'expo-constants';
import { Pressable, StyleSheet, View } from 'react-native';

import { ROLE_LABELS } from '@/auth/roles';
import { useSessionStore } from '@/auth/session-store';
import { AppText } from '@/components/AppText';
import { Button } from '@/components/Button';
import { Card } from '@/components/Card';
import { KeyboardAwareScroll } from '@/components/KeyboardAwareScroll';
import { Wordmark } from '@/components/Wordmark';
import { env } from '@/config/env';
import { initials } from '@/domain/format';
import { radius, spacing } from '@/theme/colors';
import { useAppTheme, type ThemePreference } from '@/theme/theme';

import { ChangePasswordCard } from './ChangePasswordCard';
import { RateAppCard } from './RateAppCard';

const THEME_OPTIONS: { value: ThemePreference; label: string }[] = [
  { value: 'system', label: 'Sistema' },
  { value: 'light', label: 'Claro' },
  { value: 'dark', label: 'Escuro' },
];

export function AccountScreen() {
  const { colors, preference, setPreference } = useAppTheme();
  const user = useSessionStore((s) => s.user);
  const signOut = useSessionStore((s) => s.signOut);

  if (!user) {
    return null;
  }

  return (
    <KeyboardAwareScroll contentContainerStyle={styles.container}>
      <Card>
        <View style={styles.profile}>
          <View style={[styles.avatar, { backgroundColor: colors.primary }]}>
            <AppText variant="heading" color={colors.onPrimary}>
              {initials(user.fullName)}
            </AppText>
          </View>
          <View style={styles.flex}>
            <AppText variant="heading">{user.fullName}</AppText>
            <AppText variant="small" muted>
              {user.email}
            </AppText>
            <AppText variant="small" muted>
              {ROLE_LABELS[user.role]}
              {user.client ? ` · ${user.client.name}` : ''}
            </AppText>
          </View>
        </View>
      </Card>

      <Card>
        <AppText variant="label" nativeID="theme-label">
          Aparência
        </AppText>
        <View style={styles.segment} accessibilityRole="radiogroup" accessibilityLabelledBy="theme-label">
          {THEME_OPTIONS.map((o) => {
            const selected = preference === o.value;
            return (
              <Pressable
                key={o.value}
                accessibilityRole="radio"
                accessibilityState={{ checked: selected }}
                accessibilityLabel={`Tema ${o.label}`}
                onPress={() => setPreference(o.value)}
                style={[
                  styles.segmentItem,
                  { backgroundColor: selected ? colors.primary : colors.surfaceMuted },
                ]}
              >
                <AppText variant="small" weight="600" color={selected ? colors.onPrimary : colors.text}>
                  {o.label}
                </AppText>
              </Pressable>
            );
          })}
        </View>
      </Card>

      <ChangePasswordCard />

      <RateAppCard />

      <Button label="Sair" variant="secondary" icon="log-out-outline" onPress={() => void signOut()} />

      <View style={styles.footer}>
        <Wordmark size="sm" />
        <AppText variant="tiny" muted>
          Versão {Constants.expoConfig?.version ?? '-'}
          {env.useMock ? ' · modo demonstração' : ''}
        </AppText>
      </View>
    </KeyboardAwareScroll>
  );
}

const styles = StyleSheet.create({
  container: { padding: spacing.lg, gap: spacing.lg },
  profile: { flexDirection: 'row', alignItems: 'center', gap: spacing.lg },
  avatar: { width: 56, height: 56, borderRadius: 28, alignItems: 'center', justifyContent: 'center' },
  flex: { flex: 1 },
  segment: { flexDirection: 'row', gap: spacing.sm },
  segmentItem: { flex: 1, minHeight: 40, borderRadius: radius.md, alignItems: 'center', justifyContent: 'center' },
  footer: { alignItems: 'center', gap: spacing.sm, marginTop: spacing.xl },
});
