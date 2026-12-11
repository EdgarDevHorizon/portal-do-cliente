import Ionicons from '@expo/vector-icons/Ionicons';
import { router } from 'expo-router';
import { useState } from 'react';
import { Pressable, StyleSheet, Switch, TextInput, View } from 'react-native';

import { userMessage } from '@/api/errors';
import { useClients, useCreateClient, useCreateProject } from '@/api/queries';
import type { ServiceType } from '@/api/types';
import { useSessionStore } from '@/auth/session-store';
import { AppText } from '@/components/AppText';
import { Button } from '@/components/Button';
import { Card } from '@/components/Card';
import { Chip } from '@/components/Chip';
import { DateField } from '@/components/DateField';
import { KeyboardAwareScroll } from '@/components/KeyboardAwareScroll';
import { EmptyView, ErrorView, LoadingView } from '@/components/StateViews';
import { SERVICE_TYPE } from '@/domain/labels';
import { SERVICE_ICON, serviceGradient } from '@/domain/metrics';
import { suggestProjectCode, validateProjectDraft } from '@/domain/projects';
import { font, radius, spacing } from '@/theme/colors';
import { useAppTheme } from '@/theme/theme';

const SERVICES = Object.keys(SERVICE_TYPE) as ServiceType[];

/**
 * Novo projeto (só ADMIN): escolhe ou cadastra o cliente, nome, código, tipo de serviço e datas.
 * Depois de criar, abre o projeto para convidar as pessoas do cliente.
 */
export function NewProjectScreen() {
  const { colors, scheme } = useAppTheme();
  const isAdmin = useSessionStore((s) => s.user?.role === 'ADMIN');
  const clients = useClients(isAdmin);
  const createClient = useCreateClient();
  const createProject = useCreateProject();

  const [clientId, setClientId] = useState<string | null>(null);
  const [creatingClient, setCreatingClient] = useState(false);
  const [newClientName, setNewClientName] = useState('');
  const [newClientCnpj, setNewClientCnpj] = useState('');
  const [newClientEmail, setNewClientEmail] = useState('');
  const [name, setName] = useState('');
  const [code, setCode] = useState('');
  const [codeEdited, setCodeEdited] = useState(false);
  const [serviceType, setServiceType] = useState<ServiceType>('VIDEO');
  const [description, setDescription] = useState('');
  const [startDate, setStartDate] = useState('');
  const [dueDate, setDueDate] = useState('');
  const [applyTemplate, setApplyTemplate] = useState(true);
  const [error, setError] = useState<string | null>(null);
  // Cliente já criado numa tentativa anterior (se o projeto falhar, não cria o cliente de novo).
  const [createdClientId, setCreatedClientId] = useState<string | null>(null);

  if (!isAdmin) {
    return <EmptyView icon="lock-closed-outline" title="Só o admin cria projetos" />;
  }
  if (clients.isPending) {
    return <LoadingView label="Carregando clientes..." />;
  }
  if (clients.error) {
    return <ErrorView error={clients.error} onRetry={clients.refetch} />;
  }

  const hasClients = clients.data.length > 0;
  const isNewClient = creatingClient || !hasClients;
  const effectiveCode = codeEdited ? code : suggestProjectCode(name, new Date().getFullYear());
  const busy = createClient.isPending || createProject.isPending;
  const inputStyle = [styles.input, { borderColor: colors.border, backgroundColor: colors.surface, color: colors.text }];

  async function submit() {
    const problem = validateProjectDraft({
      clientId,
      newClientName,
      creatingClient: isNewClient,
      name,
      code: effectiveCode,
      startDate,
      dueDate,
    });
    setError(problem);
    if (problem) return;
    try {
      let targetClientId = isNewClient ? createdClientId : clientId;
      if (!targetClientId) {
        const created = await createClient.mutateAsync({
          name: newClientName.trim(),
          cnpj: newClientCnpj.trim() || null,
          billingEmail: newClientEmail.trim() || null,
        });
        targetClientId = created.id;
        setCreatedClientId(created.id);
      }
      const project = await createProject.mutateAsync({
        clientId: targetClientId,
        code: effectiveCode.trim(),
        name: name.trim(),
        description: description.trim() || null,
        serviceType,
        startDate: startDate || null,
        dueDate: dueDate || null,
        applyTemplate,
      });
      // Abre o projeto criado (no lugar do formulário), já com o convite à mão.
      router.replace({ pathname: '/projeto/[id]', params: { id: project.id } });
    } catch (e) {
      setError(userMessage(e));
    }
  }

  return (
    <KeyboardAwareScroll contentContainerStyle={styles.container}>
        <Card>
          <AppText variant="label">Cliente</AppText>
          {hasClients ? (
            <View style={styles.chips} accessibilityRole="radiogroup">
              {clients.data.map((c) => (
                <Chip
                  key={c.id}
                  label={c.name}
                  selected={!creatingClient && clientId === c.id}
                  onPress={() => {
                    setCreatingClient(false);
                    setClientId(c.id);
                  }}
                />
              ))}
              <Chip label="+ Cliente novo" selected={creatingClient} onPress={() => setCreatingClient(true)} />
            </View>
          ) : (
            <AppText variant="small" muted>
              Nenhum cliente cadastrado ainda. Cadastre o primeiro abaixo.
            </AppText>
          )}
          {isNewClient ? (
            <View style={styles.group}>
              <TextInput
                accessibilityLabel="Nome do cliente"
                placeholder="Nome do cliente (ex.: Padaria Sol)"
                placeholderTextColor={colors.textMuted}
                value={newClientName}
                onChangeText={(t) => {
                  setNewClientName(t);
                  setCreatedClientId(null);
                }}
                style={inputStyle}
              />
              <TextInput
                accessibilityLabel="CNPJ (opcional)"
                placeholder="CNPJ (opcional)"
                placeholderTextColor={colors.textMuted}
                keyboardType="number-pad"
                value={newClientCnpj}
                onChangeText={setNewClientCnpj}
                style={inputStyle}
              />
              <TextInput
                accessibilityLabel="E-mail de cobrança (opcional)"
                placeholder="E-mail de cobrança (opcional)"
                placeholderTextColor={colors.textMuted}
                keyboardType="email-address"
                autoCapitalize="none"
                value={newClientEmail}
                onChangeText={setNewClientEmail}
                style={inputStyle}
              />
            </View>
          ) : null}
        </Card>

        <Card>
          <AppText variant="label">Tipo de serviço</AppText>
          <View style={styles.services} accessibilityRole="radiogroup">
            {SERVICES.map((s) => {
              const selected = serviceType === s;
              return (
                <Pressable
                  key={s}
                  accessibilityRole="radio"
                  accessibilityState={{ selected }}
                  accessibilityLabel={SERVICE_TYPE[s]}
                  onPress={() => setServiceType(s)}
                  style={[
                    styles.service,
                    selected
                      ? { backgroundImage: serviceGradient(s, scheme), backgroundColor: colors.primary, borderColor: 'transparent' }
                      : { backgroundColor: colors.surfaceMuted, borderColor: colors.border },
                  ]}
                >
                  <Ionicons name={SERVICE_ICON[s]} size={20} color={selected ? '#FFFFFF' : colors.primary} />
                  <AppText variant="tiny" weight="600" color={selected ? '#FFFFFF' : colors.text} numberOfLines={1}>
                    {SERVICE_TYPE[s]}
                  </AppText>
                </Pressable>
              );
            })}
          </View>
        </Card>

        <Card>
          <AppText variant="label">Projeto</AppText>
          <TextInput
            accessibilityLabel="Nome do projeto"
            placeholder="Nome do projeto (ex.: Site institucional)"
            placeholderTextColor={colors.textMuted}
            value={name}
            onChangeText={setName}
            style={inputStyle}
          />
          <AppText variant="tiny" muted>
            Código (sugerido pelo nome; toque para editar)
          </AppText>
          <TextInput
            accessibilityLabel="Código do projeto"
            autoCapitalize="characters"
            value={effectiveCode}
            onChangeText={(t) => {
              setCodeEdited(true);
              setCode(t);
            }}
            style={inputStyle}
          />
          <TextInput
            accessibilityLabel="Descrição (opcional)"
            placeholder="Descrição (opcional)"
            placeholderTextColor={colors.textMuted}
            value={description}
            onChangeText={setDescription}
            multiline
            style={[inputStyle, styles.multiline]}
          />
          <View style={styles.dates}>
            <View style={styles.flex}>
              <AppText variant="tiny" muted>
                Início
              </AppText>
              <DateField label="Data de início" value={startDate || null} onChange={(iso) => setStartDate(iso ?? '')} placeholder="Opcional" clearable />
            </View>
            <View style={styles.flex}>
              <AppText variant="tiny" muted>
                Prazo final
              </AppText>
              <DateField
                label="Prazo final"
                value={dueDate || null}
                onChange={(iso) => setDueDate(iso ?? '')}
                placeholder="Opcional"
                minimumDate={startDate || undefined}
                clearable
              />
            </View>
          </View>
          <View style={styles.switchRow}>
            <View style={styles.flex}>
              <AppText variant="small" weight="600">
                Criar as etapas padrão
              </AppText>
              <AppText variant="tiny" muted>
                Etapas típicas de {SERVICE_TYPE[serviceType].toLowerCase()}; dá para ajustar depois.
              </AppText>
            </View>
            <Switch accessibilityLabel="Criar as etapas padrão" value={applyTemplate} onValueChange={setApplyTemplate} />
          </View>
        </Card>

        {error ? (
          <AppText color={colors.tones.danger.fg} accessibilityRole="alert">
            {error}
          </AppText>
        ) : null}
        <Button label="Criar projeto" icon="add-circle-outline" loading={busy} onPress={() => void submit()} />
        <AppText variant="tiny" muted style={styles.center}>
          Depois de criar, convide as pessoas do cliente na tela do projeto.
        </AppText>
    </KeyboardAwareScroll>
  );
}

const styles = StyleSheet.create({
  flex: { flex: 1 },
  container: { padding: spacing.lg, gap: spacing.md, paddingBottom: spacing.xxl },
  chips: { flexDirection: 'row', flexWrap: 'wrap', gap: spacing.sm },
  group: { gap: spacing.xs, marginTop: spacing.sm },
  services: { flexDirection: 'row', flexWrap: 'wrap', gap: spacing.sm },
  service: {
    width: '31%',
    flexGrow: 1,
    alignItems: 'center',
    gap: 4,
    paddingVertical: spacing.md,
    borderRadius: radius.md,
    borderWidth: 1,
  },
  input: { minHeight: 44, borderWidth: 1, borderRadius: radius.md, paddingHorizontal: spacing.md, fontSize: font.body },
  multiline: { minHeight: 64, paddingVertical: spacing.sm, textAlignVertical: 'top' },
  dates: { flexDirection: 'row', gap: spacing.md },
  switchRow: { flexDirection: 'row', alignItems: 'center', gap: spacing.md, marginTop: spacing.xs },
  center: { textAlign: 'center' },
});
