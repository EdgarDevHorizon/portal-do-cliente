import type { Anchor, CommentStatus, Me, MediaKind, ReviewComment } from '@/api/types';

/** Comentário original e as respostas (threads de 1 nível), na ordem em que chegaram. */
export interface CommentThread {
  root: ReviewComment;
  replies: ReviewComment[];
}

/**
 * Agrupa a lista plana da API em threads. Respostas cujo comentário original não veio
 * (ex.: removido) são descartadas, para nunca exibir resposta solta.
 */
export function groupThreads(comments: ReviewComment[]): CommentThread[] {
  const threads = new Map<string, CommentThread>();
  for (const c of comments) {
    if (c.parentId === null) {
      threads.set(c.id, { root: c, replies: [] });
    }
  }
  for (const c of comments) {
    if (c.parentId !== null) {
      threads.get(c.parentId)?.replies.push(c);
    }
  }
  for (const t of threads.values()) {
    t.replies.sort((a, b) => a.createdAt.localeCompare(b.createdAt));
  }
  return [...threads.values()];
}

/** Pedido de ajuste = comentário original visível ao cliente (é o único que tem status). */
export function isChangeRequest(comment: ReviewComment): boolean {
  return comment.parentId === null && comment.status !== null;
}

/** Só a equipe (admin e staff) muda status e responsável do ajuste. */
export function canChangeCommentStatus(user: Me | null): boolean {
  return user?.role === 'ADMIN' || user?.role === 'STAFF';
}

/** Só a equipe escreve notas internas. */
export function canWriteInternalNote(user: Me | null): boolean {
  return canChangeCommentStatus(user);
}

/** Status oferecidos à equipe na ordem do fluxo. */
export const STATUS_FLOW: CommentStatus[] = ['OPEN', 'IN_PROGRESS', 'RESOLVED'];

export function isOpenStatus(status: CommentStatus | null): boolean {
  return status === 'OPEN' || status === 'IN_PROGRESS';
}

/**
 * Mesma validação de âncora do backend: vídeo aceita NONE ou TIMECODE dentro da duração
 * (com x/y opcional); imagem aceita NONE, POINT ou REGION com coordenadas de 0 a 1.
 * Devolve a mensagem de erro, ou null se a âncora é válida.
 */
export function validateAnchor(
  anchor: Anchor,
  media: { mediaKind: MediaKind; durationMs: number | null },
): string | null {
  const unit = (v: number | null | undefined) => v === undefined || v === null || (v >= 0 && v <= 1);
  switch (anchor.type) {
    case 'NONE':
      return null;
    case 'TIMECODE': {
      if (media.mediaKind !== 'VIDEO') return 'Timecode só vale para vídeo';
      const t = anchor.timeMs;
      if (typeof t !== 'number' || t < 0) return 'Timecode inválido';
      const end = anchor.timeEndMs ?? t;
      if (end < t) return 'Fim antes do início';
      if (media.durationMs !== null && end > media.durationMs) return 'O timecode passa da duração do vídeo';
      if ((anchor.x == null) !== (anchor.y == null)) return 'Informe x e y juntos';
      return unit(anchor.x) && unit(anchor.y) ? null : 'Coordenadas fora da imagem';
    }
    case 'POINT':
    case 'REGION': {
      if (media.mediaKind === 'VIDEO') return 'No vídeo, use timecode';
      if (anchor.x == null || anchor.y == null || !unit(anchor.x) || !unit(anchor.y)) {
        return 'Coordenadas fora da imagem';
      }
      if (anchor.type === 'REGION') {
        const { w, h } = anchor;
        if (w == null || h == null || w <= 0 || h <= 0 || anchor.x + w > 1 || anchor.y + h > 1) {
          return 'A região precisa caber na imagem';
        }
      }
      return null;
    }
    default:
      return 'Tipo de âncora inválido';
  }
}
