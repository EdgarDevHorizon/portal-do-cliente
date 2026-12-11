import Ionicons from '@expo/vector-icons/Ionicons';
import { router, Stack, useLocalSearchParams } from 'expo-router';
import type { ComponentProps } from 'react';
import { RefreshControl, StyleSheet, View } from 'react-native';

import { useActivity, useDeliverables, useProject, useProjectMembers, useStages } from '@/api/queries';
import type { ActivityItem, Deliverable, MediaKind, Stage } from '@/api/types';
import { userMessage } from '@/api/errors';
import { isDesignatedApprover } from '@/domain/approval';
import { isStaffRole } from '@/auth/roles';
import { useSessionStore } from '@/auth/session-store';
import { AppText } from '@/components/AppText';
import { Badge } from '@/components/Badge';
import { Card } from '@/components/Card';
import { KeyboardAwareScroll } from '@/components/KeyboardAwareScroll';
import { ProgressBar } from '@/components/ProgressBar';
import { ErrorView, LoadingView } from '@/components/StateViews';
import { dueLabel, formatDate } from '@/domain/format';
import { DELIVERABLE_STATUS, PROJECT_STATUS, SERVICE_TYPE, STAGE_STATUS } from '@/domain/labels';
import { spacing } from '@/theme/colors';
import { useAppTheme } from '@/theme/theme';

import { BudgetCard } from './BudgetCard';
import { DeleteProjectCard } from './DeleteProjectCard';
import { InviteCard } from './InviteCard';

const MEDIA_ICON: Record<MediaKind, ComponentProps<typeof Ionicons>['name']> = {
  VIDEO: 'film-outline',
  IMAGE: 'image-outline',
  PDF: 'document-text-outline',
};

export function ProjectDetailScreen() {
  const { id } = useLocalSearchParams<{ id: string }>();
  const projectId = String(id);
  const user = useSessionStore((s) => s.user);
  const project = useProject(projectId);
  const stages = useStages(projectId);
  const deliverables = useDeliverables(projectId);
  const activity = useActivity(projectId);
  // O nome do responsável vem dos membros quando o backend não manda pmName.
  const members = useProjectMembers(projectId, !!project.data && !project.data.pmName && !!project.data.pmId);
  const { colors } = useAppTheme();

  if (project.isPending) {
    return <LoadingView label="Carregando projeto..." />;
  }
  if (project.error) {
    return <ErrorView error={project.error} onRetry={project.refetch} />;
  }

  const p = project.data;
  const pmName = p.pmName ?? members.data?.find((m) => m.userId === p.pmId)?.fullName ?? 'A definir';
  const refreshing = project.isRefetching || stages.isRefetching || deliverables.isRefetching;
  const approver = isDesignatedApprover(user, p.id);
  const staff = !!user && isStaffRole(user.role);

  return (
    <>
      <Stack.Screen options={{ title: p.code }} />
      <KeyboardAwareScroll
        contentContainerStyle={styles.container}
        refreshControl={
          <RefreshControl
            refreshing={refreshing}
            tintColor={colors.primary}
            onRefresh={() => {
              void project.refetch();
              void stages.refetch();
              void deliverables.refetch();
              void activity.refetch();
            }}
          />
        }
      >
        <View style={styles.section}>
          <View style={styles.row}>
            <AppText variant="small" muted>
              {SERVICE_TYPE[p.serviceType]}
              {p.clientName ? ` · ${p.clientName}` : ''}
            </AppText>
            <Badge status={PROJECT_STATUS[p.status]} />
          </View>
          <AppText variant="title">{p.name}</AppText>
          {p.description ? <AppText muted>{p.description}</AppText> : null}
          {typeof p.progressPct === 'number' ? (
            <ProgressBar value={p.progressPct} label={`Progresso ${p.progressPct}%`} />
          ) : null}
        </View>

        <Card>
          <InfoRow icon="person-outline" label="Responsável" value={pmName} />
          <InfoRow icon="calendar-outline" label="Início" value={formatDate(p.startDate)} />
          <InfoRow
            icon="flag-outline"
            label="Prazo final"
            value={`${formatDate(p.dueDate)}${p.dueDate && p.status !== 'COMPLETED' ? ` · ${dueLabel(p.dueDate)}` : ''}`}
          />
          {approver ? (
            <InfoRow icon="checkmark-done-outline" label="Seu papel" value="Aprovador designado" />
          ) : null}
        </Card>

        <BudgetCard projectId={p.id} role={user?.role} />

        {user?.role === 'ADMIN' ? <InviteCard project={p} /> : null}

        <View style={styles.section}>
          <AppText variant="heading">Entregas para revisar</AppText>
          {deliverables.isPending ? (
            <AppText muted>Carregando entregas...</AppText>
          ) : deliverables.error ? (
            <AppText muted>Entregas indisponíveis: {userMessage(deliverables.error)}</AppText>
          ) : deliverables.data.length === 0 ? (
            <AppText muted>Nenhuma entrega publicada ainda.</AppText>
          ) : (
            deliverables.data.map((d) => <DeliverableCard key={d.id} deliverable={d} staff={staff} />)
          )}
        </View>

        <View style={styles.section}>
          <AppText variant="heading">Etapas</AppText>
          {stages.isPending ? (
            <AppText muted>Carregando etapas...</AppText>
          ) : stages.error ? (
            <AppText muted>Etapas indisponíveis: {userMessage(stages.error)}</AppText>
          ) : stages.data.length === 0 ? (
            <AppText muted>As etapas ainda não foram definidas.</AppText>
          ) : (
            <Card>
              {[...stages.data]
                .sort((a, b) => a.position - b.position)
                .map((s, index, all) => (
                  <StageRow key={s.id} stage={s} last={index === all.length - 1} />
                ))}
            </Card>
          )}
        </View>

        <View style={styles.section}>
          <AppText variant="heading">Atividade recente</AppText>
          {activity.isPending ? (
            <AppText muted>Carregando atividade...</AppText>
          ) : activity.error ? (
            <AppText muted>Atividade indisponível: {userMessage(activity.error)}</AppText>
          ) : activity.data.length === 0 ? (
            <AppText muted>Nenhuma atividade registrada ainda.</AppText>
          ) : (
            <Card>
              {activity.data.slice(0, 10).map((a) => (
                <ActivityRow key={a.id} item={a} />
              ))}
            </Card>
          )}
        </View>

        {user?.role === 'ADMIN' ? <DeleteProjectCard project={p} /> : null}
      </KeyboardAwareScroll>
    </>
  );
}

function InfoRow({ icon, label, value }: { icon: ComponentProps<typeof Ionicons>['name']; label: string; value: string }) {
  const { colors } = useAppTheme();
  return (
    <View style={styles.infoRow} accessible accessibilityLabel={`${label}: ${value}`}>
      <Ionicons name={icon} size={18} color={colors.textMuted} />
      <AppText variant="small" muted style={styles.infoLabel}>
        {label}
      </AppText>
      <AppText variant="small" weight="600" style={styles.infoValue}>
        {value}
      </AppText>
    </View>
  );
}

function StageRow({ stage, last }: { stage: Stage; last: boolean }) {
  const { colors } = useAppTheme();
  const status = STAGE_STATUS[stage.status];
  const dotColor = colors.tones[status.tone].fg;
  return (
    <View style={styles.stage} accessible accessibilityLabel={`Etapa ${stage.name}, ${status.label}`}>
      <View style={styles.rail}>
        <View style={[styles.dot, { backgroundColor: stage.status === 'DONE' ? dotColor : 'transparent', borderColor: dotColor }]} />
        {!last ? <View style={[styles.line, { backgroundColor: colors.border }]} /> : null}
      </View>
      <View style={styles.stageBody}>
        <View style={styles.row}>
          <AppText weight="600">{stage.name}</AppText>
          <Badge status={status} />
        </View>
        <AppText variant="small" muted>
          {stage.ownerName ?? 'Sem responsável'} · prazo {formatDate(stage.dueDate)}
        </AppText>
      </View>
    </View>
  );
}

function ActivityRow({ item }: { item: ActivityItem }) {
  return (
    <View style={styles.activity} accessible accessibilityLabel={`${item.summary}, ${formatDate(item.occurredAt)}`}>
      <AppText variant="small">{item.summary}</AppText>
      <AppText variant="tiny" muted>
        {formatDate(item.occurredAt)}
        {item.actorName ? ` · ${item.actorName}` : ''}
      </AppText>
    </View>
  );
}

/**
 * O cliente abre a versão publicada atual. A equipe também vê o rascunho mais recente
 * (latestVersion*, que o backend nunca manda ao cliente) e abre ele quando ainda não há publicação.
 */
function DeliverableCard({ deliverable, staff }: { deliverable: Deliverable; staff: boolean }) {
  const { colors } = useAppTheme();
  const draftNumber =
    staff && deliverable.latestVersionStatus === 'DRAFT' ? (deliverable.latestVersionNumber ?? null) : null;
  const versionId = deliverable.currentVersionId ?? (staff ? (deliverable.latestVersionId ?? null) : null);
  return (
    <Card
      onPress={versionId ? () => router.push({ pathname: '/revisao/[versionId]', params: { versionId } }) : undefined}
      accessibilityLabel={`${deliverable.title}, ${DELIVERABLE_STATUS[deliverable.reviewStatus].label}`}
      accessibilityHint="Abre a revisão da versão atual"
    >
      <View style={styles.deliverable}>
        <View style={[styles.mediaIcon, { backgroundColor: colors.tones.brand.bg }]}>
          <Ionicons name={MEDIA_ICON[deliverable.mediaKind]} size={22} color={colors.tones.brand.fg} />
        </View>
        <View style={styles.flex}>
          <AppText weight="600">{deliverable.title}</AppText>
          <AppText variant="small" muted>
            {deliverable.currentVersionNumber ? `Versão ${deliverable.currentVersionNumber}` : 'Sem versão'}
            {deliverable.dueDate ? ` · prazo ${formatDate(deliverable.dueDate)}` : ''}
          </AppText>
          {draftNumber ? (
            <AppText variant="small" muted>
              Rascunho v{draftNumber} aguardando publicação (só a equipe vê)
            </AppText>
          ) : null}
          <Badge status={DELIVERABLE_STATUS[deliverable.reviewStatus]} />
        </View>
        {versionId ? <Ionicons name="chevron-forward" size={20} color={colors.textMuted} /> : null}
      </View>
    </Card>
  );
}

const styles = StyleSheet.create({
  flex: { flex: 1, gap: 4 },
  container: { padding: spacing.lg, gap: spacing.xl },
  section: { gap: spacing.sm },
  row: { flexDirection: 'row', justifyContent: 'space-between', alignItems: 'center', gap: spacing.sm },
  infoRow: { flexDirection: 'row', alignItems: 'center', gap: spacing.sm, minHeight: 28 },
  infoLabel: { width: 96 },
  infoValue: { flex: 1, textAlign: 'right' },
  stage: { flexDirection: 'row', gap: spacing.md },
  rail: { alignItems: 'center', width: 14 },
  dot: { width: 12, height: 12, borderRadius: 6, borderWidth: 2, marginTop: 5 },
  line: { width: 2, flex: 1, marginVertical: 2 },
  stageBody: { flex: 1, gap: 2, paddingBottom: spacing.md },
  deliverable: { flexDirection: 'row', alignItems: 'center', gap: spacing.md },
  activity: { gap: 2, paddingVertical: spacing.xs },
  mediaIcon: { width: 44, height: 44, borderRadius: 12, alignItems: 'center', justifyContent: 'center' },
});
