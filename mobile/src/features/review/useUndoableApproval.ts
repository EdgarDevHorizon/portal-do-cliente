import { useCallback, useEffect, useRef, useState } from 'react';

import { newIdempotencyKey } from '@/domain/ids';
import { APPROVAL_UNDO_WINDOW_MS } from '@/domain/approval';

export type ApprovalPhase = 'idle' | 'countdown' | 'submitting' | 'done' | 'error';

export type CommitApproval = (acknowledgedOpenComments: boolean, idempotencyKey: string) => Promise<void>;

/**
 * Aprovação com janela para desfazer: o pedido só vai ao servidor depois de `windowMs`.
 * "Desfazer" dentro da janela cancela sem deixar registro.
 * Se a tela for fechada durante a janela, a aprovação é enviada na hora (a intenção do usuário foi aprovar).
 */
export function useUndoableApproval(commit: CommitApproval, windowMs: number = APPROVAL_UNDO_WINDOW_MS) {
  const [phase, setPhase] = useState<ApprovalPhase>('idle');
  const [secondsLeft, setSecondsLeft] = useState(0);
  const [error, setError] = useState<unknown>(null);
  const timeoutRef = useRef<ReturnType<typeof setTimeout> | null>(null);
  const intervalRef = useRef<ReturnType<typeof setInterval> | null>(null);
  const pendingRef = useRef<{ acknowledged: boolean; key: string } | null>(null);
  const commitRef = useRef(commit);
  commitRef.current = commit;

  const clearTimers = useCallback(() => {
    if (timeoutRef.current) clearTimeout(timeoutRef.current);
    if (intervalRef.current) clearInterval(intervalRef.current);
    timeoutRef.current = null;
    intervalRef.current = null;
  }, []);

  const send = useCallback(async () => {
    const pending = pendingRef.current;
    if (!pending) return;
    pendingRef.current = null;
    clearTimers();
    setPhase('submitting');
    try {
      await commitRef.current(pending.acknowledged, pending.key);
      setPhase('done');
    } catch (e) {
      setError(e);
      setPhase('error');
    }
  }, [clearTimers]);

  const schedule = useCallback(
    (acknowledgedOpenComments: boolean) => {
      clearTimers();
      setError(null);
      // A mesma chave protege contra duplicidade se o envio for repetido.
      pendingRef.current = { acknowledged: acknowledgedOpenComments, key: newIdempotencyKey() };
      const startedAt = Date.now();
      setSecondsLeft(Math.ceil(windowMs / 1000));
      setPhase('countdown');
      intervalRef.current = setInterval(() => {
        setSecondsLeft(Math.max(0, Math.ceil((windowMs - (Date.now() - startedAt)) / 1000)));
      }, 250);
      timeoutRef.current = setTimeout(() => {
        void send();
      }, windowMs);
    },
    [clearTimers, send, windowMs],
  );

  const undo = useCallback(() => {
    pendingRef.current = null;
    clearTimers();
    setPhase('idle');
  }, [clearTimers]);

  const reset = useCallback(() => {
    setError(null);
    setPhase('idle');
  }, []);

  useEffect(
    () => () => {
      clearTimers();
      const pending = pendingRef.current;
      if (pending) {
        pendingRef.current = null;
        void commitRef.current(pending.acknowledged, pending.key).catch(() => undefined);
      }
    },
    [clearTimers],
  );

  return { phase, secondsLeft, error, schedule, undo, reset };
}
