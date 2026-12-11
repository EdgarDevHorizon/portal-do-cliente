import { parseDateInput } from './parse';

/**
 * Código sugerido a partir do nome: "QW-" + iniciais das palavras (até 4) + "-" + ano com 2 dígitos.
 * Ex.: "Vídeo institucional 60s" em 2026 → "QW-VI6-26". O admin pode editar.
 */
export function suggestProjectCode(name: string, year: number): string {
  const words = name
    .normalize('NFD')
    .replace(/[̀-ͯ]/g, '')
    .toUpperCase()
    .split(/[^A-Z0-9]+/)
    .filter(Boolean);
  const initials = words.slice(0, 4).map((w) => w[0]).join('') || 'PRJ';
  return `QW-${initials}-${String(year).slice(-2)}`;
}

/** Código válido para o backend: letras, números e hífen, até 40 caracteres. */
export function isValidProjectCode(code: string): boolean {
  return /^[A-Za-z0-9-]{1,40}$/.test(code.trim());
}

export interface ProjectDraft {
  clientId: string | null;
  newClientName: string;
  creatingClient: boolean;
  name: string;
  code: string;
  startDate: string;
  dueDate: string;
}

/** Primeira pendência do formulário de novo projeto, ou null se está tudo certo. */
export function validateProjectDraft(d: ProjectDraft): string | null {
  if (d.creatingClient ? !d.newClientName.trim() : !d.clientId) {
    return d.creatingClient ? 'Informe o nome do cliente novo.' : 'Escolha o cliente.';
  }
  if (!d.name.trim()) return 'Dê um nome ao projeto.';
  if (d.name.trim().length > 200) return 'O nome do projeto passou de 200 caracteres.';
  if (!isValidProjectCode(d.code)) return 'O código aceita só letras, números e hífen (até 40).';
  const start = d.startDate.trim() ? parseDateInput(d.startDate) : null;
  const due = d.dueDate.trim() ? parseDateInput(d.dueDate) : null;
  if (d.startDate.trim() && !start) return 'Data de início inválida. Use DD/MM/AAAA.';
  if (d.dueDate.trim() && !due) return 'Prazo inválido. Use DD/MM/AAAA.';
  if (start && due && due < start) return 'O prazo não pode ser antes do início.';
  return null;
}

/** Mensagem pronta para mandar por WhatsApp com o código do convite. */
export function inviteMessage(opts: { projectName: string; email: string; token: string; approver: boolean }): string {
  return [
    `Olá! Você foi convidado(a) para acompanhar o projeto "${opts.projectName}" no Portal do Cliente QWERTY${opts.approver ? ' como aprovador(a)' : ''}.`,
    '',
    '1. Abra o app QWERTY Portal e toque em "Tenho um convite".',
    '2. Copie e cole o código abaixo:',
    '',
    opts.token,
    '',
    `3. Crie sua senha. Seu login é ${opts.email}.`,
    '',
    'O código vale por 7 dias e só pode ser usado uma vez.',
  ].join('\n');
}

/** Código de convite dentro de um texto colado (5 grupos de 5, com ou sem hífen). */
// Sem lookbehind (nem todo motor JS do celular suporta): o grupo 1 guarda o código.
const CODE_IN_TEXT = /(?:^|[^2-9A-Z])([2-9A-HJKMNP-Z]{5}(?:-?[2-9A-HJKMNP-Z]{5}){4})(?![2-9A-Z])/;

/**
 * Se a pessoa colou a mensagem inteira do WhatsApp, devolve só o código (em maiúsculas e com hífens).
 * Sem código reconhecível, devolve o texto como veio (o servidor dá a palavra final).
 */
export function extractInviteCode(text: string): string {
  const match = CODE_IN_TEXT.exec(text.toUpperCase());
  if (!match) return text;
  const raw = match[1]!.replace(/-/g, '');
  return raw.match(/.{5}/g)!.join('-');
}
