import { useRef, useState, type ComponentRef } from 'react';
import {
  ImageBackground,
  Pressable,
  StyleSheet,
  TextInput,
  View,
} from 'react-native';
import { SafeAreaView } from 'react-native-safe-area-context';
import { router } from 'expo-router';

import { userMessage } from '@/api/errors';
import { MOCK_PASSWORD, mockUsers } from '@/api/mock/data';
import { useSessionStore } from '@/auth/session-store';
import { AppText } from '@/components/AppText';
import { Button } from '@/components/Button';
import { KeyboardAwareScroll } from '@/components/KeyboardAwareScroll';
import { Wordmark } from '@/components/Wordmark';
import { env } from '@/config/env';
import { font, radius, spacing } from '@/theme/colors';
import { useAppTheme } from '@/theme/theme';

const BACKGROUNDS = {
  light: require('../../assets/brand/fundo-login-azul.png'),
  dark: require('../../assets/brand/fundo-escuro.png'),
};

const EMAIL_PATTERN = /^[^\s@]+@[^\s@]+\.[^\s@]+$/;

export default function LoginScreen() {
  const { colors, scheme } = useAppTheme();
  const signIn = useSessionStore((s) => s.signIn);
  const [email, setEmail] = useState('');
  const [password, setPassword] = useState('');
  const [submitting, setSubmitting] = useState(false);
  const [error, setError] = useState<string | null>(null);
  const passwordRef = useRef<ComponentRef<typeof TextInput>>(null);

  async function submit() {
    const trimmed = email.trim();
    if (!EMAIL_PATTERN.test(trimmed)) {
      setError('Informe um e-mail válido.');
      return;
    }
    if (!password) {
      setError('Informe a senha.');
      return;
    }
    setError(null);
    setSubmitting(true);
    try {
      await signIn(trimmed, password);
      // O guard do layout raiz leva o usuário para a área do papel dele.
    } catch (e) {
      setError(userMessage(e));
    } finally {
      setSubmitting(false);
    }
  }

  const inputStyle = [
    styles.input,
    { backgroundColor: scheme === 'dark' ? colors.background : '#F3F5FF', borderColor: colors.border, color: colors.text },
  ];

  return (
    <ImageBackground
      source={BACKGROUNDS[scheme]}
      resizeMode="cover"
      style={[styles.flex, { backgroundColor: colors.background }]}
    >
      <SafeAreaView style={styles.flex}>
        <KeyboardAwareScroll contentContainerStyle={styles.container}>
            <View style={styles.brand}>
              <Wordmark size="lg" />
              <AppText muted style={styles.center}>
                Acompanhe projetos, revise entregas e aprove versões.
              </AppText>
            </View>

            <View
              style={[
                styles.form,
                scheme === 'dark'
                  ? { backgroundColor: 'rgba(21, 25, 37, 0.82)', borderColor: '#2A3A9E' }
                  : { backgroundColor: '#FFFFFF', borderColor: 'rgba(255, 255, 255, 0.6)' },
              ]}
            >
              <AppText variant="label" nativeID="email-label">
                E-mail
              </AppText>
              <TextInput
                accessibilityLabel="E-mail"
                accessibilityLabelledBy="email-label"
                style={inputStyle}
                value={email}
                onChangeText={setEmail}
                autoCapitalize="none"
                autoComplete="email"
                keyboardType="email-address"
                textContentType="username"
                placeholder="voce@empresa.com.br"
                placeholderTextColor={colors.textMuted}
                returnKeyType="next"
                onSubmitEditing={() => passwordRef.current?.focus()}
              />
              <AppText variant="label" nativeID="password-label">
                Senha
              </AppText>
              <TextInput
                ref={passwordRef}
                accessibilityLabel="Senha"
                accessibilityLabelledBy="password-label"
                style={inputStyle}
                value={password}
                onChangeText={setPassword}
                secureTextEntry
                autoComplete="password"
                textContentType="password"
                placeholder="Sua senha"
                placeholderTextColor={colors.textMuted}
                returnKeyType="go"
                onSubmitEditing={submit}
              />
              {error ? (
                <AppText accessibilityRole="alert" color={colors.tones.danger.fg}>
                  {error}
                </AppText>
              ) : null}
              <Button label="Entrar" onPress={submit} loading={submitting} fullWidth />
            <Button label="Tenho um convite" variant="ghost" icon="mail-open-outline" onPress={() => router.push('/convite')} />
            </View>

            {env.useMock ? (
              <View style={[styles.mockBox, { backgroundColor: colors.surfaceMuted, borderColor: colors.border }]}>
                <AppText variant="label">Modo demonstração</AppText>
                <AppText variant="small" muted>
                  Toque num perfil para preencher. Senha de todos: {MOCK_PASSWORD}
                </AppText>
                {mockUsers.map((u) => (
                  <Pressable
                    key={u.me.id}
                    accessibilityRole="button"
                    accessibilityLabel={`Usar ${u.me.email}`}
                    onPress={() => {
                      setEmail(u.me.email);
                      setPassword(MOCK_PASSWORD);
                      setError(null);
                    }}
                    style={({ pressed }) => [
                      styles.mockUser,
                      { borderColor: colors.border, backgroundColor: pressed ? colors.surface : 'transparent' },
                    ]}
                  >
                    <AppText variant="small" weight="600">
                      {u.me.email}
                    </AppText>
                    <AppText variant="tiny" muted>
                      {u.description}
                    </AppText>
                  </Pressable>
                ))}
              </View>
            ) : null}
        </KeyboardAwareScroll>
      </SafeAreaView>
    </ImageBackground>
  );
}

const styles = StyleSheet.create({
  flex: { flex: 1 },
  container: { flexGrow: 1, justifyContent: 'center', padding: spacing.xl, gap: spacing.xxl, maxWidth: 480, width: '100%', alignSelf: 'center' },
  brand: { alignItems: 'center', gap: spacing.md },
  center: { textAlign: 'center' },
  form: { gap: spacing.sm, borderWidth: 1, borderRadius: radius.lg, padding: spacing.lg },
  input: {
    minHeight: 48,
    borderWidth: 1,
    borderRadius: radius.md,
    paddingHorizontal: spacing.md,
    fontSize: font.body,
    marginBottom: spacing.sm,
  },
  mockBox: { borderWidth: 1, borderRadius: radius.lg, padding: spacing.lg, gap: spacing.sm },
  mockUser: { borderWidth: 1, borderRadius: radius.md, padding: spacing.md, gap: 2 },
});
