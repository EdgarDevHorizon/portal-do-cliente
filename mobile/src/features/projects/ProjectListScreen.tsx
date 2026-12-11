import { router, type Href } from 'expo-router';
import { useMemo, useState } from 'react';
import { FlatList, Pressable, RefreshControl, ScrollView, StyleSheet, View } from 'react-native';

import { useProjects } from '@/api/queries';
import { areaForRole, isStaffRole } from '@/auth/roles';
import { useSessionStore } from '@/auth/session-store';
import { AppText } from '@/components/AppText';
import { Button } from '@/components/Button';
import { GreetingCard } from '@/components/GreetingCard';
import { MockBanner } from '@/components/MockBanner';
import { SectionTitle } from '@/components/SectionTitle';
import { ShortcutButton } from '@/components/ShortcutButton';
import { EmptyView, ErrorView, LoadingView } from '@/components/StateViews';
import { SERVICE_ICON, serviceGradient } from '@/domain/metrics';
import { radius, spacing } from '@/theme/colors';
import { useAppTheme } from '@/theme/theme';

import { ProjectCard } from './ProjectCard';

const ALL = '__all__';
const ACTIVE = new Set(['PLANNING', 'IN_PROGRESS', 'IN_REVIEW', 'ON_HOLD']);

/**
 * Início: card "Olá" com números rápidos, atalhos redondos (estilo app de banco),
 * um botão por projeto e os cartões dos projetos em degradê.
 */
export function ProjectListScreen() {
  const { colors, scheme } = useAppTheme();
  const user = useSessionStore((s) => s.user);
  const { data, error, isPending, refetch, isRefetching } = useProjects();
  const [clientFilter, setClientFilter] = useState<string>(ALL);

  const role = user?.role;
  const isStaff = role ? isStaffRole(role) : false;
  const isAdmin = role === 'ADMIN';
  const area = role ? areaForRole(role) : 'cliente';

  const approverOf = useMemo(
    () => new Set(user?.projects.filter((p) => p.approver).map((p) => p.id) ?? []),
    [user],
  );

  // Filtro por cliente: útil para o admin, que vê os projetos de todos.
  const clients = useMemo(() => {
    const map = new Map<string, string>();
    data?.forEach((p) => map.set(p.clientId, p.clientName ?? 'Cliente'));
    return [...map.entries()];
  }, [data]);
  const projects = useMemo(
    () => (clientFilter === ALL ? data : data?.filter((p) => p.clientId === clientFilter)) ?? [],
    [data, clientFilter],
  );

  if (isPending) {
    return <LoadingView label="Carregando projetos..." />;
  }
  if (error) {
    return <ErrorView error={error} onRetry={refetch} />;
  }

  const firstName = user?.fullName.split(' ')[0] ?? '';
  const active = data.filter((p) => ACTIVE.has(p.status)).length;
  const inReview = data.filter((p) => p.status === 'IN_REVIEW').length;
  const toApprove = data.filter((p) => p.status === 'IN_REVIEW' && approverOf.has(p.id)).length;

  const go = (href: Href) => router.push(href);
  const shortcuts = [
    isAdmin && { key: 'projeto', icon: 'add' as const, label: 'Novo projeto', onPress: () => go('/projeto/novo') },
    isAdmin && { key: 'rend', icon: 'stats-chart' as const, label: 'Painel', onPress: () => go('/equipe/rendimentos') },
    {
      key: 'ia',
      icon: 'sparkles-outline' as const,
      label: 'Assistente',
      onPress: () => go(area === 'equipe' ? '/equipe/assistente' : '/cliente/assistente'),
    },
    { key: 'conta', icon: 'person-circle-outline' as const, label: 'Conta', onPress: () => go(area === 'equipe' ? '/equipe/conta' : '/cliente/conta') },
  ].filter((s): s is Exclude<typeof s, false> => !!s);

  return (
    <View style={styles.flex}>
      <MockBanner />
      <FlatList
        data={projects}
        keyExtractor={(p) => p.id}
        contentContainerStyle={styles.list}
        refreshControl={<RefreshControl refreshing={isRefetching} onRefresh={() => void refetch()} tintColor={colors.primary} />}
        ListHeaderComponent={
          <View style={styles.header}>
            <GreetingCard
              name={firstName}
              subtitle={
                user?.canSeeAllProjects
                  ? `Você vê todos os projetos (${data.length}).`
                  : isStaff
                    ? 'Projetos em que você participa da equipe.'
                    : `Projetos de ${user?.client?.name ?? 'sua empresa'} dos quais você participa.`
              }
            >
              <View style={styles.stats}>
                <Stat value={active} label={active === 1 ? 'ativo' : 'ativos'} />
                <Stat value={inReview} label="em revisão" />
                {toApprove > 0 ? <Stat value={toApprove} label="para você aprovar" highlight /> : null}
              </View>
            </GreetingCard>

            <ScrollView horizontal showsHorizontalScrollIndicator={false} contentContainerStyle={styles.shortcuts}>
              {shortcuts.map((s) => (
                <ShortcutButton key={s.key} icon={s.icon} label={s.label} onPress={s.onPress} />
              ))}
            </ScrollView>

            {data.length > 0 ? (
              <>
                <SectionTitle title={isStaff ? 'Projetos' : 'Seus projetos'} aside={`${data.length} no total`} />
                <ScrollView horizontal showsHorizontalScrollIndicator={false} contentContainerStyle={styles.shortcuts}>
                  {data.map((p) => (
                    <ShortcutButton
                      key={p.id}
                      icon={SERVICE_ICON[p.serviceType]}
                      label={p.name}
                      gradient={serviceGradient(p.serviceType, scheme)}
                      accessibilityHint="Abre o detalhe do projeto"
                      onPress={() => router.push({ pathname: '/projeto/[id]', params: { id: p.id } })}
                    />
                  ))}
                </ScrollView>
              </>
            ) : null}

            {isStaff && clients.length > 1 ? (
              <ScrollView horizontal showsHorizontalScrollIndicator={false} contentContainerStyle={styles.chips}>
                {[[ALL, 'Todos'] as const, ...clients].map(([id, name]) => {
                  const selected = clientFilter === id;
                  return (
                    <Pressable
                      key={id}
                      accessibilityRole="button"
                      accessibilityState={{ selected }}
                      accessibilityLabel={`Filtrar: ${name}`}
                      onPress={() => setClientFilter(id)}
                      style={[
                        styles.chip,
                        selected
                          ? { backgroundImage: colors.gradients.button, backgroundColor: colors.primary, borderColor: colors.tones.brand.fg }
                          : { backgroundColor: colors.surface, borderColor: colors.border },
                      ]}
                    >
                      <AppText variant="small" weight="600" color={selected ? '#FFFFFF' : colors.text}>
                        {name}
                      </AppText>
                    </Pressable>
                  );
                })}
              </ScrollView>
            ) : null}

            {data.length > 0 ? <SectionTitle title="Acompanhamento" /> : null}
          </View>
        }
        ListEmptyComponent={
          isAdmin ? (
            <View style={styles.emptyAdmin}>
              <EmptyView
                icon="rocket-outline"
                title="Comece pelo primeiro projeto"
                description="Cadastre o cliente e o projeto; depois convide quem vai acompanhar e aprovar."
              />
              <Button label="Criar projeto" icon="add-circle-outline" onPress={() => go('/projeto/novo')} />
            </View>
          ) : (
            <EmptyView
              icon="albums-outline"
              title="Nenhum projeto por aqui"
              description="Quando a equipe QWERTY incluir você num projeto, ele aparece nesta lista."
            />
          )
        }
        renderItem={({ item }) => <ProjectCard project={item} showClient={isStaff} isApprover={approverOf.has(item.id)} />}
      />
    </View>
  );
}

/** Número em destaque dentro do card "Olá". */
function Stat({ value, label, highlight }: { value: number; label: string; highlight?: boolean }) {
  return (
    <View style={[styles.stat, highlight && styles.statHighlight]}>
      <AppText variant="heading" weight="700" color={highlight ? '#11131A' : '#FFFFFF'}>
        {value}
      </AppText>
      <AppText variant="tiny" weight="600" color={highlight ? '#11131A' : 'rgba(255, 255, 255, 0.85)'}>
        {label}
      </AppText>
    </View>
  );
}

const styles = StyleSheet.create({
  flex: { flex: 1 },
  list: { padding: spacing.lg, gap: spacing.md, flexGrow: 1 },
  header: { gap: spacing.md, marginBottom: spacing.xs },
  stats: { flexDirection: 'row', flexWrap: 'wrap', gap: spacing.sm, marginTop: spacing.sm },
  stat: {
    backgroundColor: 'rgba(255, 255, 255, 0.16)',
    borderRadius: radius.md,
    paddingHorizontal: spacing.md,
    paddingVertical: spacing.xs,
    minWidth: 72,
  },
  statHighlight: { backgroundColor: '#FFFFFF' },
  shortcuts: { gap: spacing.xs, paddingVertical: spacing.xs },
  chips: { gap: spacing.sm },
  emptyAdmin: { gap: spacing.md },
  chip: { borderWidth: 1, borderRadius: radius.pill, paddingHorizontal: spacing.md, paddingVertical: spacing.xs + 2 },
});
