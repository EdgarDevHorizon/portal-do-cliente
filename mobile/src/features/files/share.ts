import { Directory, File, Paths } from 'expo-file-system';
import * as Sharing from 'expo-sharing';

import type { DownloadLink } from '@/api/types';

/** Nome seguro para o arquivo no cache (sem barras nem caracteres especiais). */
export function safeFileName(name: string): string {
  const cleaned = name.replace(/[^\w.\- ]+/g, '_').trim();
  return cleaned.length > 0 ? cleaned.slice(-120) : 'arquivo';
}

const MIME_BY_EXTENSION: Record<string, string> = {
  pdf: 'application/pdf',
  mp4: 'video/mp4',
  mov: 'video/quicktime',
  webm: 'video/webm',
  png: 'image/png',
  jpg: 'image/jpeg',
  jpeg: 'image/jpeg',
  webp: 'image/webp',
};

export function mimeFromFilename(name: string): string | undefined {
  const ext = name.split('.').pop()?.toLowerCase() ?? '';
  return MIME_BY_EXTENSION[ext];
}

/**
 * Baixa o arquivo da URL assinada (gerada pelo servidor depois da checagem de permissão) para o cache
 * do app e abre a folha de compartilhamento (salvar em Arquivos, enviar etc.).
 */
export async function downloadAndShare(link: DownloadLink): Promise<void> {
  const mimeType = mimeFromFilename(link.filename);
  const directory = new Directory(Paths.cache, 'downloads');
  if (!directory.exists) {
    directory.create({ intermediates: true });
  }
  const target = new File(directory, safeFileName(link.filename));
  if (target.exists) {
    target.delete();
  }
  const file = await File.downloadFileAsync(link.url, target, { idempotent: true });
  if (await Sharing.isAvailableAsync()) {
    await Sharing.shareAsync(file.uri, {
      mimeType,
      UTI: mimeType === 'application/pdf' ? 'com.adobe.pdf' : undefined,
      dialogTitle: link.filename,
    });
  }
}
