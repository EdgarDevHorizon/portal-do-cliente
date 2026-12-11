import type {
  ActivityItem,
  BudgetRevision,
  Deliverable,
  Me,
  Playback,
  Project,
  ProjectMember,
  ReviewComment,
  Stage,
  Version,
} from '../types';

/** Senha aceita por todos os usuários do modo mock. */
export const MOCK_PASSWORD = 'qwerty123';

const ACME = { id: 'c-acme', name: 'Acme Alimentos' };
const BETA = { id: 'c-beta', name: 'Beta Moda' };

export interface MockUser {
  me: Me;
  description: string;
}

export const mockUsers: MockUser[] = [
  {
    description: 'Admin (fundador): vê todos os projetos',
    me: {
      id: 'u-admin',
      email: 'admin@qwerty.dev',
      fullName: 'Rafael Mendes',
      role: 'ADMIN',
      client: null,
      canSeeAllProjects: true,
      projects: [],
    },
  },
  {
    description: 'Equipe QWERTY: vê os projetos em que foi incluída',
    me: {
      id: 'u-staff',
      email: 'equipe@qwerty.dev',
      fullName: 'Bianca Lopes',
      role: 'STAFF',
      client: null,
      canSeeAllProjects: false,
      projects: [
        { id: 'p-institucional', clientId: ACME.id, code: 'QW-2026-014', name: 'Vídeo institucional 60s', approver: false },
        { id: 'p-black-friday', clientId: BETA.id, code: 'QW-2026-019', name: 'Campanha Black Friday', approver: false },
      ],
    },
  },
  {
    description: 'Cliente aprovador do vídeo institucional',
    me: {
      id: 'u-aprovador',
      email: 'aprovador@acme.com.br',
      fullName: 'Carla Souza',
      role: 'CLIENT',
      client: ACME,
      canSeeAllProjects: false,
      projects: [
        { id: 'p-institucional', clientId: ACME.id, code: 'QW-2026-014', name: 'Vídeo institucional 60s', approver: true },
        { id: 'p-landing', clientId: ACME.id, code: 'QW-2026-016', name: 'Landing page de lançamento', approver: false },
      ],
    },
  },
  {
    description: 'Cliente que comenta, mas não aprova',
    me: {
      id: 'u-revisor',
      email: 'revisor@acme.com.br',
      fullName: 'Diego Ramos',
      role: 'CLIENT',
      client: ACME,
      canSeeAllProjects: false,
      projects: [
        { id: 'p-institucional', clientId: ACME.id, code: 'QW-2026-014', name: 'Vídeo institucional 60s', approver: false },
      ],
    },
  },
];

export const mockProjects: Project[] = [
  {
    id: 'p-institucional',
    clientId: ACME.id,
    clientName: ACME.name,
    code: 'QW-2026-014',
    name: 'Vídeo institucional 60s',
    description: 'Filme institucional para o site e para as redes, com versão de 60 s e corte de 15 s.',
    serviceType: 'VIDEO',
    status: 'IN_REVIEW',
    pmId: 'u-staff',
    pmName: 'Bianca Lopes',
    startDate: '2026-11-03',
    dueDate: '2026-12-19',
    createdAt: '2026-11-01T13:00:00Z',
    progressPct: 70,
  },
  {
    id: 'p-landing',
    clientId: ACME.id,
    clientName: ACME.name,
    code: 'QW-2026-016',
    name: 'Landing page de lançamento',
    description: 'Página do novo produto, com formulário de leads e integração com o CRM.',
    serviceType: 'WEBSITE',
    status: 'IN_PROGRESS',
    pmId: 'u-admin',
    pmName: 'Rafael Mendes',
    startDate: '2026-11-17',
    dueDate: '2027-01-15',
    createdAt: '2026-11-15T13:00:00Z',
    progressPct: 35,
  },
  {
    id: 'p-black-friday',
    clientId: BETA.id,
    clientName: BETA.name,
    code: 'QW-2026-019',
    name: 'Campanha Black Friday',
    description: 'Peças estáticas e vídeos curtos para Instagram e TikTok.',
    serviceType: 'MARKETING',
    status: 'COMPLETED',
    pmId: 'u-staff',
    pmName: 'Bianca Lopes',
    startDate: '2026-10-06',
    dueDate: '2026-11-27',
    createdAt: '2026-10-01T13:00:00Z',
    progressPct: 100,
  },
];

export const mockMembers: Record<string, ProjectMember[]> = {
  'p-institucional': [
    { userId: 'u-staff', fullName: 'Bianca Lopes', email: 'equipe@qwerty.dev', role: 'STAFF', approver: false },
    { userId: 'u-aprovador', fullName: 'Carla Souza', email: 'aprovador@acme.com.br', role: 'CLIENT', approver: true },
    { userId: 'u-revisor', fullName: 'Diego Ramos', email: 'revisor@acme.com.br', role: 'CLIENT', approver: false },
  ],
  'p-landing': [
    { userId: 'u-aprovador', fullName: 'Carla Souza', email: 'aprovador@acme.com.br', role: 'CLIENT', approver: false },
  ],
  'p-black-friday': [
    { userId: 'u-staff', fullName: 'Bianca Lopes', email: 'equipe@qwerty.dev', role: 'STAFF', approver: false },
  ],
};

function stage(
  projectId: string,
  position: number,
  name: string,
  status: Stage['status'],
  ownerName: string,
  dueDate: string,
): Stage {
  return {
    id: `${projectId}-s${position}`,
    projectId,
    name,
    position,
    status,
    ownerId: null,
    ownerName,
    startDate: null,
    dueDate,
    completedAt: status === 'DONE' ? `${dueDate}T18:00:00Z` : null,
  };
}

export const mockStages: Record<string, Stage[]> = {
  'p-institucional': [
    stage('p-institucional', 1, 'Roteiro', 'DONE', 'Bianca Lopes', '2026-11-10'),
    stage('p-institucional', 2, 'Captação', 'DONE', 'Equipe de produção', '2026-11-21'),
    stage('p-institucional', 3, 'Edição', 'WAITING_CLIENT', 'Bianca Lopes', '2026-12-10'),
    stage('p-institucional', 4, 'Color e áudio', 'PENDING', 'Equipe de pós', '2026-12-16'),
    stage('p-institucional', 5, 'Entrega', 'PENDING', 'Bianca Lopes', '2026-12-19'),
  ],
  'p-landing': [
    stage('p-landing', 1, 'Briefing', 'DONE', 'Rafael Mendes', '2026-11-20'),
    stage('p-landing', 2, 'Layout', 'IN_PROGRESS', 'Design', '2026-12-12'),
    stage('p-landing', 3, 'Desenvolvimento', 'PENDING', 'Dev', '2027-01-08'),
    stage('p-landing', 4, 'Publicação', 'PENDING', 'Rafael Mendes', '2027-01-15'),
  ],
  'p-black-friday': [
    stage('p-black-friday', 1, 'Planejamento', 'DONE', 'Bianca Lopes', '2026-10-15'),
    stage('p-black-friday', 2, 'Produção', 'DONE', 'Design', '2026-11-14'),
    stage('p-black-friday', 3, 'Veiculação', 'DONE', 'Mídia', '2026-11-27'),
  ],
};

export const mockDeliverables: Record<string, Deliverable[]> = {
  'p-institucional': [
    {
      id: 'd-filme',
      projectId: 'p-institucional',
      title: 'Filme institucional 60s',
      mediaKind: 'VIDEO',
      reviewStatus: 'IN_REVIEW',
      currentVersionId: 'v-filme-2',
      currentVersionNumber: 2,
      approvedVersionId: null,
      dueDate: '2026-12-12',
      // Rascunho v3: só a equipe recebe estes campos (o mock apaga para o cliente).
      latestVersionId: 'v-filme-3',
      latestVersionNumber: 3,
      latestVersionStatus: 'DRAFT',
    },
    {
      id: 'd-thumb',
      projectId: 'p-institucional',
      title: 'Thumbnail do YouTube',
      mediaKind: 'IMAGE',
      reviewStatus: 'IN_REVIEW',
      currentVersionId: 'v-thumb-1',
      currentVersionNumber: 1,
      approvedVersionId: null,
      dueDate: '2026-12-12',
    },
  ],
  'p-landing': [
    {
      id: 'd-layout',
      projectId: 'p-landing',
      title: 'Layout da home (desktop)',
      mediaKind: 'IMAGE',
      reviewStatus: 'IN_REVIEW',
      currentVersionId: 'v-layout-1',
      currentVersionNumber: 1,
      approvedVersionId: null,
      dueDate: '2026-12-12',
    },
  ],
  'p-black-friday': [
    {
      id: 'd-post',
      projectId: 'p-black-friday',
      title: 'Post carrossel 1',
      mediaKind: 'IMAGE',
      reviewStatus: 'APPROVED',
      currentVersionId: 'v-post-2',
      currentVersionNumber: 2,
      approvedVersionId: 'v-post-2',
      dueDate: '2026-11-14',
    },
  ],
};

function version(v: Omit<Version, 'openCommentsCount'>): Version {
  return { ...v, openCommentsCount: 0 };
}

export const mockVersions: Version[] = [
  version({
    id: 'v-filme-2', projectId: 'p-institucional', deliverableId: 'd-filme', deliverableTitle: 'Filme institucional 60s',
    mediaKind: 'VIDEO', versionNumber: 2, reviewStatus: 'IN_REVIEW', current: true,
    durationMs: 596_000, fps: 24, width: 1920, height: 1080,
  }),
  version({
    id: 'v-filme-3', projectId: 'p-institucional', deliverableId: 'd-filme', deliverableTitle: 'Filme institucional 60s',
    mediaKind: 'VIDEO', versionNumber: 3, reviewStatus: 'DRAFT', current: false,
    durationMs: 596_000, fps: 24, width: 1920, height: 1080,
  }),
  version({
    id: 'v-thumb-1', projectId: 'p-institucional', deliverableId: 'd-thumb', deliverableTitle: 'Thumbnail do YouTube',
    mediaKind: 'IMAGE', versionNumber: 1, reviewStatus: 'IN_REVIEW', current: true,
    durationMs: null, fps: null, width: 1600, height: 900,
  }),
  version({
    id: 'v-layout-1', projectId: 'p-landing', deliverableId: 'd-layout', deliverableTitle: 'Layout da home (desktop)',
    mediaKind: 'IMAGE', versionNumber: 1, reviewStatus: 'IN_REVIEW', current: true,
    durationMs: null, fps: null, width: 1200, height: 1500,
  }),
  version({
    id: 'v-post-2', projectId: 'p-black-friday', deliverableId: 'd-post', deliverableTitle: 'Post carrossel 1',
    mediaKind: 'IMAGE', versionNumber: 2, reviewStatus: 'APPROVED', current: true,
    durationMs: null, fps: null, width: 1080, height: 1080,
  }),
];

// Mídias públicas de exemplo, usadas só no modo mock.
export const mockPlayback: Record<string, Playback> = {
  'v-filme-2': {
    kind: 'VIDEO',
    hlsUrl: 'https://commondatastorage.googleapis.com/gtv-videos-bucket/sample/BigBuckBunny.mp4',
    expiresAt: null,
  },
  'v-filme-3': {
    kind: 'VIDEO',
    hlsUrl: 'https://commondatastorage.googleapis.com/gtv-videos-bucket/sample/BigBuckBunny.mp4',
    expiresAt: null,
  },
  'v-thumb-1': { kind: 'IMAGE', imageUrl: 'https://picsum.photos/id/1015/1600/900', width: 1600, height: 900, expiresAt: null },
  'v-layout-1': { kind: 'IMAGE', imageUrl: 'https://picsum.photos/id/1067/1200/1500', width: 1200, height: 1500, expiresAt: null },
  'v-post-2': { kind: 'IMAGE', imageUrl: 'https://picsum.photos/id/1080/1080/1080', width: 1080, height: 1080, expiresAt: null },
};

export const mockComments: ReviewComment[] = [
  {
    id: 'cm-1', versionId: 'v-filme-2', parentId: null, authorId: 'u-revisor', authorName: 'Diego Ramos',
    visibility: 'CLIENT',
    body: 'A trilha está alta demais aqui, cobre a locução.',
    anchor: { type: 'TIMECODE', timeMs: 12_400 }, status: 'OPEN', createdAt: '2026-12-05T14:10:00Z',
  },
  {
    id: 'cm-2', versionId: 'v-filme-2', parentId: null, authorId: 'u-aprovador', authorName: 'Carla Souza',
    visibility: 'CLIENT',
    body: 'Trocar o logo final pela versão horizontal.',
    anchor: { type: 'TIMECODE', timeMs: 95_000 }, status: 'IN_PROGRESS', createdAt: '2026-12-05T14:25:00Z',
  },
  {
    id: 'cm-3', versionId: 'v-filme-2', parentId: null, authorId: 'u-aprovador', authorName: 'Carla Souza',
    visibility: 'CLIENT',
    body: 'Ótima transição nesta cena!',
    anchor: { type: 'TIMECODE', timeMs: 241_000 }, status: 'RESOLVED', createdAt: '2026-12-05T14:40:00Z',
  },
  {
    id: 'cm-4', versionId: 'v-thumb-1', parentId: null, authorId: 'u-revisor', authorName: 'Diego Ramos',
    visibility: 'CLIENT',
    body: 'Aumentar o contraste do título neste ponto.',
    anchor: { type: 'POINT', x: 0.32, y: 0.41 }, status: 'OPEN', createdAt: '2026-12-06T10:00:00Z',
  },
  {
    id: 'cm-5', versionId: 'v-layout-1', parentId: null, authorId: 'u-aprovador', authorName: 'Carla Souza',
    visibility: 'CLIENT',
    body: 'O botão principal precisa ficar acima da dobra.',
    anchor: { type: 'POINT', x: 0.5, y: 0.72 }, status: 'OPEN', createdAt: '2026-12-06T11:00:00Z',
  },
  {
    id: 'cm-6', versionId: 'v-filme-2', parentId: 'cm-2', authorId: 'u-staff', authorName: 'Bianca Lopes',
    visibility: 'CLIENT',
    body: 'Combinado, a versão horizontal entra na v3.',
    anchor: { type: 'TIMECODE', timeMs: 95_000 }, status: null, createdAt: '2026-12-05T15:00:00Z',
  },
  {
    id: 'cm-7', versionId: 'v-filme-2', parentId: null, authorId: 'u-staff', authorName: 'Bianca Lopes',
    visibility: 'INTERNAL',
    body: 'Nota interna: pedir o logo horizontal em vetor para o cliente.',
    anchor: { type: 'TIMECODE', timeMs: 95_500 }, status: null, createdAt: '2026-12-05T15:05:00Z',
  },
];

/** Feed de atividades. clientVisible = false só a equipe recebe. */
export const mockActivity: (ActivityItem & { projectId: string; clientVisible: boolean })[] = [
  {
    id: 'a-1', projectId: 'p-institucional', type: 'version_published', clientVisible: true,
    summary: 'Nova versão para revisar: Filme institucional 60s v2', actorName: 'Bianca Lopes',
    occurredAt: '2026-12-04T18:00:00Z', data: { versionId: 'v-filme-2' },
  },
  {
    id: 'a-2', projectId: 'p-institucional', type: 'stage_status_changed', clientVisible: true,
    summary: 'Etapa Edição: aguardando o cliente', actorName: 'Bianca Lopes',
    occurredAt: '2026-12-04T18:05:00Z', data: {},
  },
  {
    id: 'a-3', projectId: 'p-institucional', type: 'version_uploaded', clientVisible: false,
    summary: 'Rascunho v3 de Filme institucional 60s enviado', actorName: 'Bianca Lopes',
    occurredAt: '2026-12-07T10:00:00Z', data: { versionId: 'v-filme-3' },
  },
];

export const mockClients = [
  { id: ACME.id, name: ACME.name, cnpj: '12345678000190' },
  { id: BETA.id, name: BETA.name, cnpj: '98765432000110' },
];

/**
 * Revisões do orçamento por projeto (mais recente primeiro), como em project_budget_revisions.
 * Vídeo institucional: proposto, aprovado e um aditivo. Landing page: aprovado. Black Friday: sem orçamento.
 */
export const mockBudgetRevisions: Record<string, BudgetRevision[]> = {
  'p-institucional': [
    {
      id: 'b-inst-3', revision: 3, kind: 'ADITIVO', status: 'APROVADO', amountCents: 2_000_000,
      description: 'Filme de 60 s, corte de 15 s e versão vertical para Reels', approvedOn: '2026-11-25',
      note: 'Aditivo: versão vertical para Reels', createdAt: '2026-11-25T15:00:00Z',
    },
    {
      id: 'b-inst-2', revision: 2, kind: 'APROVACAO', status: 'APROVADO', amountCents: 1_800_000,
      description: 'Filme de 60 s e corte de 15 s', approvedOn: '2026-11-05', note: null,
      createdAt: '2026-11-05T12:00:00Z',
    },
    {
      id: 'b-inst-1', revision: 1, kind: 'INICIAL', status: 'PROPOSTO', amountCents: 1_800_000,
      description: 'Filme de 60 s e corte de 15 s', approvedOn: null, note: null, createdAt: '2026-11-01T12:00:00Z',
    },
  ],
  'p-landing': [
    {
      id: 'b-land-1', revision: 1, kind: 'INICIAL', status: 'APROVADO', amountCents: 1_200_000,
      description: 'Landing page com formulário de leads e integração com o CRM', approvedOn: '2026-11-15',
      note: null, createdAt: '2026-11-15T12:00:00Z',
    },
  ],
};

/** Avaliações do app de demonstração (o painel do admin mostra média, distribuição e comentários). */
export const mockRatings: { userId: string; userName: string; clientName: string | null; score: number; comment: string | null; updatedAt: string }[] = [
  { userId: 'r-1', userName: 'Marina Costa', clientName: ACME.name, score: 5, comment: 'Aprovar pelo celular ficou muito mais rápido.', updatedAt: '2026-12-05T13:00:00Z' },
  { userId: 'r-2', userName: 'Paulo Reis', clientName: BETA.name, score: 4, comment: 'Gostei de comentar no ponto exato do vídeo.', updatedAt: '2026-11-28T18:30:00Z' },
  { userId: 'r-3', userName: 'Lia Andrade', clientName: ACME.name, score: 5, comment: null, updatedAt: '2026-11-20T09:10:00Z' },
];
