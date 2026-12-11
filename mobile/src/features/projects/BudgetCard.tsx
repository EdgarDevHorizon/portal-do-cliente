import { useState } from 'react';
import { StyleSheet, TextInput, View } from 'react-native';

import { userMessage } from '@/api/errors';
import { useBudget, useSaveBudget } from '@/api/queries';
import type { BudgetStatus, ProjectBudget, UserRole } from '@/api/types';
import { AppText } from '@/components/AppText';
import { DateField } from '@/components/DateField';
import { todayIsoLocal } from '@/domain/dates';
import { Badge } from '@/components/Badge';
import { Button } from '@/components/Button';
import { Card } from '@/components/Card';
import { Chip } from '@/components/Chip';
import {
  BUDGET_KIND_LABEL,
  BUDGET_STATUS_LABEL,
  budgetSaveLabel,
  canSeeBudget,
  centsToInput,
  validateBudgetDraft,
} from '@/domain/budget';
import { formatCurrency, formatDate } from '@/domain/format';
import { parseAmountToCents, parseDateInput } from '@/domain/parse';
import { font, radius, spacing } from '@/theme/colors';
import { useAppTheme } from '@/theme/theme';

/**
 * Card "Orçamento" do detalhe do projeto. Só aparece para o admin e para o cliente
 * (a equipe nunca vê valores; o backend responde 404 para ela).
 * O admin cria e edita; editar um orçamento aprovado grava um aditivo, e o histórico fica visível.
 */
export function BudgetCard({ projectId, role }: { projectId: string; role: UserRole | undefined }) {
  const visible = canSeeBudget(role);
  const budget = useBudget(projectId, visible);
  const [editing, setEditing] = useState(false);
  const [showHistory, setShowHistory] = useState(false);
  const admin = role === 'ADMIN';

  if (!visible) return null;

  return (
    <View style={styles.section}>
      <AppText variant="heading">Orçamento</AppText>
      {budget.isPending ? (
        <AppText muted>Carregando orçamento...</AppText>
      ) : budget.error ? (
        <AppText muted>Orçamento indisponível: {userMessage(budget.error)}</AppText>
      ) : (
        <Card>
          {budget.data ? (
            <BudgetSummary budget={budget.data} />
          ) : (
            <AppText muted>{admin ? 'Este projeto ainda não tem orçamento.' : 'O orçamento ainda não foi registrado.'}</AppText>
          )}

          {editing ? (
            <BudgetEditor projectId={projectId} current={budget.data} onDone={() => setEditing(false)} />
          ) : admin ? (
            <Button
              label={!budget.data ? 'Criar orçamento' : budget.data.status === 'APROVADO' ? 'Registrar aditivo' : 'Editar orçamento'}
              icon={!budget.data ? 'add-outline' : 'create-outline'}
              variant="secondary"
              compact
              onPress={() => setEditing(true)}
            />
          ) : null}

          {budget.data && budget.data.revisions.length > 1 ? (
            <>
              <Button
                label={showHistory ? 'Ocultar histórico' : `Ver histórico (${budget.data.revisions.length} revisões)`}
                variant="ghost"
                compact
                icon="time-outline"
                onPress={() => setShowHistory((v) => !v)}
              />
              {showHistory ? <BudgetHistory budget={budget.data} /> : null}
            </>
          ) : null}
        </Card>
      )}
    </View>
  );
}

function BudgetSummary({ budget }: { budget: ProjectBudget }) {
  const approved = budget.status === 'APROVADO';
  return (
    <View style={styles.summary}>
      <View style={styles.row}>
        <AppText variant="small" muted>
          {approved ? `Aprovado em ${formatDate(budget.approvedOn)}` : 'Aguardando aprovação'}
          {budget.revision > 1 ? ` · revisão ${budget.revision}` : ''}
        </AppText>
        <Badge status={BUDGET_STATUS_LABEL[budget.status]} />
      </View>
      <AppText variant="small" muted>
        {budget.description}
      </AppText>
      <AmountRow label={approved ? 'Valor aprovado' : 'Valor proposto'} cents={budget.amountCents} strong />
    </View>
  );
}

function AmountRow({ label, cents, strong, color }: { label: string; cents: number; strong?: boolean; color?: string }) {
  const value = formatCurrency(cents);
  return (
    <View style={styles.row} accessible accessibilityLabel={`${label}: ${value}`}>
      <AppText variant="small" muted>
        {label}
      </AppText>
      <AppText variant="small" weight={strong ? '700' : '600'} color={color}>
        {value}
      </AppText>
    </View>
  );
}

function BudgetHistory({ budget }: { budget: ProjectBudget }) {
  return (
    <View style={styles.history} accessibilityLabel="Histórico do orçamento">
      {budget.revisions.map((r) => (
        <View key={r.id} style={styles.historyItem} accessible accessibilityLabel={`Revisão ${r.revision}, ${BUDGET_KIND_LABEL[r.kind]}, ${formatCurrency(r.amountCents)}`}>
          <View style={styles.row}>
            <AppText variant="small" weight="600">
              {r.revision}. {BUDGET_KIND_LABEL[r.kind]}
            </AppText>
            <AppText variant="small" weight="600">
              {formatCurrency(r.amountCents)}
            </AppText>
          </View>
          <AppText variant="tiny" muted>
            {formatDate(r.createdAt)} · {BUDGET_STATUS_LABEL[r.status].label}
            {r.note ? ` · ${r.note}` : ''}
          </AppText>
        </View>
      ))}
    </View>
  );
}

function BudgetEditor({ projectId, current, onDone }: { projectId: string; current: ProjectBudget | null; onDone: () => void }) {
  const { colors } = useAppTheme();
  const save = useSaveBudget(projectId);
  const [amount, setAmount] = useState(current ? centsToInput(current.amountCents) : '');
  const [description, setDescription] = useState(current?.description ?? '');
  const [status, setStatus] = useState<BudgetStatus>(current?.status ?? 'PROPOSTO');
  const [approvedOn, setApprovedOn] = useState('');
  const [note, setNote] = useState('');
  const [error, setError] = useState<string | null>(null);
  const amendment = current?.status === 'APROVADO';
  const inputStyle = [styles.input, { borderColor: colors.border, backgroundColor: colors.surface, color: colors.text }];

  async function submit() {
    const problem = validateBudgetDraft({ amount, description, status, approvedOn }, current);
    setError(problem);
    if (problem) return;
    try {
      await save.mutateAsync({
        amountCents: parseAmountToCents(amount) ?? 0,
        description: description.trim(),
        status,
        approvedOn: status === 'APROVADO' && approvedOn.trim() ? parseDateInput(approvedOn) : null,
        note: note.trim() || null,
        expectedRevision: current?.revision ?? 0,
      });
      onDone();
    } catch (e) {
      setError(userMessage(e));
    }
  }

  return (
    <View style={styles.editor}>
      {amendment ? (
        <AppText variant="small" muted>
          O orçamento já foi aprovado: a mudança vira um aditivo e a revisão anterior continua no histórico.
        </AppText>
      ) : (
        <>
          <AppText variant="label">Situação</AppText>
          <View style={styles.chips} accessibilityRole="radiogroup">
            <Chip label="Proposto" selected={status === 'PROPOSTO'} onPress={() => setStatus('PROPOSTO')} />
            <Chip label="Aprovado" selected={status === 'APROVADO'} onPress={() => setStatus('APROVADO')} />
          </View>
        </>
      )}
      <AppText variant="label">{amendment ? 'Novo valor total (R$)' : 'Valor total (R$)'}</AppText>
      <TextInput
        accessibilityLabel="Valor do orçamento em reais"
        value={amount}
        onChangeText={setAmount}
        keyboardType="decimal-pad"
        placeholder="12.000,00"
        placeholderTextColor={colors.textMuted}
        style={inputStyle}
      />
      <AppText variant="label">Escopo</AppText>
      <TextInput
        accessibilityLabel="Escopo do orçamento"
        value={description}
        onChangeText={setDescription}
        maxLength={4000}
        multiline
        placeholder="Ex.: Filme de 60 s e corte de 15 s"
        placeholderTextColor={colors.textMuted}
        style={[inputStyle, styles.multiline]}
      />
      {status === 'APROVADO' ? (
        <>
          <AppText variant="label">{amendment ? 'Data do aditivo (opcional)' : 'Data de aprovação (opcional)'}</AppText>
          <DateField
            label="Data de aprovação"
            value={approvedOn || null}
            onChange={(iso) => setApprovedOn(iso ?? '')}
            placeholder="Hoje"
            maximumDate={todayIsoLocal()}
            clearable
          />
        </>
      ) : null}
      <AppText variant="label">{amendment ? 'Motivo do aditivo' : 'Observação (opcional)'}</AppText>
      <TextInput
        accessibilityLabel="Motivo da alteração"
        value={note}
        onChangeText={setNote}
        maxLength={1000}
        placeholder={amendment ? 'Ex.: versão vertical para Reels' : ''}
        placeholderTextColor={colors.textMuted}
        style={inputStyle}
      />
      {error ? (
        <AppText color={colors.tones.danger.fg} accessibilityRole="alert">
          {error}
        </AppText>
      ) : null}
      <Button label={budgetSaveLabel(current, status)} icon="checkmark-outline" loading={save.isPending} onPress={() => void submit()} />
      <Button label="Cancelar" variant="ghost" disabled={save.isPending} onPress={onDone} />
    </View>
  );
}

const styles = StyleSheet.create({
  section: { gap: spacing.sm },
  summary: { gap: spacing.xs, marginBottom: spacing.sm },
  row: { flexDirection: 'row', justifyContent: 'space-between', alignItems: 'center', gap: spacing.sm },
  history: { gap: spacing.sm, marginTop: spacing.xs },
  historyItem: { gap: 2 },
  editor: { gap: spacing.xs, marginTop: spacing.sm },
  chips: { flexDirection: 'row', flexWrap: 'wrap', gap: spacing.sm, marginBottom: spacing.sm },
  input: { minHeight: 44, borderWidth: 1, borderRadius: radius.md, paddingHorizontal: spacing.md, fontSize: font.body, marginBottom: spacing.sm },
  multiline: { minHeight: 72, paddingTop: spacing.sm, textAlignVertical: 'top' },
});
