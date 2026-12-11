import { ApiError } from './errors';
import type { HttpClient } from './http';
import type { PortalApi } from './portal-api';

/** Implementação real: chama o backend Spring Boot em /api/v1. */
export function createHttpApi(http: HttpClient): PortalApi {
  return {
    login: (email, password) =>
      http.request('/auth/login', { method: 'POST', body: { email, password }, anonymous: true }),
    me: () => http.request('/me'),

    listProjects: () => http.request('/projects'),
    getProject: (id) => http.request(`/projects/${encodeURIComponent(id)}`),
    listProjectMembers: (id) => http.request(`/projects/${encodeURIComponent(id)}/members`),
    listStages: (id) => http.request(`/projects/${encodeURIComponent(id)}/stages`),
    listDeliverables: (id) => http.request(`/projects/${encodeURIComponent(id)}/deliverables`),
    listActivity: (id) => http.request(`/projects/${encodeURIComponent(id)}/activity?limit=30`),
    getBudget: async (id) => {
      try {
        return await http.request(`/projects/${encodeURIComponent(id)}/budget`);
      } catch (e) {
        // Projeto visível, mas sem orçamento: não é erro para a tela.
        if (e instanceof ApiError && e.code === 'budget_not_found') return null;
        throw e;
      }
    },
    saveBudget: (id, change) =>
      http.request(`/projects/${encodeURIComponent(id)}/budget`, { method: 'PUT', body: change }),

    getVersion: (id) => http.request(`/versions/${encodeURIComponent(id)}`),
    getPlayback: (id) => http.request(`/versions/${encodeURIComponent(id)}/playback`),
    listComments: (id) => http.request(`/versions/${encodeURIComponent(id)}/comments`),
    createComment: (id, comment, idempotencyKey) =>
      http.request(`/versions/${encodeURIComponent(id)}/comments`, {
        method: 'POST',
        body: { ...comment, visibility: comment.visibility ?? 'CLIENT' },
        headers: { 'Idempotency-Key': idempotencyKey },
      }),
    changeCommentStatus: (commentId, change) =>
      http.request(`/comments/${encodeURIComponent(commentId)}/status`, { method: 'PATCH', body: change }),
    decide: (id, decision, idempotencyKey) =>
      http.request(`/versions/${encodeURIComponent(id)}/decision`, {
        method: 'POST',
        body: decision,
        headers: { 'Idempotency-Key': idempotencyKey },
      }),

    getVersionDownload: (id) => http.request(`/versions/${encodeURIComponent(id)}/download`),

    listClients: () => http.request('/clients'),

    aiStatus: () => http.request('/ai/status'),
    aiSummary: (versionId) => http.request(`/versions/${encodeURIComponent(versionId)}/ai/summary`, { method: 'POST' }),
    aiChat: (projectId, message) =>
      http.request(`/projects/${encodeURIComponent(projectId)}/ai/chat`, { method: 'POST', body: { message } }),
    aiChatHistory: (projectId) => http.request(`/projects/${encodeURIComponent(projectId)}/ai/chat`),

    adminMetrics: () => http.request('/admin/metrics'),
    myRating: () => http.request('/app-rating'),
    rateApp: (rating) => http.request('/app-rating', { method: 'PUT', body: rating }),

    createClient: (client) => http.request('/clients', { method: 'POST', body: client }),
    createProject: (project) => http.request('/projects', { method: 'POST', body: project }),
    inviteClientUser: (clientId, invitation) =>
      http.request(`/clients/${encodeURIComponent(clientId)}/invitations`, { method: 'POST', body: invitation }),
    deleteProject: (id) => http.request(`/projects/${encodeURIComponent(id)}`, { method: 'DELETE' }),
    changePassword: (currentPassword, newPassword) =>
      http.request('/me/password', { method: 'POST', body: { currentPassword, newPassword } }),
    acceptInvitation: (input) => http.request('/invitations/accept', { method: 'POST', body: input, anonymous: true }),
  };
}
