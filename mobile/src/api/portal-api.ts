import type {
  AcceptInvitation,
  ActivityItem,
  CreatedInvitation,
  NewClient,
  NewClientInvitation,
  NewProject,
  AdminMetrics,
  MyRating,
  RateApp,
  AiChatMessage,
  AiChatReply,
  AiStatus,
  AiSummary,
  BudgetChange,
  ApprovalRecord,
  ClientSummary,
  CommentStatusChange,
  DecisionRequest,
  Deliverable,
  DownloadLink,
  Me,
  NewComment,
  Playback,
  Project,
  ProjectBudget,
  ProjectMember,
  ReviewComment,
  Stage,
  TokenResponse,
  Version,
} from './types';

/**
 * Operações que o app usa. Há duas implementações: HTTP (backend real) e mock (dados fictícios).
 * As telas só conhecem esta interface.
 */
export interface PortalApi {
  login(email: string, password: string): Promise<TokenResponse>;
  me(): Promise<Me>;

  listProjects(): Promise<Project[]>;
  getProject(projectId: string): Promise<Project>;
  listProjectMembers(projectId: string): Promise<ProjectMember[]>;
  listStages(projectId: string): Promise<Stage[]>;
  listDeliverables(projectId: string): Promise<Deliverable[]>;
  listActivity(projectId: string): Promise<ActivityItem[]>;
  /** Orçamento do projeto, ou null se o projeto não tem (404 budget_not_found). STAFF recebe 404. */
  getBudget(projectId: string): Promise<ProjectBudget | null>;
  /** Grava uma nova revisão (só admin). Aprovado só muda por aditivo. */
  saveBudget(projectId: string, change: BudgetChange): Promise<ProjectBudget>;

  getVersion(versionId: string): Promise<Version>;
  getPlayback(versionId: string): Promise<Playback>;
  listComments(versionId: string): Promise<ReviewComment[]>;
  createComment(versionId: string, comment: NewComment, idempotencyKey: string): Promise<ReviewComment>;
  changeCommentStatus(commentId: string, change: CommentStatusChange): Promise<ReviewComment>;
  decide(versionId: string, decision: DecisionRequest, idempotencyKey: string): Promise<ApprovalRecord>;

  /** Arquivo final, só depois da aprovação (409 version_not_approved antes). */
  getVersionDownload(versionId: string): Promise<DownloadLink>;

  listClients(): Promise<ClientSummary[]>;
  aiStatus(): Promise<AiStatus>;
  aiSummary(versionId: string): Promise<AiSummary>;
  aiChat(projectId: string, message: string): Promise<AiChatReply>;
  aiChatHistory(projectId: string): Promise<AiChatMessage[]>;

  /** Painel de rendimentos: só ADMIN (STAFF e CLIENT recebem 404). */
  adminMetrics(): Promise<AdminMetrics>;
  /** Avaliação do app do próprio usuário. */
  myRating(): Promise<MyRating>;
  rateApp(rating: RateApp): Promise<MyRating>;

  /** Cadastro (só ADMIN): cliente, projeto e convite de pessoa do cliente. */
  createClient(client: NewClient): Promise<ClientSummary>;
  createProject(project: NewProject): Promise<Project>;
  inviteClientUser(clientId: string, invitation: NewClientInvitation): Promise<CreatedInvitation>;
  /** Público: aceita o convite e cria a conta (depois é só entrar com e-mail e senha). */
  acceptInvitation(input: AcceptInvitation): Promise<{ email: string; fullName: string }>;

  /** Exclui o projeto (só ADMIN; exclusão lógica). */
  deleteProject(projectId: string): Promise<void>;

  /** Troca a senha do próprio usuário (exige a atual; 422 wrong_password / same_password). */
  changePassword(currentPassword: string, newPassword: string): Promise<void>;
}
