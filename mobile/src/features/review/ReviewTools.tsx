import { useState } from 'react';
import { Alert, StyleSheet, View } from 'react-native';

import { api } from '@/api';
import { userMessage } from '@/api/errors';
import { useAiSummary } from '@/api/queries';
import type { Me, Version } from '@/api/types';
import { AppText } from '@/components/AppText';
import { Button } from '@/components/Button';
import { Card } from '@/components/Card';
import { canSummarizeWithAi, isAiDisabled } from '@/domain/ai';
import { canDownloadFinal } from '@/domain/download';
import { spacing } from '@/theme/colors';
import { useAppTheme } from '@/theme/theme';

import { downloadAndShare } from '@/features/files/share';

/** Ações extras da revisão: baixar o arquivo final (depois da aprovação) e resumo de ajustes com IA (equipe). */
export function ReviewTools({ user, version }: { user: Me | null; version: Version }) {
  const { colors } = useAppTheme();
  const summary = useAiSummary(version.id);
  const [downloading, setDownloading] = useState(false);
  const showDownload = canDownloadFinal(user, version);
  const showSummary = canSummarizeWithAi(user);

  if (!showDownload && !showSummary) {
    return null;
  }

  async function download() {
    setDownloading(true);
    try {
      await downloadAndShare(await api.getVersionDownload(version.id));
    } catch (e) {
      Alert.alert('Não foi possível baixar o arquivo', userMessage(e));
    } finally {
      setDownloading(false);
    }
  }

  return (
    <View style={styles.box}>
      {showDownload ? (
        <Button icon="cloud-download-outline" label="Baixar arquivo final" variant="success" loading={downloading} onPress={() => void download()} />
      ) : null}
      {showSummary ? (
        <Button
          icon="sparkles-outline"
          variant="secondary"
          label="Resumir ajustes com IA"
          loading={summary.isPending}
          onPress={() => summary.mutate()}
        />
      ) : null}
      {summary.data ? (
        <Card>
          <AppText variant="label">Ajustes resumidos pela IA</AppText>
          {summary.data.items.length === 0 ? (
            <AppText variant="small" muted>
              {summary.data.summary}
            </AppText>
          ) : (
            summary.data.items.map((item, i) => (
              <AppText key={`${i}-${item}`} variant="small">
                {`• ${item}`}
              </AppText>
            ))
          )}
          <AppText variant="tiny" muted>
            Gerado por IA a partir de {summary.data.commentCount} comentário(s). Confira antes de repassar.
          </AppText>
        </Card>
      ) : null}
      {summary.error ? (
        <AppText variant="small" color={colors.tones.danger.fg} accessibilityRole="alert">
          {isAiDisabled(summary.error) ? 'A IA ainda não foi ativada no servidor (AI_PROVIDER).' : userMessage(summary.error)}
        </AppText>
      ) : null}
    </View>
  );
}

const styles = StyleSheet.create({
  box: { gap: spacing.sm },
});
