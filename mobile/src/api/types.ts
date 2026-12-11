/**
 * Tipos do contrato /api/v1. Seguem o backend Spring Boot: JSON em camelCase,
 * enums em MAIÚSCULAS, datas ISO 8601 (UTC), tempo em ms e coordenadas normalizadas de 0 a 1.
 */

export type UserRole = 'ADMIN' | 'STAFF' | 'CLIENT';

export interface ClientRef {
  id: string;
  name: string;
}

/** Projeto em que o usuário foi incluído. `approver` = aprovador designado do projeto. */
export interface ProjectMembership {
  id: string;
  clientId: string;
  code: string;
  name: string;
  approver: boolean;
}

/** Resposta de GET /me. */
export interface Me {
  id: string;
  email: string;
  fullName: string;
  role: UserRole;
  client: ClientRef | null;
  canSeeAllProjects: boolean;
  projects: ProjectMembership[];
}

/** Resposta de POST /auth/login. */
export interface TokenResponse {
  accessToken: string;
  tokenType: string;
  expiresIn: number;
  expiresAt: string;
}

export type ProjectStatus = 'PLANNING' | 'IN_PROGRESS' | 'IN_REVIEW' | 'ON_HOLD' | 'COMPLETED' | 'CANCELED';
export type ServiceType = 'VIDEO' | 'WEBSITE' | 'APP' | 'MARKETING' | 'AI_CHATBOT' | 'OTHER';

/** Resposta de GET /projects e GET /projects/{id}. */
export interface Project {
  id: string;
  clientId: string;
  code: string;
  name: string;
  description: string | null;
  serviceType: ServiceType;
  status: ProjectStatus;
  pmId: string | null;
  startDate: string | null;
  dueDate: string | null;
  createdAt: string;
  /** Campos opcionais: o app usa quando o backend os envia. */
  clientName?: string | null;
  pmName?: string | null;
  progressPct?: number | null;
}

export interface ProjectMember {
  userId: string;
  fullName: string;
  email: string;
  role: UserRole;
  approver: boolean;
}

export type StageStatus = 'PENDING' | 'IN_PROGRESS' | 'WAITING_CLIENT' | 'DONE' | 'BLOCKED';

export interface Stage {
  id: string;
  projectId: string;
  name: string;
  position: number;
  status: StageStatus;
  ownerId: string | null;
  ownerName: string | null;
  startDate: string | null;
  dueDate: string | null;
  completedAt: string | null;
  /** false = etapa interna (só a equipe recebe). */
  clientVisible?: boolean;
}

export type MediaKind = 'VIDEO' | 'IMAGE' | 'PDF';
export type DeliverableReviewStatus = 'AWAITING_UPLOAD' | 'IN_REVIEW' | 'CHANGES_REQUESTED' | 'APPROVED';
export type VersionReviewStatus = 'DRAFT' | 'IN_REVIEW' | 'CHANGES_REQUESTED' | 'APPROVED' | 'SUPERSEDED';
export type ProcessingStatus = 'UPLOADING' | 'PROCESSING' | 'READY' | 'FAILED';

export interface Deliverable {
  id: string;
  projectId: string;
  title: string;
  mediaKind: MediaKind;
  reviewStatus: DeliverableReviewStatus;
  currentVersionId: string | null;
  currentVersionNumber: number | null;
  approvedVersionId: string | null;
  dueDate: string | null;
  /** Última versão, inclusive rascunho. Só a equipe recebe; para o cliente vem null. */
  latestVersionId?: string | null;
  latestVersionNumber?: number | null;
  latestVersionStatus?: VersionReviewStatus | null;
}

export interface Version {
  id: string;
  projectId: string;
  deliverableId: string;
  deliverableTitle: string;
  mediaKind: MediaKind;
  versionNumber: number;
  reviewStatus: VersionReviewStatus;
  /** true quando esta é a versão atual (current_version_id) do entregável. */
  current: boolean;
  durationMs: number | null;
  fps: number | null;
  width: number | null;
  height: number | null;
  /** Pedidos de ajuste (visíveis ao cliente) em OPEN ou IN_PROGRESS. Notas internas não contam. */
  openCommentsCount: number;
  processingStatus?: ProcessingStatus;
  /** SHA-256 do arquivo, calculado pelo servidor no upload (prova da aprovação). */
  sha256?: string;
  changeNotes?: string | null;
  publishedAt?: string | null;
}

export type Playback =
  | { kind: 'VIDEO'; hlsUrl: string; expiresAt: string | null }
  | { kind: 'IMAGE'; imageUrl: string; width: number; height: number; expiresAt: string | null };

export type AnchorType = 'NONE' | 'TIMECODE' | 'POINT' | 'REGION';

export interface Anchor {
  type: AnchorType;
  timeMs?: number | null;
  timeEndMs?: number | null;
  x?: number | null;
  y?: number | null;
  w?: number | null;
  h?: number | null;
}

export type CommentStatus = 'OPEN' | 'IN_PROGRESS' | 'RESOLVED' | 'WONT_FIX';
/** CLIENT: visível ao cliente. INTERNAL: nota da equipe, que o cliente nunca recebe. */
export type CommentVisibility = 'CLIENT' | 'INTERNAL';

/**
 * Comentário de GET /versions/{id}/comments (lista plana). Resposta tem parentId (thread de 1 nível)
 * e herda a âncora do comentário original. Só o pedido de ajuste (raiz visível ao cliente) tem status.
 */
export interface ReviewComment {
  id: string;
  versionId: string;
  parentId: string | null;
  authorId: string;
  authorName: string;
  body: string;
  visibility: CommentVisibility;
  anchor: Anchor;
  status: CommentStatus | null;
  assigneeId?: string | null;
  assigneeName?: string | null;
  resolvedAt?: string | null;
  createdAt: string;
}

/** Corpo de POST /versions/{id}/comments. Com parentId vira resposta (a âncora é ignorada). */
export interface NewComment {
  body: string;
  anchor?: Anchor;
  parentId?: string;
  /** Padrão CLIENT. INTERNAL só para a equipe. */
  visibility?: CommentVisibility;
}

/** Corpo de PATCH /comments/{id}/status (só equipe). Sem assigneeId, quem inicia o ajuste assume. */
export interface CommentStatusChange {
  status: CommentStatus;
  assigneeId?: string;
}

/** Item de GET /projects/{id}/activity. */
export interface ActivityItem {
  id: string;
  type: string;
  summary: string;
  actorName: string | null;
  occurredAt: string;
  data: Record<string, unknown>;
}

export type Decision = 'APPROVED' | 'CHANGES_REQUESTED';

export interface DecisionRequest {
  decision: Decision;
  note?: string;
  acknowledgedOpenComments: boolean;
}

export interface ApprovalRecord {
  id: string;
  versionId: string;
  versionNumber: number;
  decision: Decision;
  decidedByName: string;
  decidedAt: string;
  assetSha256?: string;
  openCommentsCount?: number;
  acknowledgedOpenComments?: boolean;
}

/** PROPOSTO: enviado ao cliente. APROVADO: aceito pelo cliente (só muda por aditivo). */
export type BudgetStatus = 'PROPOSTO' | 'APROVADO';
/** Como a revisão nasceu: primeira, proposta ajustada, proposta aprovada ou aditivo depois de aprovado. */
export type BudgetRevisionKind = 'INICIAL' | 'REVISAO' | 'APROVACAO' | 'ADITIVO';

export interface BudgetRevision {
  id: string;
  revision: number;
  kind: BudgetRevisionKind;
  status: BudgetStatus;
  amountCents: number;
  description: string;
  approvedOn: string | null;
  note: string | null;
  createdAt: string;
}

/**
 * Resposta de GET /projects/{id}/budget (ADMIN e cliente do projeto; STAFF recebe 404).
 * A cobrança é acertada fora do app, então o orçamento não tem totais de faturas.
 */
export interface ProjectBudget {
  projectId: string;
  revision: number;
  status: BudgetStatus;
  kind: BudgetRevisionKind;
  amountCents: number;
  approvedAmountCents: number | null;
  currency: 'BRL';
  description: string;
  approvedOn: string | null;
  updatedAt: string;
  /** Mais recente primeiro. */
  revisions: BudgetRevision[];
}

/** Corpo de PUT /projects/{id}/budget (só admin). Cada envio grava uma nova revisão. */
export interface BudgetChange {
  amountCents: number;
  description: string;
  status: BudgetStatus;
  approvedOn?: string | null;
  note?: string | null;
  /** Revisão que estava na tela (0 sem orçamento); diferente da atual = 409 budget_changed. */
  expectedRevision?: number;
}

/** URL assinada e de vida curta (arquivo final aprovado). */
export interface DownloadLink {
  url: string;
  expiresAt: string;
  filename: string;
}

export interface ClientSummary {
  id: string;
  name: string;
  cnpj: string | null;
}

export interface AiStatus {
  enabled: boolean;
  provider: string;
}

/** Resposta de POST /versions/{id}/ai/summary (só equipe). */
export interface AiSummary {
  versionId: string;
  commentCount: number;
  items: string[];
  summary: string;
  generatedAt: string;
}

export interface AiChatMessage {
  id: string;
  role: 'USER' | 'ASSISTANT';
  content: string;
  createdAt: string;
}

/** Resposta de POST /projects/{id}/ai/chat. */
export interface AiChatReply {
  question: AiChatMessage;
  answer: AiChatMessage;
}

// ---------------------------------------------------------------- painel do admin (só ADMIN)

export interface AdminMetricsRatingComment {
  score: number;
  comment: string;
  userName: string;
  clientName: string | null;
  updatedAt: string;
}

/** GET /admin/metrics. Valores em centavos de BRL. */
export interface AdminMetrics {
  generatedAt: string;
  clients: { total: number; active: number; users: number; staff: number };
  projects: { total: number; active: number; byStatus: Record<ProjectStatus, number> };
  budgets: { projectsWithBudget: number; approvedProjects: number; approvedCents: number };
  reviews: { awaitingClient: number; approvedLast30Days: number; changesRequestedLast30Days: number; approvedTotal: number };
  rating: {
    /** Média de 1 a 5 com uma casa; null sem avaliações. */
    average: number | null;
    count: number;
    distribution: Record<'1' | '2' | '3' | '4' | '5', number>;
    recent: AdminMetricsRatingComment[];
  };
}

// ---------------------------------------------------------------- avaliação do app

/** GET/PUT /app-rating: a avaliação do próprio usuário (score null = ainda não avaliou). */
export interface MyRating {
  score: number | null;
  comment: string | null;
  updatedAt: string | null;
}

export interface RateApp {
  score: number;
  comment?: string | null;
}

// ---------------------------------------------------------------- cadastro: cliente, projeto e convite

/** POST /clients (só ADMIN). */
export interface NewClient {
  name: string;
  legalName?: string | null;
  cnpj?: string | null;
  billingEmail?: string | null;
}

/** POST /projects (só ADMIN). code: letras, números e hífen. */
export interface NewProject {
  clientId: string;
  code: string;
  name: string;
  description?: string | null;
  serviceType: ServiceType;
  startDate?: string | null;
  dueDate?: string | null;
  /** Cria as etapas padrão do tipo de serviço (padrão: true). */
  applyTemplate?: boolean;
}

/** POST /clients/{id}/invitations: a pessoa entra no projeto ao aceitar (e vira aprovadora, se pedido). */
export interface NewClientInvitation {
  email: string;
  projectId?: string | null;
  approver?: boolean;
}

export interface CreatedInvitation {
  id: string;
  email: string;
  clientId: string | null;
  projectId: string | null;
  approver: boolean;
  expiresAt: string;
  /** Código que a pessoa usa em "Tenho um convite". Só vem na criação. */
  acceptToken: string;
}

/** POST /invitations/accept (público). Senha de 10 a 200 caracteres. */
export interface AcceptInvitation {
  token: string;
  fullName: string;
  password: string;
}
