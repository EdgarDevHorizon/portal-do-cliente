package br.com.qwerty.portal.storage;

/** Arquivo gravado: chave no provedor, tamanho real e SHA-256 calculado durante a gravacao. */
public record StoredObject(String key, long sizeBytes, String sha256) {
}
