function pad(value: number, size = 2): string {
  return String(Math.floor(value)).padStart(size, '0');
}

/** Formata ms como MM:SS ou HH:MM:SS (horas só quando necessário). */
export function formatTime(ms: number): string {
  const totalSeconds = Math.max(0, Math.floor(ms / 1000));
  const hours = Math.floor(totalSeconds / 3600);
  const minutes = Math.floor((totalSeconds % 3600) / 60);
  const seconds = totalSeconds % 60;
  return hours > 0 ? `${pad(hours)}:${pad(minutes)}:${pad(seconds)}` : `${pad(minutes)}:${pad(seconds)}`;
}

/** Timecode de edição HH:MM:SS:FF, usando o fps da versão. */
export function formatTimecode(ms: number, fps: number | null | undefined): string {
  const safeMs = Math.max(0, ms);
  const totalSeconds = Math.floor(safeMs / 1000);
  const hours = Math.floor(totalSeconds / 3600);
  const minutes = Math.floor((totalSeconds % 3600) / 60);
  const seconds = totalSeconds % 60;
  const base = `${pad(hours)}:${pad(minutes)}:${pad(seconds)}`;
  if (!fps || fps <= 0) {
    return base;
  }
  const frames = Math.floor(((safeMs % 1000) / 1000) * fps);
  return `${base}:${pad(frames)}`;
}

/** Posição (0 a 1) de um instante na timeline. */
export function timelineFraction(timeMs: number, durationMs: number): number {
  if (durationMs <= 0) {
    return 0;
  }
  return Math.min(1, Math.max(0, timeMs / durationMs));
}
