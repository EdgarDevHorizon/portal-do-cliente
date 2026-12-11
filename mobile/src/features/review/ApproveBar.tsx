import { Alert, StyleSheet, View } from 'react-native';

import { userMessage } from '@/api/errors';
import type { Me, Version } from '@/api/types';
import { AppText } from '@/components/AppText';
import { Badge } from '@/components/Badge';
import { Button } from '@/components/Button';
import {
  canShowApproveButton,
  isDesignatedApprover,
  needsOpenCommentsConfirmation,
  openCommentsMessage,
} from '@/domain/approval';
import { VERSION_STATUS } from '@/domain/labels';
import { radius, spacing } from '@/theme/colors';
import { useAppTheme } from '@/theme/theme';

import { useUndoableApproval, type CommitApproval } from './useUndoableApproval';

interface ApproveBarProps {
  user: Me | null;
  version: Version;
  onCommit: CommitApproval;
}

/**
 * Barra fixa de aprovação. O botão só aparece para o aprovador designado (ver domain/approval).
 * Com ajustes em aberto, pede confirmação. Depois, 5 s para desfazer antes de enviar.
 */
export function ApproveBar({ user, version, onCommit }: ApproveBarProps) {
  const { colors } = useAppTheme();
  const approval = useUndoableApproval(onCommit);
  const visible = canShowApproveButton(user, version);

  if (approval.phase === 'countdown') {
    return (
      <View style={[styles.bar, { backgroundColor: colors.text }]} accessibilityLiveRegion="polite">
        <AppText color={colors.background} style={styles.flex} weight="600">
          Aprovando a v{version.versionNumber} em {approval.secondsLeft} s
        </AppText>
        <Button label="Desfazer" variant="secondary" compact onPress={approval.undo} />
      </View>
    );
  }

  if (approval.phase === 'submitting') {
    return (
      <View style={[styles.bar, { backgroundColor: colors.surface, borderColor: colors.border }]}>
        <View style={styles.flex}>
          <Button label="Registrando aprovação..." loading fullWidth />
        </View>
      </View>
    );
  }

  if (approval.phase === 'done' || version.reviewStatus === 'APPROVED') {
    return (
      <View style={[styles.bar, { backgroundColor: colors.tones.success.bg }]} accessibilityLiveRegion="polite">
        <AppText color={colors.tones.success.fg} weight="600">
          Versão {version.versionNumber} aprovada
        </AppText>
      </View>
    );
  }

  if (approval.phase === 'error') {
    return (
      <View style={[styles.bar, { backgroundColor: colors.tones.danger.bg }]} accessibilityRole="alert">
        <AppText color={colors.tones.danger.fg} style={styles.flex}>
          {userMessage(approval.error)}
        </AppText>
        <Button label="Ok" variant="secondary" compact onPress={approval.reset} />
      </View>
    );
  }

  if (!visible) {
    // Quem não é o aprovador vê o status e, se for do cliente, por que não há botão.
    const isClient = user?.role === 'CLIENT';
    return (
      <View style={[styles.bar, { backgroundColor: colors.surface, borderColor: colors.border }]}>
        <Badge status={VERSION_STATUS[version.reviewStatus]} />
        {isClient && !isDesignatedApprover(user, version.projectId) && version.reviewStatus === 'IN_REVIEW' ? (
          <AppText variant="small" muted style={styles.flex}>
            Você pode comentar. A aprovação é feita pelo aprovador designado do projeto.
          </AppText>
        ) : null}
      </View>
    );
  }

  function onPressApprove() {
    if (needsOpenCommentsConfirmation(version.openCommentsCount)) {
      Alert.alert('Ajustes em aberto', openCommentsMessage(version.openCommentsCount), [
        { text: 'Cancelar', style: 'cancel' },
        { text: 'Aprovar mesmo assim', onPress: () => approval.schedule(true) },
      ]);
      return;
    }
    approval.schedule(false);
  }

  return (
    <View style={[styles.bar, { backgroundColor: colors.surface, borderColor: colors.border }]}>
      <View style={styles.flex}>
        <Button
          label={`Aprovar v${version.versionNumber}`}
          icon="checkmark-circle-outline"
          variant="success"
          fullWidth
          onPress={onPressApprove}
          accessibilityHint="Registra a aprovação desta versão. Você terá 5 segundos para desfazer."
        />
      </View>
    </View>
  );
}

const styles = StyleSheet.create({
  bar: {
    flexDirection: 'row',
    alignItems: 'center',
    gap: spacing.md,
    padding: spacing.md,
    borderTopWidth: StyleSheet.hairlineWidth,
    borderRadius: radius.lg,
    minHeight: 64,
  },
  flex: { flex: 1 },
});
