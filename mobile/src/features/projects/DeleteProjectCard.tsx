import { router } from 'expo-router';
import { useState } from 'react';
import { Alert, StyleSheet } from 'react-native';

import { userMessage } from '@/api/errors';
import { useDeleteProject } from '@/api/queries';
import type { Project } from '@/api/types';
import { AppText } from '@/components/AppText';
import { Button } from '@/components/Button';
import { Card } from '@/components/Card';
import { spacing } from '@/theme/colors';
import { useAppTheme } from '@/theme/theme';

/**
 * Excluir projeto (só ADMIN), com confirmação. O projeto some para todos; aprovações,
 * comentários e etapas continuam guardados no histórico.
 */
export function DeleteProjectCard({ project }: { project: Project }) {
  const { colors } = useAppTheme();
  const remove = useDeleteProject();
  const [error, setError] = useState<string | null>(null);

  function confirm() {
    setError(null);
    Alert.alert(
      'Excluir projeto?',
      `"${project.name}" vai sumir do app para você, a equipe e o cliente. O histórico de aprovações e comentários continua guardado.`,
      [
        { text: 'Cancelar', style: 'cancel' },
        {
          text: 'Excluir',
          style: 'destructive',
          onPress: () => {
            remove.mutate(project.id, {
              onSuccess: () => {
                if (router.canGoBack()) router.back();
                else router.replace('/');
              },
              onError: (e) => setError(userMessage(e)),
            });
          },
        },
      ],
    );
  }

  return (
    <Card style={[styles.card, { borderColor: colors.tones.danger.fg }]}>
      <AppText variant="label" color={colors.tones.danger.fg}>
        Zona de perigo
      </AppText>
      <AppText variant="small" muted>
        Excluir tira o projeto do app para todos. O histórico continua guardado.
      </AppText>
      {error ? (
        <AppText variant="small" color={colors.tones.danger.fg} accessibilityRole="alert">
          {error}
        </AppText>
      ) : null}
      <Button label="Excluir projeto" variant="secondary" icon="trash-outline" loading={remove.isPending} onPress={confirm} />
    </Card>
  );
}

const styles = StyleSheet.create({
  card: { borderWidth: 1, gap: spacing.sm },
});
