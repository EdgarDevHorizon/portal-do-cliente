package br.com.qwerty.portal.comments;

/**
 * Ancora de um comentario. Tempo em milissegundos; coordenadas normalizadas de 0 a 1
 * em relacao as dimensoes originais do arquivo (resistem a zoom e a telas diferentes).
 */
public record Anchor(AnchorType type, Long timeMs, Long timeEndMs, Double x, Double y, Double w, Double h) {

    public Anchor {
        if (type == null) {
            throw new IllegalArgumentException("Tipo de ancora obrigatorio");
        }
        switch (type) {
            case NONE -> {
                if (timeMs != null || x != null || y != null || w != null || h != null) {
                    throw new IllegalArgumentException("Ancora NONE nao aceita tempo nem coordenadas");
                }
            }
            case TIMECODE -> {
                if (timeMs == null || timeMs < 0) {
                    throw new IllegalArgumentException("TIMECODE exige timeMs >= 0");
                }
                if (timeEndMs != null && timeEndMs < timeMs) {
                    throw new IllegalArgumentException("timeEndMs nao pode ser anterior a timeMs");
                }
                if ((x == null) != (y == null)) {
                    throw new IllegalArgumentException("Informe x e y juntos");
                }
                requireUnit("x", x);
                requireUnit("y", y);
            }
            case POINT, REGION -> {
                if (x == null || y == null) {
                    throw new IllegalArgumentException(type + " exige x e y");
                }
                requireUnit("x", x);
                requireUnit("y", y);
                if (type == AnchorType.REGION) {
                    if (w == null || h == null || w <= 0 || h <= 0) {
                        throw new IllegalArgumentException("REGION exige w e h maiores que zero");
                    }
                    if (x + w > 1.0 || y + h > 1.0) {
                        throw new IllegalArgumentException("A regiao precisa caber na imagem");
                    }
                }
            }
        }
    }

    public static Anchor none() {
        return new Anchor(AnchorType.NONE, null, null, null, null, null, null);
    }

    public static Anchor timecode(long timeMs) {
        return new Anchor(AnchorType.TIMECODE, timeMs, null, null, null, null, null);
    }

    public static Anchor point(double x, double y) {
        return new Anchor(AnchorType.POINT, null, null, x, y, null, null);
    }

    private static void requireUnit(String name, Double value) {
        if (value != null && (value < 0.0 || value > 1.0 || value.isNaN())) {
            throw new IllegalArgumentException(name + " deve estar entre 0 e 1");
        }
    }
}
