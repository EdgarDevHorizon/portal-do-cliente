package br.com.qwerty.portal.invitation;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.util.HexFormat;

/**
 * Codigo de convite: 25 simbolos aleatorios (~124 bits) de um alfabeto sem letras ambiguas
 * (sem 0/O, 1/I/L) e sem "_" ou "*", que o WhatsApp transforma em formatacao ao colar.
 * Mostrado em grupos de 5 (ABCDE-FGHJK-...). O banco guarda so o SHA-256 do codigo normalizado.
 */
final class InvitationTokens {

    private static final SecureRandom RANDOM = new SecureRandom();
    static final String ALPHABET = "23456789ABCDEFGHJKMNPQRSTUVWXYZ";
    static final int LENGTH = 25;
    private static final java.util.regex.Pattern CODE_IN_TEXT =
            java.util.regex.Pattern.compile("(?<![2-9A-Z])[2-9A-HJKMNP-Z]{5}(?:-?[2-9A-HJKMNP-Z]{5}){4}(?![2-9A-Z])");

    private InvitationTokens() {
    }

    static String newToken() {
        StringBuilder code = new StringBuilder(LENGTH + LENGTH / 5);
        for (int i = 0; i < LENGTH; i++) {
            if (i > 0 && i % 5 == 0) {
                code.append('-');
            }
            code.append(ALPHABET.charAt(RANDOM.nextInt(ALPHABET.length())));
        }
        return code.toString();
    }

    /**
     * Normaliza o que a pessoa colou: maiusculas e so os simbolos do alfabeto (some hifen, espaco,
     * quebra de linha, aspas, asteriscos). Null quando nao sobra um codigo do tamanho certo.
     */
    static String normalize(String input) {
        if (input == null) {
            return null;
        }
        // Mensagem inteira colada: pega o trecho com cara de codigo (5 grupos de 5, com ou sem hifen).
        java.util.regex.Matcher m = CODE_IN_TEXT.matcher(input.toUpperCase(java.util.Locale.ROOT));
        if (m.find()) {
            return m.group().replace("-", "");
        }
        StringBuilder out = new StringBuilder(LENGTH);
        for (char c : input.toUpperCase(java.util.Locale.ROOT).toCharArray()) {
            if (ALPHABET.indexOf(c) >= 0) {
                out.append(c);
            }
        }
        return out.length() == LENGTH ? out.toString() : null;
    }

    static String hash(String token) {
        try {
            byte[] digest = MessageDigest.getInstance("SHA-256").digest(token.getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(digest);
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("SHA-256 indisponivel", e);
        }
    }
}
