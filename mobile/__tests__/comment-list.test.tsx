import { fireEvent, render, screen } from '@testing-library/react-native';
import { Alert } from 'react-native';

import type { ReviewComment } from '@/api/types';
import { CommentList } from '@/features/review/CommentList';

const base: ReviewComment = {
  id: 'a', versionId: 'v', parentId: null, authorId: 'u', authorName: 'Carla', body: 'Trocar o logo',
  visibility: 'CLIENT', anchor: { type: 'TIMECODE', timeMs: 5_000 }, status: 'OPEN', createdAt: '2026-12-01T10:00:00Z',
};
const comments: ReviewComment[] = [
  base,
  { ...base, id: 'r', parentId: 'a', authorName: 'Bianca', body: 'Feito na v3', status: null },
  { ...base, id: 'n', authorName: 'Bianca', visibility: 'INTERNAL', status: null, body: 'Pedir vetor', anchor: { type: 'NONE' } },
];

describe('CommentList', () => {
  afterEach(() => jest.restoreAllMocks());

  it('mostra a resposta dentro da conversa e marca a nota interna', async () => {
    await render(<CommentList comments={comments} onSelect={jest.fn()} />);
    expect(screen.getByTestId('reply-r')).toBeOnTheScreen();
    expect(screen.getByText('Feito na v3')).toBeOnTheScreen();
    expect(screen.getByText('Nota interna')).toBeOnTheScreen();
    expect(screen.queryByRole('button', { name: /Mudar status/ })).toBeNull();
  });

  it('"Responder" envia o comentário original', async () => {
    const onReply = jest.fn();
    await render(<CommentList comments={comments} onSelect={jest.fn()} onReply={onReply} />);
    await fireEvent.press(screen.getByRole('button', { name: 'Responder ao comentário de Carla' }));
    expect(onReply).toHaveBeenCalledWith(expect.objectContaining({ id: 'a' }));
  });

  it('equipe muda o status só de pedido de ajuste', async () => {
    const onChangeStatus = jest.fn();
    const alert = jest.spyOn(Alert, 'alert').mockImplementation((_t, _m, buttons) => {
      buttons?.find((b) => b.text === 'Resolvido')?.onPress?.();
    });
    await render(<CommentList comments={comments} onSelect={jest.fn()} onChangeStatus={onChangeStatus} />);
    // Um botão só: a nota interna não é pedido de ajuste.
    expect(screen.getAllByRole('button', { name: /Mudar status/ })).toHaveLength(1);
    await fireEvent.press(screen.getByRole('button', { name: /Mudar status/ }));
    expect(alert).toHaveBeenCalled();
    expect(onChangeStatus).toHaveBeenCalledWith(expect.objectContaining({ id: 'a' }), 'RESOLVED');
  });
});
