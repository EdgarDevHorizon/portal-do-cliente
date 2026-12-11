package br.com.qwerty.portal.storage;

import java.io.IOException;
import java.io.InputStream;
import java.time.Duration;

/**
 * Armazenamento de arquivos de entregaveis (imagem, PDF e, no modo local, video).
 * Implementacoes: disco local (dev) e, no futuro, storage de objetos (R2/S3).
 * Chaves sao geradas pelo servidor e comecam por clients/{clientId}/...; nunca use nome de arquivo do usuario.
 */
public interface StorageProvider {

    String name();

    /** Grava o conteudo sem sobrescrever (versoes sao imutaveis) e calcula o SHA-256 no caminho. */
    StoredObject put(String key, InputStream content) throws IOException;

    /** URL temporaria para leitura. O tipo de conteudo faz parte da assinatura. */
    SignedUrl signedUrl(String key, String contentType, Duration ttl);

    /** Remove um arquivo gravado (usado so para limpar upload cuja transacao falhou). */
    void delete(String key);
}
