import { useState } from 'react';
import { StyleSheet, TextInput } from 'react-native';

import { userMessage } from '@/api/errors';
import { useChangePassword } from '@/api/queries';
import { AppText } from '@/components/AppText';
import { Button } from '@/components/Button';
import { Card } from '@/components/Card';
import { font, radius, spacing } from '@/theme/colors';
import { useAppTheme } from '@/theme/theme';

const MIN_PASSWORD = 10;

/** Trocar senha: exige a atual; a nova vale no próximo login. */
export function ChangePasswordCard() {
  const { colors } = useAppTheme();
  const change = useChangePassword();
  const [open, setOpen] = useState(false);
  const [current, setCurrent] = useState('');
  const [next, setNext] = useState('');
  const [confirm, setConfirm] = useState('');
  const [error, setError] = useState<string | null>(null);
  const [done, setDone] = useState(false);

  async function submit() {
    if (!current) return setError('Informe a senha atual.');
    if (next.length < MIN_PASSWORD) return setError(`A senha nova precisa de pelo menos ${MIN_PASSWORD} caracteres.`);
    if (next !== confirm) return setError('As senhas novas não conferem.');
    setError(null);
    try {
      await change.mutateAsync({ currentPassword: current, newPassword: next });
      setCurrent('');
      setNext('');
      setConfirm('');
      setDone(true);
      setOpen(false);
    } catch (e) {
      setError(userMessage(e));
    }
  }

  const inputStyle = [styles.input, { borderColor: colors.border, backgroundColor: colors.surfaceMuted, color: colors.text }];

  return (
    <Card>
      <AppText variant="label">Senha</AppText>
      {done ? (
        <AppText variant="small" color={colors.tones.success.fg} accessibilityLiveRegion="polite">
          Senha alterada. Use a nova no próximo login.
        </AppText>
      ) : null}
      {!open ? (
        <Button
          label="Trocar senha"
          variant="secondary"
          icon="key-outline"
          onPress={() => {
            setOpen(true);
            setDone(false);
          }}
        />
      ) : (
        <>
          <TextInput accessibilityLabel="Senha atual" placeholder="Senha atual" placeholderTextColor={colors.textMuted} secureTextEntry autoComplete="current-password" value={current} onChangeText={setCurrent} style={inputStyle} />
          <TextInput accessibilityLabel="Senha nova" placeholder={`Senha nova (mín. ${MIN_PASSWORD} caracteres)`} placeholderTextColor={colors.textMuted} secureTextEntry autoComplete="new-password" value={next} onChangeText={setNext} style={inputStyle} />
          <TextInput accessibilityLabel="Repita a senha nova" placeholder="Repita a senha nova" placeholderTextColor={colors.textMuted} secureTextEntry value={confirm} onChangeText={setConfirm} onSubmitEditing={() => void submit()} style={inputStyle} />
          {error ? (
            <AppText variant="small" color={colors.tones.danger.fg} accessibilityRole="alert">
              {error}
            </AppText>
          ) : null}
          <Button label="Salvar senha nova" icon="checkmark-outline" loading={change.isPending} onPress={() => void submit()} />
          <Button label="Cancelar" variant="ghost" onPress={() => { setOpen(false); setError(null); }} />
        </>
      )}
    </Card>
  );
}

const styles = StyleSheet.create({
  input: { minHeight: 44, borderWidth: 1, borderRadius: radius.md, paddingHorizontal: spacing.md, fontSize: font.body },
});
