import { router, useLocalSearchParams } from 'expo-router';
import { useState } from 'react';
import { StyleSheet, TextInput, View } from 'react-native';

import { ApiError, NetworkError, userMessage } from '@/api/errors';
import { useAcceptInvitation } from '@/api/queries';
import { useSessionStore } from '@/auth/session-store';
import { AppText } from '@/components/AppText';
import { Button } from '@/components/Button';
import { Card } from '@/components/Card';
import { KeyboardAwareScroll } from '@/components/KeyboardAwareScroll';
import { Wordmark } from '@/components/Wordmark';
import { extractInviteCode } from '@/domain/projects';
import { font, radius, spacing } from '@/theme/colors';
import { useAppTheme } from '@/theme/theme';

const MIN_PASSWORD = 10;

/**
 * "Tenho um convite": a pessoa cola o código recebido da QWERTY, informa o nome e cria a senha.
 * A conta nasce já dentro do projeto do convite e o app entra sozinho em seguida.
 * Aceita o código também pelo link (?token=...).
 */
export function AcceptInvitationScreen() {
  const { colors } = useAppTheme();
  const params = useLocalSearchParams<{ token?: string }>();
  const accept = useAcceptInvitation();
  const signIn = useSessionStore((s) => s.signIn);
  const [token, setToken] = useState(typeof params.token === 'string' ? extractInviteCode(params.token) : '');
  const [fullName, setFullName] = useState('');
  const [password, setPassword] = useState('');
  const [confirm, setConfirm] = useState('');
  const [error, setError] = useState<string | null>(null);
  const [signingIn, setSigningIn] = useState(false);

  async function submit() {
    // O código costuma vir colado de uma mensagem: o servidor ignora espaços, hífens e sinais.
    const code = extractInviteCode(token).trim();
    if (!code) return setError('Cole o código do convite.');
    if (!fullName.trim()) return setError('Informe seu nome.');
    if (password.length < MIN_PASSWORD) return setError(`A senha precisa de pelo menos ${MIN_PASSWORD} caracteres.`);
    if (password !== confirm) return setError('As senhas não conferem.');
    setError(null);
    try {
      const account = await accept.mutateAsync({ token: code, fullName: fullName.trim(), password });
      setSigningIn(true);
      // O guard do layout leva para a área do cliente assim que a sessão abre.
      await signIn(account.email, password);
    } catch (e) {
      setSigningIn(false);
      // O código técnico entre parênteses ajuda o suporte a achar a causa num print.
      const detail = e instanceof ApiError ? ` (${e.status} ${e.code})` : e instanceof NetworkError ? ' (sem conexão com o servidor)' : '';
      setError(`${userMessage(e)}${detail}`);
    }
  }

  const inputStyle = [styles.input, { borderColor: colors.border, backgroundColor: colors.surfaceMuted, color: colors.text }];

  return (
    <KeyboardAwareScroll contentContainerStyle={styles.container}>
        <View style={styles.brand}>
          <Wordmark size="md" />
        </View>
        <Card>
          <AppText variant="heading">Aceitar convite</AppText>
          <AppText variant="small" muted>
            Cole o código que a QWERTY enviou e crie sua senha. Você entra direto no seu projeto.
          </AppText>
          <TextInput
            accessibilityLabel="Código do convite"
            placeholder="Código do convite (ex.: ABCDE-FGHJK-...)"
            placeholderTextColor={colors.textMuted}
            autoCapitalize="characters"
            autoCorrect={false}
            value={token}
            onChangeText={(t) => setToken(extractInviteCode(t))}
            style={inputStyle}
          />
          <TextInput
            accessibilityLabel="Seu nome"
            placeholder="Seu nome completo"
            placeholderTextColor={colors.textMuted}
            autoComplete="name"
            textContentType="name"
            value={fullName}
            onChangeText={setFullName}
            style={inputStyle}
          />
          <TextInput
            accessibilityLabel="Crie uma senha"
            placeholder={`Crie uma senha (mín. ${MIN_PASSWORD} caracteres)`}
            placeholderTextColor={colors.textMuted}
            secureTextEntry
            autoComplete="new-password"
            textContentType="newPassword"
            value={password}
            onChangeText={setPassword}
            style={inputStyle}
          />
          <TextInput
            accessibilityLabel="Repita a senha"
            placeholder="Repita a senha"
            placeholderTextColor={colors.textMuted}
            secureTextEntry
            value={confirm}
            onChangeText={setConfirm}
            onSubmitEditing={() => void submit()}
            style={inputStyle}
          />
          {error ? (
            <AppText variant="small" color={colors.tones.danger.fg} accessibilityRole="alert">
              {error}
            </AppText>
          ) : null}
          <Button label="Criar minha conta" icon="checkmark-circle-outline" loading={accept.isPending || signingIn} onPress={() => void submit()} />
        </Card>
        <Button label="Já tenho conta: entrar" variant="ghost" onPress={() => router.back()} />
    </KeyboardAwareScroll>
  );
}

const styles = StyleSheet.create({
  flex: { flex: 1 },
  container: { flexGrow: 1, justifyContent: 'center', padding: spacing.xl, gap: spacing.lg, maxWidth: 480, width: '100%', alignSelf: 'center' },
  brand: { alignItems: 'center' },
  input: { minHeight: 48, borderWidth: 1, borderRadius: radius.md, paddingHorizontal: spacing.md, fontSize: font.body },
});
