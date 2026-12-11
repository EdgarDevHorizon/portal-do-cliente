import { useEffect, useRef, useState, type ComponentRef } from 'react';
import {
  Keyboard,
  Platform,
  ScrollView,
  StyleSheet,
  TextInput,
  type KeyboardEvent,
  type ScrollViewProps,
} from 'react-native';

/** Altura atual do teclado (0 quando fechado). Funciona no Android com tela de ponta a ponta. */
export function useKeyboardHeight(): number {
  const [height, setHeight] = useState(0);
  useEffect(() => {
    const show = Keyboard.addListener(Platform.OS === 'ios' ? 'keyboardWillShow' : 'keyboardDidShow', (e) =>
      setHeight(e.endCoordinates.height),
    );
    const hide = Keyboard.addListener(Platform.OS === 'ios' ? 'keyboardWillHide' : 'keyboardDidHide', () => setHeight(0));
    return () => {
      show.remove();
      hide.remove();
    };
  }, []);
  return height;
}

const GAP_ABOVE_KEYBOARD = 24;

/**
 * ScrollView que não deixa o teclado cobrir o campo: ganha espaço embaixo do tamanho do teclado
 * e rola até o campo em foco (ao abrir o teclado e ao tocar em outro campo com ele aberto).
 * Substitui KeyboardAvoidingView, que no Android de ponta a ponta não faz nada.
 */
export function KeyboardAwareScroll({ contentContainerStyle, children, onScroll, onTouchEnd, ...rest }: ScrollViewProps) {
  const ref = useRef<ComponentRef<typeof ScrollView>>(null);
  const [keyboard, setKeyboard] = useState<{ height: number; top: number } | null>(null);
  const offset = useRef(0);

  useEffect(() => {
    const onShow = (e: KeyboardEvent) => {
      const k = { height: e.endCoordinates.height, top: e.endCoordinates.screenY };
      setKeyboard(k);
      // Espera o espaço extra entrar no layout antes de rolar.
      setTimeout(() => reveal(k.top), 60);
    };
    const show = Keyboard.addListener(Platform.OS === 'ios' ? 'keyboardWillShow' : 'keyboardDidShow', onShow);
    const hide = Keyboard.addListener(Platform.OS === 'ios' ? 'keyboardWillHide' : 'keyboardDidHide', () => setKeyboard(null));
    return () => {
      show.remove();
      hide.remove();
    };
  }, []);

  function reveal(keyboardTop: number) {
    const input = TextInput.State.currentlyFocusedInput();
    if (!input || !ref.current) return;
    input.measureInWindow((_x, y, _w, height) => {
      const overlap = y + height + GAP_ABOVE_KEYBOARD - keyboardTop;
      if (overlap > 0) {
        ref.current?.scrollTo({ y: offset.current + overlap, animated: true });
      }
    });
  }

  const base = StyleSheet.flatten(contentContainerStyle) ?? {};
  const basePadding = typeof base.paddingBottom === 'number' ? base.paddingBottom : 0;

  return (
    <ScrollView
      ref={ref}
      keyboardShouldPersistTaps="handled"
      keyboardDismissMode={Platform.OS === 'ios' ? 'interactive' : 'on-drag'}
      scrollEventThrottle={16}
      {...rest}
      onScroll={(e) => {
        offset.current = e.nativeEvent.contentOffset.y;
        onScroll?.(e);
      }}
      onTouchEnd={(e) => {
        // Tocou em outro campo com o teclado aberto: rola até ele também.
        if (keyboard) setTimeout(() => reveal(keyboard.top), 120);
        onTouchEnd?.(e);
      }}
      contentContainerStyle={[base, { paddingBottom: basePadding + (keyboard?.height ?? 0) }]}
    >
      {children}
    </ScrollView>
  );
}
