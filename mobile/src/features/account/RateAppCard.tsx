import Ionicons from '@expo/vector-icons/Ionicons';
import { useState } from 'react';
import { Pressable, StyleSheet, TextInput, View } from 'react-native';

import { userMessage } from '@/api/errors';
import { useMyRating, useRateApp } from '@/api/queries';
import { AppText } from '@/components/AppText';
import { Button } from '@/components/Button';
import { Card } from '@/components/Card';
import { font, radius, spacing } from '@/theme/colors';
import { useAppTheme } from '@/theme/theme';

const LABELS = ['', 'Ruim', 'Pode melhorar', 'Bom', 'Muito bom', 'Excelente'];

/** "Avalie o app": nota de 1 a 5 e comentário opcional. Avaliar de novo substitui a anterior. */
export function RateAppCard() {
  const { colors } = useAppTheme();
  const mine = useMyRating();
  const rate = useRateApp();
  // Rascunho local; sem rascunho, mostra o que já foi enviado.
  const [draftScore, setDraftScore] = useState<number | null>(null);
  const [draftComment, setDraftComment] = useState<string | null>(null);
  const [sent, setSent] = useState(false);

  const score = draftScore ?? mine.data?.score ?? 0;
  const comment = draftComment ?? mine.data?.comment ?? '';
  const changed = draftScore !== null || draftComment !== null;
  const star = colors.tones.warning.fg;

  const submit = () => {
    if (score < 1) return;
    rate.mutate(
      { score, comment: comment.trim() || null },
      {
        onSuccess: () => {
          setDraftScore(null);
          setDraftComment(null);
          setSent(true);
        },
      },
    );
  };

  return (
    <Card>
      <AppText variant="label" nativeID="rating-label">
        Avalie o app
      </AppText>
      <AppText variant="small" muted>
        {mine.data?.score ? 'Obrigado! Você pode mudar sua nota quando quiser.' : 'Sua opinião ajuda a QWERTY a melhorar o portal.'}
      </AppText>
      <View style={styles.stars} accessibilityRole="radiogroup" accessibilityLabelledBy="rating-label">
        {[1, 2, 3, 4, 5].map((n) => (
          <Pressable
            key={n}
            accessibilityRole="radio"
            accessibilityState={{ checked: score === n }}
            accessibilityLabel={`${n} ${n === 1 ? 'estrela' : 'estrelas'}: ${LABELS[n]}`}
            hitSlop={6}
            onPress={() => {
              setDraftScore(n);
              setSent(false);
            }}
          >
            <Ionicons name={score >= n ? 'star' : 'star-outline'} size={34} color={star} />
          </Pressable>
        ))}
      </View>
      {score > 0 ? (
        <AppText variant="small" weight="600" style={styles.center}>
          {LABELS[score]}
        </AppText>
      ) : null}
      <TextInput
        accessibilityLabel="Comentário sobre o app (opcional)"
        value={comment}
        onChangeText={(t) => {
          setDraftComment(t);
          setSent(false);
        }}
        placeholder="Conte o que achou (opcional)"
        placeholderTextColor={colors.textMuted}
        multiline
        maxLength={1000}
        style={[styles.input, { borderColor: colors.border, backgroundColor: colors.surfaceMuted, color: colors.text }]}
      />
      {rate.error ? (
        <AppText variant="small" color={colors.tones.danger.fg} accessibilityRole="alert">
          {userMessage(rate.error)}
        </AppText>
      ) : null}
      {sent && !changed ? (
        <AppText variant="small" color={colors.tones.success.fg} accessibilityLiveRegion="polite">
          Avaliação enviada. Valeu!
        </AppText>
      ) : null}
      <Button
        label={mine.data?.score ? 'Atualizar avaliação' : 'Enviar avaliação'}
        icon="star-outline"
        onPress={submit}
        loading={rate.isPending}
        disabled={score < 1 || !changed}
      />
    </Card>
  );
}

const styles = StyleSheet.create({
  stars: { flexDirection: 'row', justifyContent: 'center', gap: spacing.md, paddingVertical: spacing.xs },
  center: { textAlign: 'center' },
  input: {
    minHeight: 64,
    borderWidth: 1,
    borderRadius: radius.md,
    paddingHorizontal: spacing.md,
    paddingVertical: spacing.sm,
    fontSize: font.body,
    textAlignVertical: 'top',
  },
});
