import Ionicons from '@expo/vector-icons/Ionicons';
import type { ComponentProps } from 'react';
import { RefreshControl, ScrollView, StyleSheet, View } from 'react-native';

import { useAdminMetrics } from '@/api/queries';
import type { AdminMetrics } from '@/api/types';
import { useSessionStore } from '@/auth/session-store';
import { AppText } from '@/components/AppText';
import { Card } from '@/components/Card';
import { MockBanner } from '@/components/MockBanner';
import { SectionTitle } from '@/components/SectionTitle';
import { EmptyView, ErrorView, LoadingView } from '@/components/StateViews';
import { formatDate } from '@/domain/format';
import { PROJECT_STATUS } from '@/domain/labels';
import { compactCurrency, ratingLabel, share } from '@/domain/metrics';
import { radius, spacing } from '@/theme/colors';
import { useAppTheme } from '@/theme/theme';

type IconName = ComponentProps<typeof Ionicons>['name'];

/**
 * Painel do admin: clientes, projetos, orçamentos, aprovações e a avaliação do app.
 * A cobrança é acertada fora do app. Só ADMIN (o backend responde 404 aos demais).
 */
export function MetricsScreen() {
  const role = useSessionStore((s) => s.user?.role);
  const isAdmin = role === 'ADMIN';
  const { data, error, isPending, refetch, isRefetching } = useAdminMetrics(isAdmin);
  const { colors } = useAppTheme();

  if (!isAdmin) {
    return <EmptyView icon="lock-closed-outline" title="Área do administrador" description="Só o admin da QWERTY vê o painel." />;
  }
  if (isPending) {
    return <LoadingView label="Carregando o painel..." />;
  }
  if (error) {
    return <ErrorView error={error} onRetry={refetch} />;
  }

  return (
    <View style={styles.flex}>
      <MockBanner />
      <ScrollView
        contentContainerStyle={styles.container}
        refreshControl={<RefreshControl refreshing={isRefetching} onRefresh={() => void refetch()} tintColor={colors.primary} />}
      >
        <OverviewHero m={data} />

        <View style={styles.grid}>
          <StatTile icon="business-outline" value={String(data.clients.active)} label="Clientes ativos" hint={`${data.clients.users} usuários de clientes`} />
          <StatTile icon="albums-outline" value={String(data.projects.active)} label="Projetos ativos" hint={`${data.projects.total} no total`} />
          <StatTile icon="people-outline" value={String(data.clients.staff)} label="Equipe" hint="admin e equipe ativos" />
          <StatTile
            icon="star"
            value={ratingLabel(data.rating.average)}
            label="Avaliação do app"
            hint={`${data.rating.count} ${data.rating.count === 1 ? 'avaliação' : 'avaliações'}`}
            tone="warning"
          />
        </View>

        <SectionTitle title="Projetos por status" />
        <ProjectsCard m={data} />

        <SectionTitle title="Orçamentos e aprovações" />
        <View style={styles.grid}>
          <StatTile icon="wallet-outline" value={compactCurrency(data.budgets.approvedCents)} label="Orçado aprovado" hint={`${data.budgets.approvedProjects} de ${data.budgets.projectsWithBudget} projetos`} />
          <StatTile icon="hourglass-outline" value={String(data.reviews.awaitingClient)} label="Aguardando cliente" hint="versões em revisão" tone="brand" />
          <StatTile icon="checkmark-done-outline" value={String(data.reviews.approvedLast30Days)} label="Aprovações (30 dias)" hint={`${data.reviews.approvedTotal} no total`} tone="success" />
          <StatTile icon="create-outline" value={String(data.reviews.changesRequestedLast30Days)} label="Ajustes pedidos (30 dias)" hint="decisões com ajuste" tone="warning" />
        </View>

        <SectionTitle title="Avaliação do app" />
        <RatingCard m={data} />

        <AppText variant="tiny" muted style={styles.footer}>
          Atualizado em {formatDate(data.generatedAt)}. Puxe para baixo para atualizar.
        </AppText>
      </ScrollView>
    </View>
  );
}

/** Destaque no formato do card "Olá": projetos ativos e o que espera o cliente. */
function OverviewHero({ m }: { m: AdminMetrics }) {
  const { colors } = useAppTheme();
  return (
    <View style={[styles.hero, { backgroundImage: colors.gradients.hero, backgroundColor: colors.chrome }]}>
      <AppText variant="tiny" weight="600" color="rgba(255, 255, 255, 0.75)" style={styles.kicker}>
        PROJETOS ATIVOS
      </AppText>
      <AppText style={styles.heroValue} weight="700" color="#FFFFFF">
        {String(m.projects.active)}
      </AppText>
      <View style={styles.heroRow}>
        <View style={styles.trend}>
          <Ionicons name="hourglass-outline" size={14} color="#FFFFFF" />
          <AppText variant="tiny" weight="700" color="#FFFFFF">
            {m.reviews.awaitingClient} {m.reviews.awaitingClient === 1 ? 'versão aguardando o cliente' : 'versões aguardando o cliente'}
          </AppText>
        </View>
      </View>

      <View style={styles.heroFooter}>
        <HeroFigure label="Projetos no total" value={String(m.projects.total)} />
        <HeroFigure label="Concluídos" value={String(m.projects.byStatus.COMPLETED)} />
      </View>
    </View>
  );
}

function HeroFigure({ label, value }: { label: string; value: string }) {
  return (
    <View style={styles.heroFigure}>
      <AppText variant="tiny" color="rgba(255, 255, 255, 0.75)">
        {label}
      </AppText>
      <AppText weight="700" color="#FFFFFF" numberOfLines={1}>
        {value}
      </AppText>
    </View>
  );
}

function StatTile({
  icon,
  value,
  label,
  hint,
  tone = 'brand',
}: {
  icon: IconName;
  value: string;
  label: string;
  hint?: string;
  tone?: 'brand' | 'success' | 'warning' | 'danger' | 'info';
}) {
  const { colors } = useAppTheme();
  const t = colors.tones[tone];
  return (
    <Card style={styles.tile}>
      <View style={[styles.tileIcon, { backgroundColor: t.bg }]}>
        <Ionicons name={icon} size={18} color={t.fg} />
      </View>
      <AppText variant="title" numberOfLines={1} adjustsFontSizeToFit>
        {value}
      </AppText>
      <AppText variant="small" weight="600">
        {label}
      </AppText>
      {hint ? (
        <AppText variant="tiny" muted>
          {hint}
        </AppText>
      ) : null}
    </Card>
  );
}

function ProjectsCard({ m }: { m: AdminMetrics }) {
  const { colors } = useAppTheme();
  const entries = (Object.keys(PROJECT_STATUS) as (keyof typeof PROJECT_STATUS)[]).filter((s) => m.projects.byStatus[s] > 0);
  if (entries.length === 0) {
    return (
      <Card>
        <AppText muted>Nenhum projeto cadastrado.</AppText>
      </Card>
    );
  }
  return (
    <Card>
      {entries.map((s) => {
        const tone = colors.tones[PROJECT_STATUS[s].tone];
        const n = m.projects.byStatus[s];
        return (
          <View key={s} style={styles.legendRow}>
            <AppText style={styles.statusName}>{PROJECT_STATUS[s].label}</AppText>
            <View style={[styles.thinTrack, styles.flex, { backgroundColor: colors.surfaceMuted }]}>
              <View style={[styles.thinFill, { width: `${Math.round(share(n, m.projects.total) * 100)}%`, backgroundColor: tone.fg }]} />
            </View>
            <AppText weight="700" style={styles.count}>
              {n}
            </AppText>
          </View>
        );
      })}
    </Card>
  );
}

function RatingCard({ m }: { m: AdminMetrics }) {
  const { colors } = useAppTheme();
  const star = colors.tones.warning.fg;
  const avg = m.rating.average ?? 0;
  return (
    <Card>
      <View style={styles.ratingTop}>
        <View style={styles.ratingScore}>
          <AppText style={styles.heroValue} weight="700">
            {ratingLabel(m.rating.average)}
          </AppText>
          <View style={styles.stars} accessible accessibilityLabel={`Média ${ratingLabel(m.rating.average)} de 5`}>
            {[1, 2, 3, 4, 5].map((n) => (
              <Ionicons key={n} name={avg >= n - 0.25 ? 'star' : avg >= n - 0.75 ? 'star-half' : 'star-outline'} size={16} color={star} />
            ))}
          </View>
          <AppText variant="tiny" muted>
            {m.rating.count} {m.rating.count === 1 ? 'avaliação' : 'avaliações'}
          </AppText>
        </View>
        <View style={styles.flex}>
          {(['5', '4', '3', '2', '1'] as const).map((k) => (
            <View key={k} style={styles.legendRow}>
              <AppText variant="tiny" weight="600" style={styles.starLabel}>
                {k}
              </AppText>
              <View style={[styles.thinTrack, styles.flex, { backgroundColor: colors.surfaceMuted }]}>
                <View style={[styles.thinFill, { width: `${Math.round(share(m.rating.distribution[k], m.rating.count) * 100)}%`, backgroundColor: star }]} />
              </View>
            </View>
          ))}
        </View>
      </View>
      {m.rating.recent.map((r) => (
        <View key={`${r.userName}-${r.updatedAt}`} style={[styles.comment, { borderColor: colors.border }]}>
          <View style={styles.legendRow}>
            <AppText variant="small" weight="600" style={styles.flex} numberOfLines={1}>
              {r.userName}
              {r.clientName ? <AppText variant="small" muted>{` · ${r.clientName}`}</AppText> : null}
            </AppText>
            <View style={styles.stars}>
              {[1, 2, 3, 4, 5].map((n) => (
                <Ionicons key={n} name={r.score >= n ? 'star' : 'star-outline'} size={12} color={star} />
              ))}
            </View>
          </View>
          <AppText variant="small">“{r.comment}”</AppText>
        </View>
      ))}
      {m.rating.count === 0 ? (
        <AppText variant="small" muted>
          Ainda sem avaliações. Clientes e equipe avaliam o app na aba Conta.
        </AppText>
      ) : null}
    </Card>
  );
}

const styles = StyleSheet.create({
  flex: { flex: 1 },
  container: { padding: spacing.lg, gap: spacing.md, paddingBottom: spacing.xxl },
  hero: {
    borderRadius: radius.lg,
    padding: spacing.lg,
    gap: spacing.xs,
    overflow: 'hidden',
    borderWidth: 1,
    borderColor: 'rgba(255, 255, 255, 0.18)',
  },
  kicker: { letterSpacing: 2 },
  heroValue: { fontSize: 32, lineHeight: 40 },
  heroRow: { flexDirection: 'row', alignItems: 'center', justifyContent: 'space-between', gap: spacing.sm },
  trend: {
    flexDirection: 'row',
    alignItems: 'center',
    gap: 4,
    backgroundColor: 'rgba(255, 255, 255, 0.18)',
    borderRadius: radius.pill,
    paddingHorizontal: spacing.sm,
    paddingVertical: 3,
  },
  chart: { flexDirection: 'row', alignItems: 'flex-end', gap: spacing.sm, height: 150, marginTop: spacing.md },
  barCol: { flex: 1, alignItems: 'center', gap: 4, height: '100%' },
  barTrack: { flex: 1, width: '70%', justifyContent: 'flex-end' },
  bar: { width: '100%', borderRadius: 6 },
  heroFooter: {
    flexDirection: 'row',
    gap: spacing.md,
    marginTop: spacing.md,
    paddingTop: spacing.md,
    borderTopWidth: 1,
    borderTopColor: 'rgba(255, 255, 255, 0.2)',
  },
  heroFigure: { flex: 1, gap: 2 },
  grid: { flexDirection: 'row', flexWrap: 'wrap', gap: spacing.md },
  tile: { flexBasis: '47%', flexGrow: 1, gap: 4 },
  tileIcon: { width: 34, height: 34, borderRadius: 17, alignItems: 'center', justifyContent: 'center', marginBottom: 4 },
  stack: { flexDirection: 'row', height: 12, borderRadius: 6, overflow: 'hidden' },
  legendRow: { flexDirection: 'row', alignItems: 'center', gap: spacing.sm },
  dot: { width: 10, height: 10, borderRadius: 5 },
  topRow: { flexDirection: 'row', alignItems: 'center', gap: spacing.md },
  rank: { width: 26, height: 26, borderRadius: 13, alignItems: 'center', justifyContent: 'center' },
  thinTrack: { height: 6, borderRadius: 3, overflow: 'hidden', marginTop: 4 },
  thinFill: { height: 6, borderRadius: 3 },
  statusName: { width: 110 },
  count: { width: 28, textAlign: 'right' },
  ratingTop: { flexDirection: 'row', gap: spacing.lg, alignItems: 'center' },
  ratingScore: { alignItems: 'center', gap: 2 },
  stars: { flexDirection: 'row', gap: 2 },
  starLabel: { width: 10 },
  comment: { borderTopWidth: StyleSheet.hairlineWidth, paddingTop: spacing.sm, gap: 2 },
  footer: { textAlign: 'center', marginTop: spacing.sm },
});
