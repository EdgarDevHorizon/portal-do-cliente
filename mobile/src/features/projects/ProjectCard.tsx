import Ionicons from '@expo/vector-icons/Ionicons';
import { router } from 'expo-router';
import { Pressable, StyleSheet, View } from 'react-native';

import type { Project } from '@/api/types';
import { AppText } from '@/components/AppText';
import { dueLabel, formatDate } from '@/domain/format';
import { PROJECT_STATUS, SERVICE_TYPE } from '@/domain/labels';
import { SERVICE_ICON, serviceGradient } from '@/domain/metrics';
import { radius, spacing } from '@/theme/colors';
import { useAppTheme } from '@/theme/theme';

/** Cartão do projeto no formato do card "Olá": degradê por tipo de serviço e texto branco. */
export function ProjectCard({ project, showClient, isApprover }: { project: Project; showClient: boolean; isApprover: boolean }) {
  const { scheme, colors } = useAppTheme();
  const status = PROJECT_STATUS[project.status];
  const progress = typeof project.progressPct === 'number' ? Math.max(0, Math.min(100, project.progressPct)) : null;

  return (
    <Pressable
      accessibilityRole="button"
      accessibilityLabel={`${project.name}, ${status.label}`}
      accessibilityHint="Abre o detalhe do projeto"
      onPress={() => router.push({ pathname: '/projeto/[id]', params: { id: project.id } })}
      style={({ pressed }) => [
        styles.card,
        { backgroundImage: serviceGradient(project.serviceType, scheme), backgroundColor: colors.chrome },
        pressed && styles.pressed,
      ]}
    >
      {/* Ícone do serviço grande e quase transparente, como marca d'água. */}
      <Ionicons name={SERVICE_ICON[project.serviceType]} size={120} color="rgba(255, 255, 255, 0.12)" style={styles.watermark} />

      <View style={styles.row}>
        <View style={styles.service}>
          <Ionicons name={SERVICE_ICON[project.serviceType]} size={14} color="#FFFFFF" />
          <AppText variant="tiny" weight="600" color="rgba(255, 255, 255, 0.9)" numberOfLines={1} style={styles.shrink}>
            {SERVICE_TYPE[project.serviceType]} · {project.code}
            {showClient && project.clientName ? ` · ${project.clientName}` : ''}
          </AppText>
        </View>
        <View style={styles.pill}>
          <AppText variant="tiny" weight="700" color="#FFFFFF">
            {status.label}
          </AppText>
        </View>
      </View>

      <AppText variant="heading" color="#FFFFFF" numberOfLines={2}>
        {project.name}
      </AppText>

      {progress !== null ? (
        <View style={styles.progressBlock} accessible accessibilityLabel={`Progresso ${progress}%`}>
          <View style={styles.track}>
            <View style={[styles.fill, { width: `${progress}%` }]} />
          </View>
          <AppText variant="tiny" weight="700" color="#FFFFFF">
            {progress}%
          </AppText>
        </View>
      ) : null}

      <View style={styles.row}>
        <AppText variant="small" color="rgba(255, 255, 255, 0.85)">
          Prazo {formatDate(project.dueDate)}
          {project.status !== 'COMPLETED' && project.dueDate ? ` · ${dueLabel(project.dueDate)}` : ''}
        </AppText>
        {isApprover ? (
          <View style={[styles.pill, styles.approver]}>
            <Ionicons name="checkmark-circle" size={12} color="#11131A" />
            <AppText variant="tiny" weight="700" color="#11131A">
              Você aprova
            </AppText>
          </View>
        ) : (
          <Ionicons name="chevron-forward" size={18} color="rgba(255, 255, 255, 0.8)" />
        )}
      </View>
    </Pressable>
  );
}

const styles = StyleSheet.create({
  card: {
    borderRadius: radius.lg,
    padding: spacing.lg,
    gap: spacing.sm,
    overflow: 'hidden',
    borderWidth: 1,
    borderColor: 'rgba(255, 255, 255, 0.16)',
  },
  pressed: { opacity: 0.85, transform: [{ scale: 0.99 }] },
  watermark: { position: 'absolute', right: -18, bottom: -22 },
  row: { flexDirection: 'row', justifyContent: 'space-between', alignItems: 'center', gap: spacing.sm },
  service: { flexDirection: 'row', alignItems: 'center', gap: 6, flexShrink: 1 },
  shrink: { flexShrink: 1 },
  pill: {
    flexDirection: 'row',
    alignItems: 'center',
    gap: 4,
    backgroundColor: 'rgba(255, 255, 255, 0.2)',
    borderRadius: radius.pill,
    paddingHorizontal: spacing.sm,
    paddingVertical: 3,
  },
  approver: { backgroundColor: '#FFFFFF' },
  progressBlock: { flexDirection: 'row', alignItems: 'center', gap: spacing.sm },
  track: { flex: 1, height: 6, borderRadius: 3, backgroundColor: 'rgba(255, 255, 255, 0.25)', overflow: 'hidden' },
  fill: { height: 6, borderRadius: 3, backgroundColor: '#FFFFFF' },
});
