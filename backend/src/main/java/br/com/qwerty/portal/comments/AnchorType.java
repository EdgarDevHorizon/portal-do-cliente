package br.com.qwerty.portal.comments;

public enum AnchorType {
    /** Comentario geral da versao. */
    NONE,
    /** Instante do video em ms (opcionalmente com x/y para marcar um ponto no frame). */
    TIMECODE,
    /** Ponto x/y numa imagem. */
    POINT,
    /** Regiao x/y/w/h numa imagem. */
    REGION
}
