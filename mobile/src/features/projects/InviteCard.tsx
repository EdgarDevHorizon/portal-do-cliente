import Ionicons from '@expo/vector-icons/Ionicons';
import * as Clipboard from 'expo-clipboard';
import { useState } from 'react';
import { Share, StyleSheet, Switch, TextInput, View } from 'react-native';

import { userMessage } from '@/api/errors';
import { useInviteClientUser, useProjectMembers } from '@/api/queries';
import type { CreatedInvitation, Project } from '@/api/types';
import { ROLE_LABELS } from '@/auth/roles';
import { AppText } from '@/components/AppText';
import { Button } from '@/components/Button';
import { Card } from '@/components/Card';
import { inviteMessage } from '@/domain/projects';
import { font, radius, spacing } from '@/theme/colors';
import { useAppTheme } from '@/theme/theme';

const EMAIL_PATTERN = /^[^\s@]+@[^\s@]+\.[^\s@]+$/;

/**
 * Pessoas do projeto e convite (só ADMIN). O convite gera um código que o admin manda por
 * WhatsApp; ao aceitar, a pessoa cria a senha e já entra neste projeto (como aprovadora, se marcado).
 */
export function InviteCard({ project }: { project: Project }) {
  const { colors } = useAppTheme();
  const members = useProjectMembers(project.id);
  const invite = useInviteClientUser(project.id);
  const [email, setEmail] = useState('');
  const [approver, setApprover] = useState(false);
  const [error, setError] = useState<string | null>(null);
  const [created, setCreated] = useState<CreatedInvitation | null>(null);
  const [copied, setCopied] = useState(false);

  const hasApprover = members.data?.some((m) => m.approver) ?? false;

  async function submit() {
    const value = email.trim().toLowerCase();
    if (!EMAIL_PATTERN.test(value)) {
      setError('Informe um e-mail válido.');
      return;
    }
    setError(null);
    try {
      const result = await invite.mutateAsync({
        clientId: project.clientId,
        invitation: { email: value, projectId: project.id, approver },
      });
      setCreated(result);
      setCopied(false);
      setEmail('');
      setApprover(false);
    } catch (e) {
      setError(userMessage(e));
    }
  }

  const message = created
    ? inviteMessage({ projectName: project.name, email: created.email, token: created.acceptToken, approver: created.approver })
    : '';

  return (
    <Card>
      <AppText variant="heading">Pessoas do projeto</AppText>
      {members.data && members.data.length > 0 ? (
        members.data.map((m) => (
          <View key={m.userId} style={styles.member}>
            <Ionicons name={m.approver ? 'checkmark-circle' : 'person-circle-outline'} size={20} color={m.approver ? colors.tones.success.fg : colors.textMuted} />
            <View style={styles.flex}>
              <AppText variant="small" weight="600">
                {m.fullName}
              </AppText>
              <AppText variant="tiny" muted>
                {m.email} · {m.approver ? 'Aprovador(a)' : ROLE_LABELS[m.role]}
              </AppText>
            </View>
          </View>
        ))
      ) : (
        <AppText variant="small" muted>
          {members.isPending ? 'Carregando...' : 'Ninguém do cliente ainda. Convide abaixo.'}
        </AppText>
      )}

      <View style={[styles.divider, { backgroundColor: colors.border }]} />
      <AppText variant="label">Convidar alguém do cliente</AppText>
      <TextInput
        accessibilityLabel="E-mail da pessoa convidada"
        placeholder="email@cliente.com.br"
        placeholderTextColor={colors.textMuted}
        autoCapitalize="none"
        keyboardType="email-address"
        value={email}
        onChangeText={setEmail}
        style={[styles.input, { borderColor: colors.border, backgroundColor: colors.surfaceMuted, color: colors.text }]}
      />
      <View style={styles.switchRow}>
        <View style={styles.flex}>
          <AppText variant="small" weight="600">
            É quem aprova as entregas
          </AppText>
          <AppText variant="tiny" muted>
            {hasApprover ? 'Substitui o aprovador atual quando aceitar.' : 'Só o aprovador dá o OK final em cada versão.'}
          </AppText>
        </View>
        <Switch accessibilityLabel="É quem aprova as entregas" value={approver} onValueChange={setApprover} />
      </View>
      {error ? (
        <AppText variant="small" color={colors.tones.danger.fg} accessibilityRole="alert">
          {error}
        </AppText>
      ) : null}
      <Button label="Gerar convite" icon="person-add-outline" loading={invite.isPending} onPress={() => void submit()} />

      {created ? (
        <View style={[styles.result, { backgroundColor: colors.tones.success.bg }]} accessibilityLiveRegion="polite">
          <AppText variant="small" weight="700" color={colors.tones.success.fg}>
            Convite criado para {created.email}
          </AppText>
          <AppText variant="tiny" color={colors.tones.success.fg}>
            Mande a mensagem abaixo. O código vale 7 dias e só funciona uma vez. Ele não aparece de novo depois que você sair desta tela.
          </AppText>
          <AppText variant="small" selectable style={[styles.code, { backgroundColor: colors.surface, color: colors.text }]}>
            {created.acceptToken}
          </AppText>
          <View style={styles.actions}>
            <Button compact label="Enviar (WhatsApp...)" icon="share-social-outline" onPress={() => void Share.share({ message })} />
            <Button
              compact
              variant="secondary"
              label={copied ? 'Mensagem copiada' : 'Copiar mensagem'}
              icon="copy-outline"
              onPress={() => {
                void Clipboard.setStringAsync(message).then(() => setCopied(true));
              }}
            />
          </View>
        </View>
      ) : null}
    </Card>
  );
}

const styles = StyleSheet.create({
  flex: { flex: 1 },
  member: { flexDirection: 'row', alignItems: 'center', gap: spacing.sm },
  divider: { height: StyleSheet.hairlineWidth, marginVertical: spacing.xs },
  input: { minHeight: 44, borderWidth: 1, borderRadius: radius.md, paddingHorizontal: spacing.md, fontSize: font.body },
  switchRow: { flexDirection: 'row', alignItems: 'center', gap: spacing.md },
  result: { gap: spacing.xs, padding: spacing.md, borderRadius: radius.md },
  code: { padding: spacing.sm, borderRadius: radius.sm, fontFamily: 'monospace' },
  actions: { flexDirection: 'row', flexWrap: 'wrap', gap: spacing.sm },
});
