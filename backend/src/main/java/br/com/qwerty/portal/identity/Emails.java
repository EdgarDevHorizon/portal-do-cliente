package br.com.qwerty.portal.identity;

import java.util.Locale;

/** E-mails sao comparados e gravados sempre normalizados. */
public final class Emails {

    private Emails() {
    }

    public static String normalize(String email) {
        return email == null ? null : email.trim().toLowerCase(Locale.ROOT);
    }
}
