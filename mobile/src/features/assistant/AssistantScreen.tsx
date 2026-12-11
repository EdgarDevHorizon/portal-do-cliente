import { useState } from 'react';
import { StyleSheet, TextInput, View } from 'react-native';

import { userMessage } from '@/api/errors';
import { useAiChat, useAiChatHistory, useAiStatus, useProjects } from '@/api/queries';
import type { AiChatMessage } from '@/api/types';
import { AppText } from '@/components/AppText';
import { Button } from '@/components/Button';
import { Card } from '@/components/Card';
import { Chip } from '@/components/Chip';
import { KeyboardAwareScroll } from '@/components/KeyboardAwareScroll';
import { Mascot } from '@/components/Mascot';
import { MockBanner } from '@/components/MockBanner';
import { EmptyView, ErrorView, LoadingView } from '@/components/StateViews';
import { AI_MAX_MESSAGE_CHARS, isAiDisabled } from '@/domain/ai';
import { font, radius, spacing } from '@/theme/colors';
import { useAppTheme } from '@/theme/theme';

const SUGGESTIONS = [
  'Em que etapa está o projeto?',
  'Quais ajustes ainda estão em aberto?',
  'Quais entregas já foram aprovadas?',
  'Qual é o prazo final?',
];

/**
 * Assistente de IA por projeto. O servidor só envia ao modelo dados que o usuário já vê
 * (sem notas internas para o cliente) e guarda a conversa por usuário e projeto.
 */
export function AssistantScreen() {
  const { colors } = useAppTheme();
  const status = useAiStatus();
  const projects = useProjects();
  const [chosenProjectId, setProjectId] = useState<string | null>(null);
  // Sem escolha do usuário, usa o primeiro projeto da lista.
  const projectId = chosenProjectId ?? projects.data?.[0]?.id ?? null;

  if (status.isPending || projects.isPending) {
    return <LoadingView label="Preparando o assistente..." />;
  }

  if (projects.error) {
    // Sem a lista não dá para escolher o projeto; não é o mesmo que "nenhum projeto".
    return <ErrorView error={projects.error} onRetry={projects.refetch} />;
  }

  const disabled = (status.data && !status.data.enabled) || isAiDisabled(status.error);

  return (
    <View style={styles.flex}>
      <MockBanner />
      <KeyboardAwareScroll contentContainerStyle={styles.container}>
        <View style={[styles.hero, { backgroundImage: colors.gradients.hero, backgroundColor: colors.chrome }]}>
          <Mascot size={88} />
          <View style={styles.heroText}>
            <AppText variant="heading" color="#FFFFFF">
              Oi! Eu sou o Digazinho
            </AppText>
            <AppText variant="small" color="rgba(255, 255, 255, 0.85)">
              O assistente da QWERTY. Pergunte sobre status, etapas, prazos e ajustes do projeto. Respondo só com o
              que você já vê no portal.
            </AppText>
          </View>
        </View>

        {disabled ? (
          <Card style={styles.row}>
            <Mascot pose="pensando" size={56} />
            <View style={styles.flex}>
              <AppText weight="600">O assistente ainda não está ativo</AppText>
              <AppText variant="small" muted>
                A QWERTY ainda não ligou o serviço de IA. Enquanto isso, fale com a equipe pelo projeto.
              </AppText>
            </View>
          </Card>
        ) : (projects.data ?? []).length === 0 ? (
          <EmptyView icon="albums-outline" title="Nenhum projeto ainda" description="O assistente responde sobre os projetos em que você está." />
        ) : (
          <>
            <View style={styles.chips} accessibilityRole="radiogroup">
              {(projects.data ?? []).map((p) => (
                <Chip key={p.id} label={p.name} selected={projectId === p.id} onPress={() => setProjectId(p.id)} />
              ))}
            </View>
            {projectId ? <ProjectChat key={projectId} projectId={projectId} /> : null}
          </>
        )}
      </KeyboardAwareScroll>
    </View>
  );
}

export function ProjectChat({ projectId }: { projectId: string }) {
  const { colors } = useAppTheme();
  const history = useAiChatHistory(projectId);
  const chat = useAiChat(projectId);
  const [text, setText] = useState('');

  const send = (message: string) => {
    const trimmed = message.trim();
    if (!trimmed || chat.isPending) return;
    chat.mutate(trimmed, { onSuccess: () => setText('') });
  };

  const messages: AiChatMessage[] = history.data ?? [];
  const tooLong = text.length > AI_MAX_MESSAGE_CHARS;

  return (
    <View style={styles.chat}>
      {history.error ? (
        <Card>
          <AppText variant="small" color={colors.tones.danger.fg} accessibilityRole="alert">
            Não foi possível carregar a conversa: {userMessage(history.error)}
          </AppText>
          <Button compact variant="secondary" label="Tentar de novo" onPress={() => void history.refetch()} />
        </Card>
      ) : null}

      {messages.length === 0 && !history.isPending && !history.error ? (
        <Card>
          <AppText variant="label">Experimente perguntar</AppText>
          {SUGGESTIONS.map((s) => (
            <Button key={s} compact variant="ghost" label={s} onPress={() => send(s)} disabled={chat.isPending} />
          ))}
        </Card>
      ) : null}

      {messages.map((m) =>
        m.role === 'USER' ? (
          <View key={m.id} style={[styles.bubble, styles.userBubble, { backgroundImage: colors.gradients.button, backgroundColor: colors.primary }]}>
            <AppText color="#FFFFFF">{m.content}</AppText>
          </View>
        ) : (
          <View key={m.id} style={styles.botRow}>
            <Mascot size={32} />
            <View style={[styles.bubble, styles.botBubble, { backgroundColor: colors.surface, borderColor: colors.border }]}>
              <AppText color={colors.text}>{m.content}</AppText>
            </View>
          </View>
        ),
      )}

      {chat.isPending ? (
        <View style={styles.botRow}>
          <Mascot pose="pensando" size={32} />
          <AppText variant="small" muted accessibilityLiveRegion="polite">
            O Digazinho está pensando...
          </AppText>
        </View>
      ) : null}
      {chat.error ? (
        <AppText variant="small" color={colors.tones.danger.fg} accessibilityRole="alert">
          {isAiDisabled(chat.error) ? 'O assistente ainda não foi ativado pela QWERTY.' : userMessage(chat.error)}
        </AppText>
      ) : null}

      <View style={styles.inputRow}>
        <TextInput
          accessibilityLabel="Pergunta para o assistente"
          value={text}
          onChangeText={setText}
          placeholder="Escreva sua pergunta"
          placeholderTextColor={colors.textMuted}
          multiline
          style={[styles.input, { borderColor: tooLong ? colors.tones.danger.fg : colors.border, backgroundColor: colors.surface, color: colors.text }]}
        />
        <Button label="Enviar" compact loading={chat.isPending} disabled={!text.trim() || tooLong} onPress={() => send(text)} />
      </View>
      {tooLong ? (
        <AppText variant="tiny" color={colors.tones.danger.fg}>
          Máximo de {AI_MAX_MESSAGE_CHARS} caracteres ({text.length} agora).
        </AppText>
      ) : null}
    </View>
  );
}

const styles = StyleSheet.create({
  flex: { flex: 1 },
  container: { padding: spacing.lg, gap: spacing.lg, paddingBottom: spacing.xxl },
  hero: {
    borderRadius: radius.lg,
    padding: spacing.lg,
    flexDirection: 'row',
    alignItems: 'center',
    gap: spacing.md,
    borderWidth: 1,
    borderColor: 'rgba(255, 255, 255, 0.18)',
  },
  heroText: { flex: 1, gap: spacing.xs },
  row: { flexDirection: 'row', alignItems: 'center', gap: spacing.md },
  botRow: { flexDirection: 'row', alignItems: 'flex-end', gap: spacing.sm, alignSelf: 'flex-start', maxWidth: '92%' },
  userBubble: { alignSelf: 'flex-end' },
  botBubble: { flexShrink: 1, borderWidth: 1, borderBottomLeftRadius: 4 },
  chips: { flexDirection: 'row', flexWrap: 'wrap', gap: spacing.sm },
  chat: { gap: spacing.sm },
  bubble: { maxWidth: '85%', borderRadius: radius.md, paddingHorizontal: spacing.md, paddingVertical: spacing.sm },
  inputRow: { flexDirection: 'row', gap: spacing.sm, alignItems: 'flex-end' },
  input: { flex: 1, minHeight: 44, maxHeight: 120, borderWidth: 1, borderRadius: radius.md, paddingHorizontal: spacing.md, paddingVertical: spacing.sm, fontSize: font.body },
});
