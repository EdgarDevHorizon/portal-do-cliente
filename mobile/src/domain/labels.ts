import type {
  CommentStatus,
  DeliverableReviewStatus,
  MediaKind,
  ProjectStatus,
  ServiceType,
  StageStatus,
  VersionReviewStatus,
} from '@/api/types';

export type Tone = 'neutral' | 'info' | 'success' | 'warning' | 'danger' | 'brand';

export interface StatusLabel {
  label: string;
  tone: Tone;
}

export const PROJECT_STATUS: Record<ProjectStatus, StatusLabel> = {
  PLANNING: { label: 'Planejamento', tone: 'neutral' },
  IN_PROGRESS: { label: 'Em andamento', tone: 'info' },
  IN_REVIEW: { label: 'Em revisão', tone: 'brand' },
  ON_HOLD: { label: 'Pausado', tone: 'warning' },
  COMPLETED: { label: 'Concluído', tone: 'success' },
  CANCELED: { label: 'Cancelado', tone: 'danger' },
};

export const STAGE_STATUS: Record<StageStatus, StatusLabel> = {
  PENDING: { label: 'A fazer', tone: 'neutral' },
  IN_PROGRESS: { label: 'Em andamento', tone: 'info' },
  WAITING_CLIENT: { label: 'Aguardando você', tone: 'brand' },
  DONE: { label: 'Concluída', tone: 'success' },
  BLOCKED: { label: 'Bloqueada', tone: 'danger' },
};

export const DELIVERABLE_STATUS: Record<DeliverableReviewStatus, StatusLabel> = {
  AWAITING_UPLOAD: { label: 'Aguardando envio', tone: 'neutral' },
  IN_REVIEW: { label: 'Aguardando revisão', tone: 'brand' },
  CHANGES_REQUESTED: { label: 'Ajustes pedidos', tone: 'warning' },
  APPROVED: { label: 'Aprovado', tone: 'success' },
};

export const VERSION_STATUS: Record<VersionReviewStatus, StatusLabel> = {
  DRAFT: { label: 'Rascunho', tone: 'neutral' },
  IN_REVIEW: { label: 'Em revisão', tone: 'brand' },
  CHANGES_REQUESTED: { label: 'Ajustes pedidos', tone: 'warning' },
  APPROVED: { label: 'Aprovada', tone: 'success' },
  SUPERSEDED: { label: 'Substituída', tone: 'neutral' },
};

export const COMMENT_STATUS: Record<CommentStatus, StatusLabel> = {
  OPEN: { label: 'Aberto', tone: 'warning' },
  IN_PROGRESS: { label: 'Em ajuste', tone: 'info' },
  RESOLVED: { label: 'Resolvido', tone: 'success' },
  WONT_FIX: { label: 'Não será feito', tone: 'neutral' },
};

export const SERVICE_TYPE: Record<ServiceType, string> = {
  VIDEO: 'Vídeo',
  WEBSITE: 'Site',
  APP: 'App',
  MARKETING: 'Marketing',
  AI_CHATBOT: 'Chatbot com IA',
  OTHER: 'Outro',
};

export const MEDIA_KIND: Record<MediaKind, string> = {
  VIDEO: 'Vídeo',
  IMAGE: 'Imagem',
  PDF: 'PDF',
};
