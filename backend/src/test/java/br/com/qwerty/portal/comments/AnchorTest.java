package br.com.qwerty.portal.comments;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatIllegalArgumentException;

import org.junit.jupiter.api.Test;

class AnchorTest {

    @Test
    void timecodeExigeTempoNaoNegativo() {
        assertThat(Anchor.timecode(83_420).timeMs()).isEqualTo(83_420L);
        assertThatIllegalArgumentException()
                .isThrownBy(() -> new Anchor(AnchorType.TIMECODE, null, null, null, null, null, null));
        assertThatIllegalArgumentException().isThrownBy(() -> Anchor.timecode(-1));
    }

    @Test
    void timecodePodeMarcarPontoNoFrame() {
        Anchor a = new Anchor(AnchorType.TIMECODE, 1000L, null, 0.42, 0.61, null, null);
        assertThat(a.x()).isEqualTo(0.42);
        assertThatIllegalArgumentException()
                .isThrownBy(() -> new Anchor(AnchorType.TIMECODE, 1000L, null, 0.42, null, null, null));
    }

    @Test
    void coordenadasSaoNormalizadasEntreZeroEUm() {
        assertThat(Anchor.point(0.0, 1.0).y()).isEqualTo(1.0);
        assertThatIllegalArgumentException().isThrownBy(() -> Anchor.point(1.2, 0.5));
        assertThatIllegalArgumentException().isThrownBy(() -> Anchor.point(0.5, -0.1));
    }

    @Test
    void regiaoPrecisaCaberNaImagem() {
        assertThat(new Anchor(AnchorType.REGION, null, null, 0.1, 0.1, 0.5, 0.5).w()).isEqualTo(0.5);
        assertThatIllegalArgumentException()
                .isThrownBy(() -> new Anchor(AnchorType.REGION, null, null, 0.8, 0.1, 0.5, 0.5));
    }

    @Test
    void semAncoraNaoAceitaCoordenadas() {
        assertThat(Anchor.none().type()).isEqualTo(AnchorType.NONE);
        assertThatIllegalArgumentException()
                .isThrownBy(() -> new Anchor(AnchorType.NONE, 10L, null, null, null, null, null));
    }
}
