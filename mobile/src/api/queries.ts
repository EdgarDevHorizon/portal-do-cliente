import { QueryClient, useMutation, useQuery, useQueryClient } from '@tanstack/react-query';

import { newIdempotencyKey } from '@/domain/ids';

import { ApiError } from './errors';
import { api } from './index';
import type { AcceptInvitation, AiChatMessage, BudgetChange, NewClient, NewClientInvitation, NewProject, RateApp, CommentStatusChange, DecisionRequest, NewComment } from './types';

export function createQueryClient(): QueryClient {
  return new QueryClient({
    defaultOptions: {
      queries: {
        staleTime: 30_000,
        // Não insiste em erros de permissão ou recurso inexistente.
        retry: (failureCount, error) =>
          !(error instanceof ApiError && [401, 403, 404].includes(error.status)) && failureCount < 2,
      },
    },
  });
}

export const queryKeys = {
  projects: ['projects'] as const,
  project: (id: string) => ['projects', id] as const,
  members: (id: string) => ['projects', id, 'members'] as const,
  stages: (id: string) => ['projects', id, 'stages'] as const,
  deliverables: (id: string) => ['projects', id, 'deliverables'] as const,
  activity: (id: string) => ['projects', id, 'activity'] as const,
  version: (id: string) => ['versions', id] as const,
  playback: (id: string) => ['versions', id, 'playback'] as const,
  comments: (id: string) => ['versions', id, 'comments'] as const,
  aiStatus: ['ai', 'status'] as const,
  aiChat: (projectId: string) => ['ai', 'chat', projectId] as const,
  clients: ['clients'] as const,
  budgets: ['budgets'] as const,
  budget: (projectId: string) => ['budgets', projectId] as const,
  adminMetrics: ['admin', 'metrics'] as const,
  myRating: ['app-rating'] as const,
};

export const useProjects = () => useQuery({ queryKey: queryKeys.projects, queryFn: api.listProjects });

export const useProject = (id: string) =>
  useQuery({ queryKey: queryKeys.project(id), queryFn: () => api.getProject(id) });

export const useProjectMembers = (id: string, enabled = true) =>
  useQuery({ queryKey: queryKeys.members(id), queryFn: () => api.listProjectMembers(id), enabled });

export const useStages = (id: string) =>
  useQuery({ queryKey: queryKeys.stages(id), queryFn: () => api.listStages(id) });

export const useDeliverables = (id: string) =>
  useQuery({ queryKey: queryKeys.deliverables(id), queryFn: () => api.listDeliverables(id) });

export const useActivity = (id: string) =>
  useQuery({ queryKey: queryKeys.activity(id), queryFn: () => api.listActivity(id) });

export const useVersion = (id: string) =>
  useQuery({ queryKey: queryKeys.version(id), queryFn: () => api.getVersion(id) });

export const usePlayback = (id: string) =>
  // A URL assinada expira: não reaproveitar por muito tempo.
  useQuery({ queryKey: queryKeys.playback(id), queryFn: () => api.getPlayback(id), staleTime: 5 * 60_000 });

export const useComments = (id: string) =>
  useQuery({ queryKey: queryKeys.comments(id), queryFn: () => api.listComments(id) });

export const useAiStatus = () => useQuery({ queryKey: queryKeys.aiStatus, queryFn: api.aiStatus, retry: false });

export function useCreateComment(versionId: string) {
  const client = useQueryClient();
  return useMutation({
    mutationFn: (comment: NewComment) => api.createComment(versionId, comment, newIdempotencyKey()),
    onSuccess: () => {
      void client.invalidateQueries({ queryKey: queryKeys.comments(versionId) });
      void client.invalidateQueries({ queryKey: queryKeys.version(versionId) });
    },
  });
}

/** Status e responsável do ajuste (só equipe). Atualiza a lista e a contagem de ajustes abertos. */
export function useChangeCommentStatus(versionId: string) {
  const client = useQueryClient();
  return useMutation({
    mutationFn: ({ commentId, change }: { commentId: string; change: CommentStatusChange }) =>
      api.changeCommentStatus(commentId, change),
    onSuccess: () => {
      void client.invalidateQueries({ queryKey: queryKeys.comments(versionId) });
      void client.invalidateQueries({ queryKey: queryKeys.version(versionId) });
    },
  });
}

export function useDecision(versionId: string, projectId: string | undefined) {
  const client = useQueryClient();
  return useMutation({
    mutationFn: ({ request, idempotencyKey }: { request: DecisionRequest; idempotencyKey: string }) =>
      api.decide(versionId, request, idempotencyKey),
    onSettled: () => {
      void client.invalidateQueries({ queryKey: queryKeys.version(versionId) });
      if (projectId) {
        void client.invalidateQueries({ queryKey: queryKeys.deliverables(projectId) });
        void client.invalidateQueries({ queryKey: queryKeys.activity(projectId) });
      }
    },
  });
}

/** Orçamento do projeto (null = sem orçamento). Só habilite para ADMIN e CLIENT (STAFF recebe 404). */
export const useBudget = (projectId: string | null, enabled = true) =>
  useQuery({
    queryKey: queryKeys.budget(projectId ?? ''),
    queryFn: () => api.getBudget(projectId ?? ''),
    enabled: enabled && projectId !== null,
  });

/** Grava uma nova revisão do orçamento (só admin). */
export function useSaveBudget(projectId: string) {
  const client = useQueryClient();
  return useMutation({
    mutationFn: (change: BudgetChange) => api.saveBudget(projectId, change),
    onSuccess: (budget) => client.setQueryData(queryKeys.budget(projectId), budget),
    onSettled: () => void client.invalidateQueries({ queryKey: queryKeys.budget(projectId) }),
  });
}

export const useClients = (enabled = true) =>
  useQuery({ queryKey: queryKeys.clients, queryFn: api.listClients, enabled });

export const useAiChatHistory = (projectId: string | null) =>
  useQuery({
    queryKey: queryKeys.aiChat(projectId ?? ''),
    queryFn: () => api.aiChatHistory(projectId ?? ''),
    enabled: projectId !== null,
  });

export function useAiChat(projectId: string) {
  const client = useQueryClient();
  return useMutation({
    mutationFn: (message: string) => api.aiChat(projectId, message),
    onSuccess: (reply) => {
      client.setQueryData<AiChatMessage[]>(queryKeys.aiChat(projectId), (old) => [
        ...(old ?? []),
        reply.question,
        reply.answer,
      ]);
    },
  });
}

export function useAiSummary(versionId: string) {
  return useMutation({ mutationFn: () => api.aiSummary(versionId) });
}

/** Painel de rendimentos (só ADMIN). */
export const useAdminMetrics = (enabled = true) =>
  useQuery({ queryKey: queryKeys.adminMetrics, queryFn: api.adminMetrics, enabled });

export const useMyRating = () => useQuery({ queryKey: queryKeys.myRating, queryFn: api.myRating });

export function useRateApp() {
  const client = useQueryClient();
  return useMutation({
    mutationFn: (rating: RateApp) => api.rateApp(rating),
    onSuccess: (mine) => {
      client.setQueryData(queryKeys.myRating, mine);
      void client.invalidateQueries({ queryKey: queryKeys.adminMetrics });
    },
  });
}

export function useCreateClient() {
  const client = useQueryClient();
  return useMutation({
    mutationFn: (input: NewClient) => api.createClient(input),
    onSuccess: () => void client.invalidateQueries({ queryKey: queryKeys.clients }),
  });
}

export function useCreateProject() {
  const client = useQueryClient();
  return useMutation({
    mutationFn: (input: NewProject) => api.createProject(input),
    onSuccess: () => {
      void client.invalidateQueries({ queryKey: queryKeys.projects });
      void client.invalidateQueries({ queryKey: queryKeys.adminMetrics });
    },
  });
}

export function useInviteClientUser(projectId: string) {
  const client = useQueryClient();
  return useMutation({
    mutationFn: ({ clientId, invitation }: { clientId: string; invitation: NewClientInvitation }) =>
      api.inviteClientUser(clientId, invitation),
    onSuccess: () => void client.invalidateQueries({ queryKey: queryKeys.members(projectId) }),
  });
}

export function useAcceptInvitation() {
  return useMutation({ mutationFn: (input: AcceptInvitation) => api.acceptInvitation(input) });
}

export function useChangePassword() {
  return useMutation({
    mutationFn: ({ currentPassword, newPassword }: { currentPassword: string; newPassword: string }) =>
      api.changePassword(currentPassword, newPassword),
  });
}

export function useDeleteProject() {
  const client = useQueryClient();
  return useMutation({
    mutationFn: (projectId: string) => api.deleteProject(projectId),
    onSuccess: (_r, projectId) => {
      client.removeQueries({ queryKey: queryKeys.project(projectId) });
      void client.invalidateQueries({ queryKey: queryKeys.projects });
      void client.invalidateQueries({ queryKey: queryKeys.adminMetrics });
    },
  });
}
