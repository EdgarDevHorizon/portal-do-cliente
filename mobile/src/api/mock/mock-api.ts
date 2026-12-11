import { ApiError } from '../errors';
import type { TokenProvider } from '../http';
import type { PortalApi } from '../portal-api';
import { isChangeRequest, isOpenStatus, validateAnchor } from '@/domain/comments';

import type {
  AdminMetrics,
  AiChatMessage,
  ApprovalRecord,
  BudgetRevision,
  BudgetRevisionKind,
  Deliverable,
  Me,
  ProjectBudget,
  ReviewComment,
  Version,
} from '../types';
import {
  MOCK_PASSWORD,
  mockActivity,
  mockBudgetRevisions,
  mockClients,
  mockComments,
  mockDeliverables,
  mockMembers,
  mockPlayback,
  mockProjects,
  mockRatings,
  mockStages,
  mockUsers,
  mockVersions,
} from './data';

const MOCK_TOKEN_PREFIX = 'mock.';

function delay(ms = 250): Promise<void> {
  return new Promise((resolve) => setTimeout(resolve, ms));
}

function notFound(): ApiError {
  return new ApiError(404, 'not_found', 'Recurso não encontrado');
}

function forbidden(code = 'forbidden', message = 'Seu perfil não permite esta ação'): ApiError {
  return new ApiError(403, code, message);
}

function clone<T>(value: T): T {
  return JSON.parse(JSON.stringify(value)) as T;
}

/**
 * Backend em memória para navegar pelo app sem servidor.
 * Reproduz as regras principais (visibilidade por projeto, aprovador designado, ajustes abertos)
 * para que o comportamento das telas seja o mesmo do modo real.
 */
export function createMockApi(getToken: TokenProvider, latencyMs = 250): PortalApi {
  const comments: ReviewComment[] = clone(mockComments);
  const versions: Version[] = clone(mockVersions);
  const deliverables = clone(mockDeliverables);
  const decisions = new Map<string, ApprovalRecord>();
  const budgets: Record<string, BudgetRevision[]> = clone(mockBudgetRevisions);
  const chats = new Map<string, AiChatMessage[]>();
  const aiCalls = new Map<string, number>();
  const ratings = new Map(mockRatings.map((r) => [r.userId, { ...r }]));
  // Cadastro feito no modo demonstração: convites pendentes e senhas de quem aceitou.
  const pendingInvites = new Map<string, { clientId: string; email: string; projectId: string | null; approver: boolean }>();
  const passwords = new Map<string, string>();
  let sequence = 100;

  function currentUser(): Me {
    const token = getToken();
    const userId = token?.startsWith(MOCK_TOKEN_PREFIX) ? token.slice(MOCK_TOKEN_PREFIX.length) : null;
    const user = mockUsers.find((u) => u.me.id === userId);
    if (!user) {
      throw new ApiError(401, 'unauthenticated', 'Sessão inválida');
    }
    return user.me;
  }

  function canSeeProject(me: Me, projectId: string): boolean {
    return me.canSeeAllProjects || me.projects.some((p) => p.id === projectId);
  }

  function requireProject(projectId: string) {
    const me = currentUser();
    const project = mockProjects.find((p) => p.id === projectId);
    // 404 também para projeto de outro cliente, como no backend (evita enumeração).
    if (!project || !canSeeProject(me, projectId)) {
      throw notFound();
    }
    return { me, project };
  }

  const isStaff = (me: Me) => me.role !== 'CLIENT';

  /** Ajustes em aberto: só pedidos de ajuste visíveis ao cliente (nota interna não conta). */
  function openCount(versionId: string): number {
    return comments.filter(
      (c) => c.versionId === versionId && c.visibility === 'CLIENT' && isChangeRequest(c) && isOpenStatus(c.status),
    ).length;
  }

  function isCurrent(version: Version): boolean {
    const d = (deliverables[version.projectId] ?? []).find((x) => x.id === version.deliverableId);
    return d?.currentVersionId === version.id;
  }

  /** Como no backend: o cliente recebe 404 em rascunho. */
  function requireVersion(versionId: string) {
    const version = versions.find((v) => v.id === versionId);
    if (!version) {
      throw notFound();
    }
    const { me } = requireProject(version.projectId);
    if (!isStaff(me) && version.reviewStatus === 'DRAFT') {
      throw notFound();
    }
    return { me, version };
  }

  /** Cliente nunca recebe nota interna, nem dados de rascunho. */
  function visibleComments(me: Me, versionId: string): ReviewComment[] {
    return comments.filter((c) => c.versionId === versionId && (isStaff(me) || c.visibility === 'CLIENT'));
  }

  function requireAdmin(): Me {
    const me = currentUser();
    if (me.role === 'STAFF') {
      throw notFound();
    }
    if (me.role !== 'ADMIN') {
      throw forbidden();
    }
    return me;
  }

  /** Como no backend: STAFF nunca vê orçamento (404); admin e cliente do projeto veem. */
  function requireBudgetProject(projectId: string) {
    const me = currentUser();
    if (me.role === 'STAFF') {
      throw notFound();
    }
    return requireProject(projectId);
  }

  /** Orçamento vigente e histórico, como no backend (a cobrança é acertada fora do app). */
  function budgetView(projectId: string): ProjectBudget | null {
    const history = budgets[projectId] ?? [];
    const current = history[0];
    if (!current) return null;
    const amount = current.amountCents;
    return clone({
      projectId, revision: current.revision, status: current.status, kind: current.kind, amountCents: amount,
      approvedAmountCents: current.status === 'APROVADO' ? amount : null, currency: 'BRL',
      description: current.description, approvedOn: current.approvedOn, updatedAt: current.createdAt, revisions: history,
    });
  }

  /** Limite de uso da IA por usuário, como no backend (aqui, 30 chamadas por sessão do mock). */
  function countAiCall(me: Me) {
    const calls = (aiCalls.get(me.id) ?? 0) + 1;
    aiCalls.set(me.id, calls);
    if (calls > 30) {
      throw new ApiError(429, 'rate_limited', 'Muitas perguntas');
    }
  }

  function deliverableFor(me: Me, d: Deliverable): Deliverable {
    return isStaff(me) ? d : { ...d, latestVersionId: null, latestVersionNumber: null, latestVersionStatus: null };
  }

  /** Mesmos números do GET /admin/metrics, calculados sobre os dados em memória. */
  function computeMetrics(): AdminMetrics {
    const byStatus = { PLANNING: 0, IN_PROGRESS: 0, IN_REVIEW: 0, ON_HOLD: 0, COMPLETED: 0, CANCELED: 0 };
    mockProjects.forEach((p) => {
      byStatus[p.status] += 1;
    });

    const now = new Date();
    const latest = Object.values(budgets).map((h) => h[0]).filter((r): r is BudgetRevision => !!r);
    const approved = latest.filter((r) => r.status === 'APROVADO');
    const allRatings = [...ratings.values()];
    const distribution = { '1': 0, '2': 0, '3': 0, '4': 0, '5': 0 };
    allRatings.forEach((r) => {
      distribution[String(r.score) as keyof typeof distribution] += 1;
    });
    const average = allRatings.length
      ? Math.round((allRatings.reduce((a, r) => a + r.score, 0) * 10) / allRatings.length) / 10
      : null;
    const decided = [...decisions.values()];

    return {
      generatedAt: now.toISOString(),
      clients: {
        total: mockClients.length,
        active: mockClients.length,
        users: mockUsers.filter((u) => u.me.role === 'CLIENT').length,
        staff: mockUsers.filter((u) => u.me.role !== 'CLIENT').length,
      },
      projects: {
        total: mockProjects.length,
        active: byStatus.PLANNING + byStatus.IN_PROGRESS + byStatus.IN_REVIEW + byStatus.ON_HOLD,
        byStatus,
      },
      budgets: {
        projectsWithBudget: latest.length,
        approvedProjects: approved.length,
        approvedCents: approved.reduce((a, r) => a + r.amountCents, 0),
      },
      reviews: {
        awaitingClient: versions.filter((v) => v.reviewStatus === 'IN_REVIEW').length,
        approvedLast30Days: decided.filter((d) => d.decision === 'APPROVED').length,
        changesRequestedLast30Days: decided.filter((d) => d.decision === 'CHANGES_REQUESTED').length,
        approvedTotal: decided.filter((d) => d.decision === 'APPROVED').length,
      },
      rating: {
        average,
        count: allRatings.length,
        distribution,
        recent: allRatings
          .filter((r) => r.comment)
          .sort((a, b) => b.updatedAt.localeCompare(a.updatedAt))
          .slice(0, 5)
          .map((r) => ({ score: r.score, comment: r.comment!, userName: r.userName, clientName: r.clientName, updatedAt: r.updatedAt })),
      },
    };
  }

  return {
    async login(email, password) {
      await delay(latencyMs);
      const user = mockUsers.find((u) => u.me.email.toLowerCase() === email.trim().toLowerCase());
      if (!user || password !== (passwords.get(user.me.id) ?? MOCK_PASSWORD)) {
        throw new ApiError(401, 'invalid_credentials', 'E-mail ou senha incorretos');
      }
      const expiresAt = new Date(Date.now() + 8 * 3600 * 1000).toISOString();
      return { accessToken: `${MOCK_TOKEN_PREFIX}${user.me.id}`, tokenType: 'Bearer', expiresIn: 8 * 3600, expiresAt };
    },

    async me() {
      await delay(latencyMs);
      return clone(currentUser());
    },

    async listProjects() {
      await delay(latencyMs);
      const me = currentUser();
      return clone(mockProjects.filter((p) => canSeeProject(me, p.id)));
    },

    async getProject(projectId) {
      await delay(latencyMs);
      return clone(requireProject(projectId).project);
    },

    async listProjectMembers(projectId) {
      await delay(latencyMs);
      requireProject(projectId);
      return clone(mockMembers[projectId] ?? []);
    },

    async listStages(projectId) {
      await delay(latencyMs);
      requireProject(projectId);
      return clone(mockStages[projectId] ?? []);
    },

    async listDeliverables(projectId) {
      await delay(latencyMs);
      const { me } = requireProject(projectId);
      const all = deliverables[projectId] ?? [];
      const visible = isStaff(me) ? all : all.filter((d) => d.currentVersionId !== null);
      return clone(visible.map((d) => deliverableFor(me, d)));
    },

    async listActivity(projectId) {
      await delay(latencyMs);
      const { me } = requireProject(projectId);
      return clone(
        mockActivity
          .filter((a) => a.projectId === projectId && (isStaff(me) || a.clientVisible))
          .sort((a, b) => b.occurredAt.localeCompare(a.occurredAt))
          .map(({ projectId: _p, clientVisible: _c, ...item }) => item),
      );
    },

    async getVersion(versionId) {
      await delay(latencyMs);
      const { version } = requireVersion(versionId);
      return { ...clone(version), current: isCurrent(version), openCommentsCount: openCount(versionId) };
    },

    async getPlayback(versionId) {
      await delay(latencyMs);
      requireVersion(versionId);
      const playback = mockPlayback[versionId];
      if (!playback) {
        throw notFound();
      }
      return clone(playback);
    },

    async listComments(versionId) {
      await delay(latencyMs);
      const { me } = requireVersion(versionId);
      return clone(visibleComments(me, versionId));
    },

    async createComment(versionId, input) {
      await delay(latencyMs);
      const { me, version } = requireVersion(versionId);
      const visibility = input.visibility ?? 'CLIENT';
      if (!isStaff(me) && visibility === 'INTERNAL') {
        throw forbidden('forbidden', 'Notas internas são exclusivas da equipe');
      }
      const body = input.body.trim();
      if (!body || body.length > 5000) {
        throw new ApiError(400, 'validation_error', 'Comentário vazio ou longo demais');
      }
      sequence += 1;
      const now = new Date().toISOString();
      if (input.parentId) {
        const parent = visibleComments(me, versionId).find((c) => c.id === input.parentId);
        if (!parent) {
          throw notFound();
        }
        if (parent.parentId !== null) {
          throw new ApiError(422, 'thread_depth', 'Responda ao comentário original');
        }
        const reply: ReviewComment = {
          id: `cm-${sequence}`, versionId, parentId: parent.id, authorId: me.id, authorName: me.fullName, body,
          // Resposta a nota interna continua interna.
          visibility: parent.visibility === 'INTERNAL' ? 'INTERNAL' : visibility,
          anchor: parent.anchor, status: null, createdAt: now,
        };
        comments.push(reply);
        return clone(reply);
      }
      if (version.reviewStatus === 'APPROVED' || version.reviewStatus === 'SUPERSEDED') {
        throw new ApiError(409, 'version_locked', 'Versão não recebe novos ajustes');
      }
      const anchor = input.anchor ?? { type: 'NONE' };
      const anchorError = validateAnchor(anchor, version);
      if (anchorError) {
        throw new ApiError(400, 'invalid_anchor', anchorError);
      }
      const comment: ReviewComment = {
        id: `cm-${sequence}`, versionId, parentId: null, authorId: me.id, authorName: me.fullName, body, visibility,
        anchor, status: visibility === 'CLIENT' ? 'OPEN' : null, assigneeId: null, assigneeName: null, createdAt: now,
      };
      comments.push(comment);
      return clone(comment);
    },

    async changeCommentStatus(commentId, change) {
      await delay(latencyMs);
      const comment = comments.find((c) => c.id === commentId);
      if (!comment) {
        throw notFound();
      }
      const { me } = requireVersion(comment.versionId);
      if (!isStaff(me)) {
        // Nota interna nem existe para o cliente; o resto ele vê, mas não altera.
        throw comment.visibility === 'INTERNAL' ? notFound() : forbidden();
      }
      if (!isChangeRequest(comment)) {
        throw new ApiError(422, 'not_a_change_request', 'Só o comentário original tem status');
      }
      if (change.assigneeId) {
        const member = mockUsers.find((u) => u.me.id === change.assigneeId)?.me;
        if (!member || member.role === 'CLIENT') {
          throw new ApiError(422, 'invalid_assignee', 'O responsável deve ser da equipe');
        }
        comment.assigneeId = member.id;
        comment.assigneeName = member.fullName;
      } else if (change.status === 'IN_PROGRESS' && !comment.assigneeId) {
        comment.assigneeId = me.id;
        comment.assigneeName = me.fullName;
      }
      comment.status = change.status;
      comment.resolvedAt = change.status === 'RESOLVED' || change.status === 'WONT_FIX' ? new Date().toISOString() : null;
      return clone(comment);
    },

    async decide(versionId, request, idempotencyKey) {
      await delay(latencyMs);
      const { me, version } = requireVersion(versionId);
      const membership = me.projects.find((p) => p.id === version.projectId);
      if (me.role !== 'CLIENT' || !membership?.approver) {
        throw new ApiError(403, 'not_approver', 'Só o aprovador designado pode decidir');
      }
      // Mesma Idempotency-Key: devolve o mesmo registro, sem gravar outro.
      const replay = decisions.get(`${me.id}:${idempotencyKey}`);
      if (replay) {
        if (replay.versionId !== versionId) {
          throw new ApiError(409, 'idempotency_key_reused', 'Chave já usada em outra decisão');
        }
        return clone(replay);
      }
      if (!isCurrent(version)) {
        throw new ApiError(409, 'version_not_current', 'Versão não é a atual');
      }
      if (version.reviewStatus === 'APPROVED') {
        throw new ApiError(409, 'already_approved', 'Versão já aprovada');
      }
      if (version.reviewStatus !== 'IN_REVIEW') {
        throw new ApiError(409, 'version_not_in_review', 'Versão não está em revisão');
      }
      const pending = openCount(versionId);
      if (request.decision === 'APPROVED' && pending > 0 && !request.acknowledgedOpenComments) {
        throw new ApiError(422, 'open_comments_pending', `${pending} ajustes em aberto`);
      }
      version.reviewStatus = request.decision === 'APPROVED' ? 'APPROVED' : 'CHANGES_REQUESTED';
      const deliverable = (deliverables[version.projectId] ?? []).find((d) => d.id === version.deliverableId);
      if (deliverable) {
        deliverable.reviewStatus = version.reviewStatus === 'APPROVED' ? 'APPROVED' : 'CHANGES_REQUESTED';
        deliverable.approvedVersionId = version.reviewStatus === 'APPROVED' ? version.id : deliverable.approvedVersionId;
      }
      sequence += 1;
      const record: ApprovalRecord = {
        id: `ap-${sequence}`,
        versionId,
        versionNumber: version.versionNumber,
        decision: request.decision,
        decidedByName: me.fullName,
        decidedAt: new Date().toISOString(),
        openCommentsCount: pending,
        acknowledgedOpenComments: request.acknowledgedOpenComments && pending > 0,
      };
      decisions.set(`${me.id}:${idempotencyKey}`, record);
      return clone(record);
    },

    async getVersionDownload(versionId) {
      await delay(latencyMs);
      const { version } = requireVersion(versionId);
      if (version.reviewStatus !== 'APPROVED') {
        throw new ApiError(409, 'version_not_approved', 'O download fica liberado depois da aprovação');
      }
      const playback = mockPlayback[versionId];
      const url = playback?.kind === 'VIDEO' ? playback.hlsUrl : playback?.kind === 'IMAGE' ? playback.imageUrl : null;
      if (!url) {
        throw new ApiError(422, 'download_unavailable', 'Arquivo indisponível');
      }
      const extension = version.mediaKind === 'VIDEO' ? 'mp4' : 'jpg';
      return { url, expiresAt: new Date(Date.now() + 300_000).toISOString(), filename: `${version.deliverableTitle} v${version.versionNumber}.${extension}` };
    },

    async listClients() {
      await delay(latencyMs);
      const me = currentUser();
      if (me.role === 'CLIENT') {
        return clone(mockClients.filter((c) => c.id === me.client?.id));
      }
      return clone(mockClients);
    },

    async getBudget(projectId) {
      await delay(latencyMs);
      requireBudgetProject(projectId);
      return budgetView(projectId);
    },

    async saveBudget(projectId, change) {
      await delay(latencyMs);
      const { me, project } = requireBudgetProject(projectId);
      if (me.role !== 'ADMIN') {
        throw forbidden();
      }
      if (!(change.amountCents > 0) || !change.description.trim()) {
        throw new ApiError(400, 'validation_error', 'Dados inválidos');
      }
      const history = (budgets[project.id] ??= []);
      const previous = history[0];
      const currentNumber = previous?.revision ?? 0;
      if (change.expectedRevision !== undefined && change.expectedRevision !== currentNumber) {
        throw new ApiError(409, 'budget_changed', 'Orçamento alterado');
      }
      if (previous?.status === 'APROVADO' && change.status === 'PROPOSTO') {
        throw new ApiError(422, 'budget_already_approved', 'Aprovado só muda por aditivo');
      }
      const description = change.description.trim();
      if (
        previous && previous.status === change.status && previous.amountCents === change.amountCents &&
        previous.description === description && (!change.approvedOn || change.approvedOn === previous.approvedOn)
      ) {
        throw new ApiError(422, 'budget_unchanged', 'Nada mudou');
      }
      const kind: BudgetRevisionKind = !previous ? 'INICIAL' : previous.status === 'APROVADO' ? 'ADITIVO'
        : change.status === 'APROVADO' ? 'APROVACAO' : 'REVISAO';
      sequence += 1;
      history.unshift({
        id: `b-${sequence}`, revision: currentNumber + 1, kind, status: change.status, amountCents: change.amountCents,
        description, approvedOn: change.status === 'APROVADO' ? (change.approvedOn ?? new Date().toISOString().slice(0, 10)) : null,
        note: change.note?.trim() || null, createdAt: new Date().toISOString(),
      });
      return budgetView(project.id)!;
    },

    async aiStatus() {
      await delay(latencyMs);
      return { enabled: true, provider: 'mock' };
    },

    async aiSummary(versionId) {
      await delay(latencyMs);
      const { me } = requireVersion(versionId);
      if (!isStaff(me)) {
        throw forbidden();
      }
      countAiCall(me);
      // Como no backend: ajustes abertos visíveis ao cliente e notas internas (quem pede é a equipe).
      const relevant = comments.filter(
        (c) =>
          c.versionId === versionId &&
          c.parentId === null &&
          (c.visibility === 'INTERNAL' || (isChangeRequest(c) && isOpenStatus(c.status))),
      );
      return {
        versionId,
        commentCount: relevant.length,
        items: relevant.map((c) => (c.visibility === 'INTERNAL' ? `Nota interna: ${c.body}` : c.body)),
        summary: relevant.length === 0 ? 'Nenhum ajuste em aberto nesta versão.' : 'Resumo de demonstração (modo mock).',
        generatedAt: new Date().toISOString(),
      };
    },

    async aiChatHistory(projectId) {
      await delay(latencyMs);
      const { me } = requireProject(projectId);
      return clone(chats.get(`${me.id}:${projectId}`) ?? []);
    },

    async aiChat(projectId, message) {
      await delay(latencyMs);
      const { me, project } = requireProject(projectId);
      const question = message.trim();
      if (!question) {
        throw new ApiError(400, 'validation_error', 'Pergunta vazia');
      }
      if (question.length > 1000) {
        throw new ApiError(400, 'message_too_long', 'Pergunta longa demais');
      }
      countAiCall(me);
      // Resposta de demonstração montada só com dados que este usuário vê (sem notas internas).
      const stages = mockStages[projectId] ?? [];
      const current = stages.find((s) => s.status !== 'DONE');
      const projectVersions = versions.filter((v) => v.projectId === projectId && (isStaff(me) || v.reviewStatus !== 'DRAFT'));
      const open = comments.filter(
        (c) => projectVersions.some((v) => v.id === c.versionId) && c.visibility === 'CLIENT' && isChangeRequest(c) && isOpenStatus(c.status),
      ).length;
      const answerText =
        `(Modo demonstração) O projeto ${project.name} está na etapa ${current ? `"${current.name}"` : 'final'}` +
        `${current?.dueDate ? `, com prazo em ${current.dueDate.split('-').reverse().join('/')}` : ''}. ` +
        `Há ${open} ${open === 1 ? 'ajuste em aberto' : 'ajustes em aberto'}. Para outras dúvidas, fale com a equipe QWERTY.`;
      const now = Date.now();
      sequence += 1;
      const q: AiChatMessage = { id: `ai-${sequence}-q`, role: 'USER', content: question, createdAt: new Date(now).toISOString() };
      const a: AiChatMessage = { id: `ai-${sequence}-a`, role: 'ASSISTANT', content: answerText, createdAt: new Date(now + 1).toISOString() };
      const key = `${me.id}:${projectId}`;
      chats.set(key, [...(chats.get(key) ?? []), q, a]);
      return clone({ question: q, answer: a });
    },

    async adminMetrics() {
      await delay(latencyMs);
      const me = currentUser();
      // Como no backend: o painel não existe para STAFF e CLIENT.
      if (me.role !== 'ADMIN') {
        throw notFound();
      }
      return computeMetrics();
    },

    async myRating() {
      await delay(latencyMs);
      const me = currentUser();
      const r = ratings.get(me.id);
      return { score: r?.score ?? null, comment: r?.comment ?? null, updatedAt: r?.updatedAt ?? null };
    },

    async rateApp(input) {
      await delay(latencyMs);
      const me = currentUser();
      if (!Number.isInteger(input.score) || input.score < 1 || input.score > 5) {
        throw new ApiError(400, 'validation_error', 'Nota de 1 a 5');
      }
      const comment = input.comment?.trim() || null;
      if (comment && comment.length > 1000) {
        throw new ApiError(400, 'validation_error', 'Comentário longo demais');
      }
      const updatedAt = new Date().toISOString();
      ratings.set(me.id, { userId: me.id, userName: me.fullName, clientName: me.client?.name ?? null, score: input.score, comment, updatedAt });
      return { score: input.score, comment, updatedAt };
    },

    async createClient(input) {
      await delay(latencyMs);
      requireAdmin();
      const name = input.name.trim();
      if (!name) {
        throw new ApiError(400, 'validation_error', 'Nome obrigatório');
      }
      sequence += 1;
      const created = { id: `c-${sequence}`, name, cnpj: input.cnpj?.replace(/\D/g, '') || null };
      mockClients.push(created as (typeof mockClients)[number]);
      return clone(created);
    },

    async createProject(input) {
      await delay(latencyMs);
      const me = requireAdmin();
      const client = mockClients.find((c) => c.id === input.clientId);
      if (!client) {
        throw new ApiError(422, 'client_not_found', 'Cliente inexistente');
      }
      const code = input.code.trim();
      if (!/^[A-Za-z0-9-]+$/.test(code) || !input.name.trim()) {
        throw new ApiError(400, 'validation_error', 'Dados inválidos');
      }
      if (mockProjects.some((p) => p.code.toLowerCase() === code.toLowerCase())) {
        throw new ApiError(409, 'code_in_use', 'Código em uso');
      }
      if (input.startDate && input.dueDate && input.dueDate < input.startDate) {
        throw new ApiError(422, 'invalid_dates', 'Prazo antes do início');
      }
      sequence += 1;
      const project = {
        id: `p-${sequence}`, clientId: client.id, clientName: client.name, code, name: input.name.trim(),
        description: input.description?.trim() || null, serviceType: input.serviceType, status: 'PLANNING' as const,
        pmId: me.id, pmName: me.fullName, startDate: input.startDate ?? null, dueDate: input.dueDate ?? null,
        createdAt: new Date().toISOString(), progressPct: null,
      };
      mockProjects.unshift(project);
      mockMembers[project.id] = [];
      return clone(project);
    },

    async inviteClientUser(clientId, input) {
      await delay(latencyMs);
      requireAdmin();
      if (!mockClients.some((c) => c.id === clientId)) {
        throw notFound();
      }
      const email = input.email.trim().toLowerCase();
      if (!/^[^\s@]+@[^\s@]+\.[^\s@]+$/.test(email)) {
        throw new ApiError(400, 'validation_error', 'E-mail inválido');
      }
      if (input.approver && !input.projectId) {
        throw new ApiError(422, 'approver_requires_project', 'Aprovador exige projeto');
      }
      if (input.projectId && !mockProjects.some((p) => p.id === input.projectId && p.clientId === clientId)) {
        throw new ApiError(422, 'invalid_project', 'Projeto de outro cliente');
      }
      if (mockUsers.some((u) => u.me.email.toLowerCase() === email)) {
        throw new ApiError(409, 'email_in_use', 'E-mail em uso');
      }
      sequence += 1;
      const token = `demo-convite-${sequence}`;
      pendingInvites.set(token, { clientId, email, projectId: input.projectId ?? null, approver: !!input.approver });
      return {
        id: `inv-${sequence}`, email, clientId, projectId: input.projectId ?? null, approver: !!input.approver,
        expiresAt: new Date(Date.now() + 7 * 86_400_000).toISOString(), acceptToken: token,
      };
    },

    async acceptInvitation(input) {
      await delay(latencyMs);
      const invite = pendingInvites.get(input.token.trim());
      if (!invite) {
        throw new ApiError(404, 'invitation_invalid', 'Convite inválido');
      }
      if (input.password.length < 10 || !input.fullName.trim()) {
        throw new ApiError(400, 'validation_error', 'Dados inválidos');
      }
      pendingInvites.delete(input.token.trim());
      const client = mockClients.find((c) => c.id === invite.clientId)!;
      const project = invite.projectId ? mockProjects.find((p) => p.id === invite.projectId) : undefined;
      sequence += 1;
      const id = `u-${sequence}`;
      const fullName = input.fullName.trim();
      if (project && invite.approver) {
        (mockMembers[project.id] ?? []).forEach((m) => (m.approver = false));
      }
      if (project) {
        mockMembers[project.id] = [
          ...(mockMembers[project.id] ?? []),
          { userId: id, fullName, email: invite.email, role: 'CLIENT', approver: invite.approver },
        ];
      }
      mockUsers.push({
        description: 'Conta criada por convite',
        me: {
          id, email: invite.email, fullName, role: 'CLIENT', client: { id: client.id, name: client.name },
          canSeeAllProjects: false,
          projects: project
            ? [{ id: project.id, clientId: client.id, code: project.code, name: project.name, approver: invite.approver }]
            : [],
        },
      });
      passwords.set(id, input.password);
      return { email: invite.email, fullName };
    },

    async changePassword(currentPassword, newPassword) {
      await delay(latencyMs);
      const me = currentUser();
      if (currentPassword !== (passwords.get(me.id) ?? MOCK_PASSWORD)) {
        throw new ApiError(422, 'wrong_password', 'Senha atual incorreta');
      }
      if (newPassword.length < 10) {
        throw new ApiError(400, 'validation_error', 'Senha curta');
      }
      if (newPassword === currentPassword) {
        throw new ApiError(422, 'same_password', 'Senha igual');
      }
      passwords.set(me.id, newPassword);
    },

    async deleteProject(projectId) {
      await delay(latencyMs);
      requireAdmin();
      const index = mockProjects.findIndex((p) => p.id === projectId);
      if (index < 0) {
        throw notFound();
      }
      mockProjects.splice(index, 1);
    },
  };
}
