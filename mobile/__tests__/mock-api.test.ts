import { ApiError } from '@/api/errors';
import { createMockApi } from '@/api/mock/mock-api';

/** O mock reproduz as regras do backend: estes testes garantem que os dois continuem coerentes. */
function apiAs(userId: string) {
  return createMockApi(() => `mock.${userId}`, 0);
}

async function expectError(promise: Promise<unknown>, status: number, code?: string) {
  await expect(promise).rejects.toBeInstanceOf(ApiError);
  await promise.catch((e: ApiError) => {
    expect(e.status).toBe(status);
    if (code) expect(e.code).toBe(code);
  });
}

describe('mock: visibilidade', () => {
  it('cliente não recebe nota interna nem rascunho', async () => {
    const client = apiAs('u-revisor');
    const comments = await client.listComments('v-filme-2');
    expect(comments.every((c) => c.visibility === 'CLIENT')).toBe(true);
    await expectError(client.getVersion('v-filme-3'), 404);
    const [filme] = await client.listDeliverables('p-institucional');
    expect(filme?.latestVersionId).toBeNull();
    const activity = await client.listActivity('p-institucional');
    expect(activity.map((a) => a.type)).not.toContain('version_uploaded');
  });

  it('equipe vê nota interna e rascunho', async () => {
    const staff = apiAs('u-staff');
    const comments = await staff.listComments('v-filme-2');
    expect(comments.some((c) => c.visibility === 'INTERNAL')).toBe(true);
    expect((await staff.getVersion('v-filme-3')).reviewStatus).toBe('DRAFT');
  });
});

describe('mock: comentários', () => {
  it('valida a âncora como o backend', async () => {
    const client = apiAs('u-revisor');
    await expectError(
      client.createComment('v-filme-2', { body: 'x', anchor: { type: 'TIMECODE', timeMs: 999_999 } }, 'k1'),
      400,
      'invalid_anchor',
    );
    await expectError(
      client.createComment('v-thumb-1', { body: 'x', anchor: { type: 'POINT', x: 2, y: 0 } }, 'k2'),
      400,
      'invalid_anchor',
    );
  });

  it('resposta entra na thread e resposta de resposta é recusada', async () => {
    const client = apiAs('u-revisor');
    const reply = await client.createComment('v-filme-2', { body: 'Concordo', parentId: 'cm-1' }, 'k3');
    expect(reply.parentId).toBe('cm-1');
    expect(reply.status).toBeNull();
    await expectError(client.createComment('v-filme-2', { body: 'x', parentId: reply.id }, 'k4'), 422, 'thread_depth');
    // nota interna nem existe para o cliente
    await expectError(client.createComment('v-filme-2', { body: 'x', parentId: 'cm-7' }, 'k5'), 404);
    await expectError(
      client.createComment('v-filme-2', { body: 'x', anchor: { type: 'NONE' }, visibility: 'INTERNAL' }, 'k6'),
      403,
    );
  });

  it('só a equipe muda status; quem inicia o ajuste assume', async () => {
    await expectError(apiAs('u-revisor').changeCommentStatus('cm-1', { status: 'RESOLVED' }), 403);
    await expectError(apiAs('u-revisor').changeCommentStatus('cm-7', { status: 'RESOLVED' }), 404);
    const staff = apiAs('u-staff');
    const updated = await staff.changeCommentStatus('cm-1', { status: 'IN_PROGRESS' });
    expect(updated.status).toBe('IN_PROGRESS');
    expect(updated.assigneeName).toBe('Bianca Lopes');
    await expectError(staff.changeCommentStatus('cm-6', { status: 'RESOLVED' }), 422, 'not_a_change_request');
  });
});

describe('mock: aprovação', () => {
  it('nota interna não conta como ajuste aberto e a mesma chave devolve o mesmo registro', async () => {
    const approver = apiAs('u-aprovador');
    const version = await approver.getVersion('v-filme-2');
    expect(version.openCommentsCount).toBe(2);
    await expectError(
      approver.decide('v-filme-2', { decision: 'APPROVED', acknowledgedOpenComments: false }, 'chave'),
      422,
      'open_comments_pending',
    );
    const first = await approver.decide('v-filme-2', { decision: 'APPROVED', acknowledgedOpenComments: true }, 'chave');
    const again = await approver.decide('v-filme-2', { decision: 'APPROVED', acknowledgedOpenComments: true }, 'chave');
    expect(again).toEqual(first);
    await expectError(
      approver.decide('v-filme-2', { decision: 'APPROVED', acknowledgedOpenComments: true }, 'outra'),
      409,
      'already_approved',
    );
  });

  it('quem não é o aprovador designado recebe 403', async () => {
    await expectError(
      apiAs('u-revisor').decide('v-filme-2', { decision: 'APPROVED', acknowledgedOpenComments: true }, 'k'),
      403,
      'not_approver',
    );
  });
});

describe('mock: download e IA (coerentes com o backend)', () => {
  it('download do arquivo final só depois da aprovação', async () => {
    const client = apiAs('u-aprovador');
    await expectError(client.getVersionDownload('v-filme-2'), 409, 'version_not_approved');
    const staff = apiAs('u-staff');
    const link = await staff.getVersionDownload('v-post-2');
    expect(link.url).toMatch(/^https?:/);
  });

  it('resumo com IA é só da equipe e o chat guarda histórico por usuário', async () => {
    await expectError(apiAs('u-aprovador').aiSummary('v-filme-2'), 403);
    const summary = await apiAs('u-staff').aiSummary('v-filme-2');
    expect(summary.commentCount).toBeGreaterThan(0);
    const client = apiAs('u-aprovador');
    const reply = await client.aiChat('p-institucional', 'Em que etapa está?');
    expect(reply.answer.role).toBe('ASSISTANT');
    expect(await client.aiChatHistory('p-institucional')).toHaveLength(2);
    expect(await apiAs('u-revisor').aiChatHistory('p-institucional')).toHaveLength(0);
    await expectError(client.aiChat('p-black-friday', 'x'), 404);
    await expectError(client.aiChat('p-institucional', 'a'.repeat(1001)), 400, 'message_too_long');
  });
});

describe('mock: painel e avaliação do app', () => {
  it('só o admin vê o painel; equipe e cliente recebem 404 como no backend', async () => {
    await expectError(apiAs('u-staff').adminMetrics(), 404);
    await expectError(apiAs('u-aprovador').adminMetrics(), 404);
    const m = await apiAs('u-admin').adminMetrics();
    expect(m).not.toHaveProperty('invoices');
    expect(m).not.toHaveProperty('payments');
    expect(Object.keys(m.rating.distribution)).toEqual(['1', '2', '3', '4', '5']);
  });

  it('cada usuário tem uma avaliação, que entra na média do painel', async () => {
    const api = createMockApi((() => {
      let token = 'mock.u-aprovador';
      return Object.assign(() => token, { set: (t: string) => (token = t) });
    })(), 0);
    expect((await api.myRating()).score).toBeNull();
    await expectError(api.rateApp({ score: 6 }), 400);
    await api.rateApp({ score: 4, comment: '  Muito bom  ' });
    const mine = await api.rateApp({ score: 5, comment: 'Excelente' });
    expect(mine).toMatchObject({ score: 5, comment: 'Excelente' });
    expect((await api.myRating()).score).toBe(5);
  });
});

describe('mock: cadastro de cliente, projeto e convite', () => {
  it('admin cria cliente e projeto, convida a aprovadora, ela aceita e entra já vendo o projeto', async () => {
    let token = 'mock.u-admin';
    const api = createMockApi(() => token, 0);

    const client = await api.createClient({ name: 'Padaria Sol' });
    const project = await api.createProject({ clientId: client.id, code: 'QW-PS-26', name: 'Site da padaria', serviceType: 'WEBSITE' });
    await expectError(api.createProject({ clientId: client.id, code: 'qw-ps-26', name: 'Outro', serviceType: 'APP' }), 409, 'code_in_use');
    await expectError(api.inviteClientUser(client.id, { email: 'ana@sol.com', approver: true }), 422, 'approver_requires_project');
    await expectError(api.inviteClientUser(client.id, { email: 'ana@sol.com', projectId: 'p-institucional' }), 422, 'invalid_project');

    const invite = await api.inviteClientUser(client.id, { email: 'Ana@Sol.com', projectId: project.id, approver: true });
    expect(invite.approver).toBe(true);

    token = '';
    await expectError(api.acceptInvitation({ token: 'errado', fullName: 'Ana', password: 'senha-boa-123' }), 404, 'invitation_invalid');
    const account = await api.acceptInvitation({ token: invite.acceptToken, fullName: 'Ana Sol', password: 'senha-boa-123' });
    expect(account.email).toBe('ana@sol.com');
    // O código só funciona uma vez.
    await expectError(api.acceptInvitation({ token: invite.acceptToken, fullName: 'Ana', password: 'senha-boa-123' }), 404);

    const login = await api.login('ana@sol.com', 'senha-boa-123');
    token = login.accessToken;
    const projects = await api.listProjects();
    expect(projects.map((p) => p.id)).toEqual([project.id]);
    const me = await api.me();
    expect(me.projects[0]).toMatchObject({ id: project.id, approver: true });

    // Cliente não cria projetos.
    await expectError(api.createProject({ clientId: client.id, code: 'X-1', name: 'X', serviceType: 'APP' }), 403);
  });
});

describe('mock: troca de senha', () => {
  it('exige a senha atual e passa a aceitar só a nova', async () => {
    let token = 'mock.u-revisor';
    const api = createMockApi(() => token, 0);
    await expectError(api.changePassword('errada', 'senha-nova-123'), 422, 'wrong_password');
    await expectError(api.changePassword('qwerty123', 'curta'), 400);
    await api.changePassword('qwerty123', 'senha-nova-123');
    token = '';
    await expectError(api.login('revisor@acme.com.br', 'qwerty123'), 401);
    expect((await api.login('revisor@acme.com.br', 'senha-nova-123')).accessToken).toBe('mock.u-revisor');
  });
});

describe('mock: excluir projeto', () => {
  it('só o admin exclui', async () => {
    let token = 'mock.u-aprovador';
    const api = createMockApi(() => token, 0);
    await expectError(api.deleteProject('p-black-friday'), 403);
    token = 'mock.u-admin';
    await api.deleteProject('p-black-friday');
    expect((await api.listProjects()).map((p) => p.id)).not.toContain('p-black-friday');
    await expectError(api.getProject('p-black-friday'), 404);
  });
});
