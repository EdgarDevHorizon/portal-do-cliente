import { useEffect, useState } from 'react';
import { KeyboardAvoidingView, Modal, Platform, Pressable, StyleSheet, Switch, TextInput, View } from 'react-native';

import { userMessage } from '@/api/errors';
import { useCreateComment } from '@/api/queries';
import type { Anchor } from '@/api/types';
import { AppText } from '@/components/AppText';
import { Button } from '@/components/Button';
import { useKeyboardHeight } from '@/components/KeyboardAwareScroll';
import { font, radius, spacing } from '@/theme/colors';
import { useAppTheme } from '@/theme/theme';

const MAX_LENGTH = 5000;

/** O que está sendo escrito: comentário novo preso a uma âncora, ou resposta a uma conversa. */
export type ComposerTarget =
  | { kind: 'new'; anchor: Anchor; label: string }
  | { kind: 'reply'; parentId: string; label: string; parentInternal: boolean };

interface CommentComposerProps {
  versionId: string;
  /** null fecha o modal. */
  target: ComposerTarget | null;
  /** Só a equipe pode marcar como nota interna (o cliente nunca vê). */
  allowInternal: boolean;
  onClose: () => void;
  onCreated?: () => void;
}

export function CommentComposer({ versionId, target, allowInternal, onClose, onCreated }: CommentComposerProps) {
  const { colors } = useAppTheme();
  const keyboardHeight = useKeyboardHeight();
  const [body, setBody] = useState('');
  const [internal, setInternal] = useState(false);
  const create = useCreateComment(versionId);

  useEffect(() => {
    if (target) {
      setBody('');
      // Resposta a nota interna continua interna (o backend garante; aqui só refletimos).
      setInternal(target.kind === 'reply' && target.parentInternal);
      create.reset();
    }
    // Reinicia só quando abre com um novo alvo.
  }, [target]);

  async function submit() {
    if (!target || !body.trim()) return;
    const visibility = allowInternal && internal ? 'INTERNAL' : 'CLIENT';
    try {
      await create.mutateAsync(
        target.kind === 'new'
          ? { body: body.trim(), anchor: target.anchor, visibility }
          : { body: body.trim(), parentId: target.parentId, visibility },
      );
      onCreated?.();
      onClose();
    } catch {
      // O erro fica em create.error e aparece no modal.
    }
  }

  const isReply = target?.kind === 'reply';
  const lockedInternal = target?.kind === 'reply' && target.parentInternal;

  return (
    <Modal visible={target !== null} transparent animationType="slide" onRequestClose={onClose}>
      <KeyboardAvoidingView style={styles.flex} behavior={Platform.OS === 'ios' ? 'padding' : undefined}>
        <Pressable style={[styles.flex, { backgroundColor: colors.overlay }]} onPress={onClose} accessibilityLabel="Fechar" />
        <View style={[styles.sheet, { backgroundColor: colors.surface }, Platform.OS === 'android' && { marginBottom: keyboardHeight }]}>
          <AppText variant="heading">{isReply ? 'Responder' : 'Novo comentário'}</AppText>
          <AppText variant="small" muted>
            {target?.label ?? ''}
          </AppText>
          <TextInput
            autoFocus
            multiline
            maxLength={MAX_LENGTH}
            accessibilityLabel={isReply ? 'Texto da resposta' : 'Texto do comentário'}
            placeholder={isReply ? 'Escreva sua resposta' : 'Descreva o ajuste que você quer'}
            placeholderTextColor={colors.textMuted}
            value={body}
            onChangeText={setBody}
            style={[styles.input, { color: colors.text, borderColor: colors.border, backgroundColor: colors.background }]}
          />
          {allowInternal ? (
            <View style={styles.switchRow}>
              <View style={styles.flex}>
                <AppText weight="600">Nota interna</AppText>
                <AppText variant="small" muted>
                  {lockedInternal ? 'Respostas a uma nota interna continuam internas.' : 'Só a equipe vê. O cliente nunca recebe.'}
                </AppText>
              </View>
              <Switch
                value={internal}
                disabled={lockedInternal}
                onValueChange={setInternal}
                accessibilityLabel="Nota interna, visível só para a equipe"
              />
            </View>
          ) : null}
          {create.error ? (
            <AppText accessibilityRole="alert" color={colors.tones.danger.fg}>
              {userMessage(create.error)}
            </AppText>
          ) : null}
          <View style={styles.actions}>
            <View style={styles.flex}>
              <Button label="Cancelar" variant="secondary" fullWidth onPress={onClose} />
            </View>
            <View style={styles.flex}>
              <Button label="Enviar" fullWidth loading={create.isPending} disabled={!body.trim()} onPress={submit} />
            </View>
          </View>
        </View>
      </KeyboardAvoidingView>
    </Modal>
  );
}

const styles = StyleSheet.create({
  flex: { flex: 1 },
  sheet: {
    padding: spacing.xl,
    gap: spacing.md,
    borderTopLeftRadius: radius.lg,
    borderTopRightRadius: radius.lg,
  },
  input: {
    minHeight: 110,
    maxHeight: 220,
    borderWidth: 1,
    borderRadius: radius.md,
    padding: spacing.md,
    fontSize: font.body,
    textAlignVertical: 'top',
  },
  switchRow: { flexDirection: 'row', alignItems: 'center', gap: spacing.md },
  actions: { flexDirection: 'row', gap: spacing.md },
});
