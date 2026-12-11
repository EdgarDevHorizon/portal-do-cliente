import { extractInviteCode, inviteMessage, isValidProjectCode, suggestProjectCode, validateProjectDraft } from '@/domain/projects';

const base = {
  clientId: 'c-1',
  newClientName: '',
  creatingClient: false,
  name: 'Site novo',
  code: 'QW-SN-26',
  startDate: '',
  dueDate: '',
};

describe('novo projeto', () => {
  it('sugere o código pelas iniciais, sem acento, com o ano', () => {
    expect(suggestProjectCode('Vídeo institucional 60s', 2026)).toBe('QW-VI6-26');
    expect(suggestProjectCode('  ', 2027)).toBe('QW-PRJ-27');
    expect(isValidProjectCode(suggestProjectCode('Ação de Natal & Ano-Novo', 2026))).toBe(true);
  });

  it('valida cliente, nome, código e datas', () => {
    expect(validateProjectDraft(base)).toBeNull();
    expect(validateProjectDraft({ ...base, clientId: null })).toBe('Escolha o cliente.');
    expect(validateProjectDraft({ ...base, clientId: null, creatingClient: true })).toBe('Informe o nome do cliente novo.');
    expect(validateProjectDraft({ ...base, clientId: null, creatingClient: true, newClientName: 'Padaria Sol' })).toBeNull();
    expect(validateProjectDraft({ ...base, name: ' ' })).toBe('Dê um nome ao projeto.');
    expect(validateProjectDraft({ ...base, code: 'QW 1' })).toMatch(/código/);
    expect(validateProjectDraft({ ...base, startDate: '31/02/2026' })).toMatch(/início inválida/);
    expect(validateProjectDraft({ ...base, startDate: '10/03/2026', dueDate: '01/03/2026' })).toMatch(/antes do início/);
    expect(validateProjectDraft({ ...base, startDate: '01/03/2026', dueDate: '30/04/2026' })).toBeNull();
  });

  it('monta a mensagem do convite com código e e-mail', () => {
    const msg = inviteMessage({ projectName: 'Site novo', email: 'ana@cliente.com', token: 'abc123', approver: true });
    expect(msg).toContain('abc123');
    expect(msg).toContain('ana@cliente.com');
    expect(msg).toContain('como aprovador(a)');
    expect(msg).toContain('Tenho um convite');
  });
});

describe('código do convite colado', () => {
  it('acha o código no meio da mensagem inteira do WhatsApp', () => {
    const msg = inviteMessage({ projectName: 'Site', email: 'ana@x.com', token: 'K7PXM-3QHTZ-WN8RA-5JDVE-2GCYF', approver: false });
    expect(extractInviteCode(msg)).toBe('K7PXM-3QHTZ-WN8RA-5JDVE-2GCYF');
    expect(extractInviteCode(' k7pxm3qhtzwn8ra5jdve2gcyf \n')).toBe('K7PXM-3QHTZ-WN8RA-5JDVE-2GCYF');
    expect(extractInviteCode('abc')).toBe('abc');
  });
});
