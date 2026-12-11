package br.com.qwerty.portal.stage;

/** Rotulos em portugues usados nos textos do feed. */
final class StageLabels {

    private StageLabels() {
    }

    static String of(StageStatus status) {
        return switch (status) {
            case PENDING -> "a fazer";
            case IN_PROGRESS -> "em andamento";
            case WAITING_CLIENT -> "aguardando o cliente";
            case DONE -> "concluída";
            case BLOCKED -> "bloqueada";
        };
    }
}
