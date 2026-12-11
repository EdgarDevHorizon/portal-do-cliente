import { useEffect, useRef, useState } from 'react';
import { AccessibilityInfo, Animated, Easing, ImageBackground, Pressable, StyleSheet, View } from 'react-native';

import { useAppTheme } from '@/theme/theme';

const SYMBOL = require('../../assets/brand/simbolo.png');
const BACKGROUNDS = {
  light: require('../../assets/brand/fundo-login-azul.png'),
  dark: require('../../assets/brand/fundo-escuro.png'),
};

const SYMBOL_SIZE = 96;
const GAP = 16;

/** Nos testes a abertura não roda (não deixa animações e timers pendentes). */
const SKIP_INTRO = process.env.NODE_ENV === 'test';

/**
 * Abertura de ~3 s ao abrir o app (motion design da marca):
 * 1. o símbolo QWERTY entra no centro, crescendo com um leve "pulo";
 * 2. "QWERTY / PORTAL DO CLIENTE" sai de trás do símbolo, que anda para a esquerda,
 *    e o conjunto termina centralizado;
 * 3. tudo some suavemente e revela o app.
 * Toque para pular. Com "reduzir movimento" ligado, mostra o logo parado e some.
 */
export function IntroOverlay() {
  const { scheme } = useAppTheme();
  const [done, setDone] = useState(SKIP_INTRO);
  const [textWidth, setTextWidth] = useState(0);

  const enter = useState(() => new Animated.Value(0))[0]; // entrada do símbolo
  const reveal = useState(() => new Animated.Value(0))[0]; // texto saindo de trás
  const tagline = useState(() => new Animated.Value(0))[0]; // "PORTAL DO CLIENTE"
  const exit = useState(() => new Animated.Value(0))[0]; // saída da abertura
  const animation = useRef<Animated.CompositeAnimation | null>(null);

  useEffect(() => {
    if (done || textWidth === 0) return;
    let cancelled = false;
    const timing = (value: Animated.Value, duration: number, easing: (t: number) => number) =>
      Animated.timing(value, { toValue: 1, duration, easing, useNativeDriver: true });

    void AccessibilityInfo.isReduceMotionEnabled()
      .catch(() => false)
      .then((reduceMotion) => {
        if (cancelled) return;
        if (reduceMotion) {
          enter.setValue(1);
          reveal.setValue(1);
          tagline.setValue(1);
          animation.current = Animated.sequence([Animated.delay(1200), timing(exit, 300, Easing.linear)]);
        } else {
          animation.current = Animated.sequence([
            timing(enter, 700, Easing.out(Easing.back(1.6))), // 0,0 – 0,7 s
            Animated.delay(100),
            Animated.parallel([
              timing(reveal, 700, Easing.out(Easing.cubic)), // 0,8 – 1,5 s
              Animated.sequence([Animated.delay(250), timing(tagline, 450, Easing.out(Easing.quad))]),
            ]),
            Animated.delay(800), // logo completo na tela
            timing(exit, 500, Easing.in(Easing.cubic)), // 2,3 – 2,8 s
          ]);
        }
        animation.current.start(({ finished }) => {
          if (finished) setDone(true);
        });
      });
    return () => {
      cancelled = true;
      animation.current?.stop();
    };
  }, [done, textWidth, enter, reveal, tagline, exit]);

  if (done) return null;

  const skip = () => {
    animation.current?.stop();
    setDone(true);
  };

  // O símbolo começa deslocado para a direita (centralizado sozinho) e anda até a posição final;
  // o texto começa escondido atrás dele, dentro de uma janela que corta o que passa da borda.
  const shift = (textWidth + GAP) / 2;
  const light = scheme === 'light';

  return (
    <Animated.View
      style={[
        StyleSheet.absoluteFill,
        styles.overlay,
        { opacity: exit.interpolate({ inputRange: [0, 1], outputRange: [1, 0] }) },
      ]}
    >
      <ImageBackground source={BACKGROUNDS[scheme]} resizeMode="cover" style={styles.fill}>
        <Pressable
          style={styles.center}
          onPress={skip}
          accessibilityRole="image"
          accessibilityLabel="QWERTY Portal do Cliente"
          accessibilityHint="Toque para pular a abertura"
        >
          <Animated.View
            style={[
              styles.row,
              { transform: [{ scale: exit.interpolate({ inputRange: [0, 1], outputRange: [1, 1.08] }) }] },
            ]}
          >
            {/* row-reverse: o símbolo é desenhado por último, por cima do texto que sai de trás dele. */}
            <View style={styles.clip}>
              <Animated.View
                onLayout={(e) => setTextWidth(Math.ceil(e.nativeEvent.layout.width))}
                style={{
                  opacity: reveal.interpolate({ inputRange: [0, 0.15, 1], outputRange: [0, 1, 1] }),
                  transform: [
                    { translateX: reveal.interpolate({ inputRange: [0, 1], outputRange: [-(textWidth + GAP), 0] }) },
                  ],
                }}
              >
                <Animated.Text style={[styles.name, { color: light ? '#FFFFFF' : '#ECEEF5' }]}>QWERTY</Animated.Text>
                <Animated.Text
                  style={[
                    styles.tagline,
                    {
                      color: light ? 'rgba(255, 255, 255, 0.85)' : '#A5AEFF',
                      opacity: tagline,
                      transform: [{ translateY: tagline.interpolate({ inputRange: [0, 1], outputRange: [8, 0] }) }],
                    },
                  ]}
                >
                  PORTAL DO CLIENTE
                </Animated.Text>
              </Animated.View>
            </View>
            <Animated.Image
              source={SYMBOL}
              resizeMode="contain"
              style={{
                width: SYMBOL_SIZE,
                height: SYMBOL_SIZE,
                opacity: enter.interpolate({ inputRange: [0, 0.4, 1], outputRange: [0, 1, 1] }),
                transform: [
                  { translateX: reveal.interpolate({ inputRange: [0, 1], outputRange: [shift, 0] }) },
                  { scale: enter.interpolate({ inputRange: [0, 1], outputRange: [0.4, 1] }) },
                  { rotate: enter.interpolate({ inputRange: [0, 1], outputRange: ['-12deg', '0deg'] }) },
                ],
              }}
            />
          </Animated.View>
        </Pressable>
      </ImageBackground>
    </Animated.View>
  );
}

const styles = StyleSheet.create({
  overlay: { zIndex: 1000, elevation: 1000 },
  fill: { flex: 1 },
  center: { flex: 1, alignItems: 'center', justifyContent: 'center' },
  row: { flexDirection: 'row-reverse', alignItems: 'center', gap: GAP },
  clip: { overflow: 'hidden', paddingVertical: 4 },
  name: { fontSize: 40, lineHeight: 46, fontWeight: '700', letterSpacing: 2 },
  tagline: { fontSize: 13, lineHeight: 18, fontWeight: '600', letterSpacing: 3 },
});
