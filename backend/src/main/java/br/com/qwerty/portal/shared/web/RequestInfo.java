package br.com.qwerty.portal.shared.web;

import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;

import jakarta.servlet.http.HttpServletRequest;

/** Dados da requisicao HTTP atual usados na trilha de auditoria. Fora de uma requisicao, tudo e null. */
public record RequestInfo(String ip, String userAgent, String requestId) {

    private static final int MAX_USER_AGENT = 500;

    public static RequestInfo current() {
        if (!(RequestContextHolder.getRequestAttributes() instanceof ServletRequestAttributes attrs)) {
            return new RequestInfo(null, null, null);
        }
        HttpServletRequest request = attrs.getRequest();
        String ua = request.getHeader("User-Agent");
        if (ua != null && ua.length() > MAX_USER_AGENT) {
            ua = ua.substring(0, MAX_USER_AGENT);
        }
        return new RequestInfo(request.getRemoteAddr(), ua, request.getHeader("X-Request-Id"));
    }
}
