package br.com.qwerty.portal.ai;

import org.springframework.http.HttpStatus;

import br.com.qwerty.portal.shared.error.ApiException;

/** IA sem provedor configurado (AI_PROVIDER=none): 503 ai_disabled. O app mostra um aviso amigavel. */
public class AiUnavailableException extends ApiException {

    public AiUnavailableException() {
        super(HttpStatus.SERVICE_UNAVAILABLE, "ai_disabled",
                "A IA nao esta configurada (defina AI_PROVIDER e a chave do provedor)");
    }
}
