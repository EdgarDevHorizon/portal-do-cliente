import type { Me, ReviewComment } from '@/api/types';
import { canChangeCommentStatus, groupThreads, isChangeRequest, validateAnchor } from '@/domain/comments';
import { scrollToCenter, zoomIn, zoomOut } from '@/domain/zoom';

function comment(overrides: Partial<ReviewComment>): ReviewComment {
  return {
    id: 'c',
    versionId: 'v',
    parentId: null,
    authorId: 'u',
    authorName: 'Carla',
    body: 'texto',
    visibility: 'CLIENT',
    anchor: { type: 'NONE' },
    status: 'OPEN',
    createdAt: '2026-12-01T10:00:00Z',
    ...overrides,
  };
}

const me = (role: Me['role']): Me => ({
  id: 'u', email: 'x@x', fullName: 'X', role, client: null, canSeeAllProjects: role === 'ADMIN', projects: [],
});

describe('threads de comentários', () => {
  it('agrupa respostas sob o original, em ordem, e descarta resposta sem original', () => {
    const threads = groupThreads([
      comment({ id: 'a' }),
      comment({ id: 'r2', parentId: 'a', status: null, createdAt: '2026-12-01T12:00:00Z' }),
      comment({ id: 'b' }),
      comment({ id: 'r1', parentId: 'a', status: null, createdAt: '2026-12-01T11:00:00Z' }),
      comment({ id: 'orfa', parentId: 'sumiu', status: null }),
    ]);
    expect(threads.map((t) => t.root.id)).toEqual(['a', 'b']);
    expect(threads[0]?.replies.map((r) => r.id)).toEqual(['r1', 'r2']);
    expect(threads[1]?.replies).toEqual([]);
  });

  it('só o original visível ao cliente é pedido de ajuste', () => {
    expect(isChangeRequest(comment({}))).toBe(true);
    expect(isChangeRequest(comment({ parentId: 'a', status: null }))).toBe(false);
    expect(isChangeRequest(comment({ visibility: 'INTERNAL', status: null }))).toBe(false);
  });

  it('só a equipe muda status', () => {
    expect(canChangeCommentStatus(me('ADMIN'))).toBe(true);
    expect(canChangeCommentStatus(me('STAFF'))).toBe(true);
    expect(canChangeCommentStatus(me('CLIENT'))).toBe(false);
    expect(canChangeCommentStatus(null)).toBe(false);
  });
});

describe('validação da âncora (igual ao backend)', () => {
  const video = { mediaKind: 'VIDEO' as const, durationMs: 60_000 };
  const image = { mediaKind: 'IMAGE' as const, durationMs: null };

  it('timecode dentro da duração do vídeo', () => {
    expect(validateAnchor({ type: 'TIMECODE', timeMs: 60_000 }, video)).toBeNull();
    expect(validateAnchor({ type: 'TIMECODE', timeMs: 60_001 }, video)).toMatch(/duração/);
    expect(validateAnchor({ type: 'TIMECODE', timeMs: -1 }, video)).not.toBeNull();
    expect(validateAnchor({ type: 'TIMECODE', timeMs: 10, x: 0.2, y: 0.3 }, video)).toBeNull();
    expect(validateAnchor({ type: 'POINT', x: 0.5, y: 0.5 }, video)).not.toBeNull();
  });

  it('pin na imagem com x/y entre 0 e 1', () => {
    expect(validateAnchor({ type: 'POINT', x: 0, y: 1 }, image)).toBeNull();
    expect(validateAnchor({ type: 'POINT', x: 1.01, y: 0.5 }, image)).not.toBeNull();
    expect(validateAnchor({ type: 'POINT', x: 0.5, y: -0.1 }, image)).not.toBeNull();
    expect(validateAnchor({ type: 'REGION', x: 0.5, y: 0.5, w: 0.6, h: 0.1 }, image)).not.toBeNull();
    expect(validateAnchor({ type: 'TIMECODE', timeMs: 1 }, image)).not.toBeNull();
  });
});

describe('zoom da imagem', () => {
  it('sobe e desce pelos níveis sem passar dos limites', () => {
    expect(zoomIn(1)).toBe(1.5);
    expect(zoomIn(4)).toBe(4);
    expect(zoomOut(1.5)).toBe(1);
    expect(zoomOut(1)).toBe(1);
  });

  it('centraliza o ponto escolhido sem rolar para fora do conteúdo', () => {
    const viewport = { width: 300, height: 200 };
    const content = { width: 600, height: 400 };
    expect(scrollToCenter({ x: 0.5, y: 0.5 }, content, viewport)).toEqual({ x: 150, y: 100 });
    expect(scrollToCenter({ x: 0, y: 0 }, content, viewport)).toEqual({ x: 0, y: 0 });
    expect(scrollToCenter({ x: 1, y: 1 }, content, viewport)).toEqual({ x: 300, y: 200 });
  });
});
