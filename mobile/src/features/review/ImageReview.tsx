import { useMemo, useRef, useState } from 'react';
import { Image, Pressable, ScrollView, StyleSheet, View, type LayoutChangeEvent, type ScrollViewInstance } from 'react-native';

import type { Anchor, CommentStatus, ReviewComment } from '@/api/types';
import { AppText } from '@/components/AppText';
import { Button } from '@/components/Button';
import { containRect, fromNormalizedPoint, toNormalizedPoint, type Point, type Size } from '@/domain/pin';
import { MAX_ZOOM, MIN_ZOOM, scrollToCenter, zoomIn, zoomOut } from '@/domain/zoom';
import { radius, spacing } from '@/theme/colors';
import { useAppTheme } from '@/theme/theme';

import { CommentList } from './CommentList';

interface ImageReviewProps {
  imageUrl: string;
  imageSize: Size;
  comments: ReviewComment[];
  canComment: boolean;
  /** Pin ainda não enviado (enquanto o modal de comentário está aberto). */
  draftPin: Point | null;
  onRequestComment: (anchor: Anchor, label: string) => void;
  onReply?: (root: ReviewComment) => void;
  onChangeStatus?: (root: ReviewComment, status: CommentStatus) => void;
}

const PIN_SIZE = 28;

/**
 * Imagem em revisão com pins e zoom. O zoom aumenta a área da imagem dentro de uma janela com
 * rolagem nos dois eixos; os pins continuam normalizados (0 a 1), então ficam no mesmo ponto
 * da imagem em qualquer nível de zoom e em qualquer tela.
 */
export function ImageReview({
  imageUrl,
  imageSize,
  comments,
  canComment,
  draftPin,
  onRequestComment,
  onReply,
  onChangeStatus,
}: ImageReviewProps) {
  const { colors } = useAppTheme();
  const [containerWidth, setContainerWidth] = useState(0);
  const [selectedId, setSelectedId] = useState<string | null>(null);
  const [zoom, setZoom] = useState(MIN_ZOOM);
  const horizontal = useRef<ScrollViewInstance>(null);
  const vertical = useRef<ScrollViewInstance>(null);

  // A janela tem a proporção da imagem original; o conteúdo cresce com o zoom.
  const viewport: Size = {
    width: containerWidth,
    height: imageSize.width > 0 ? (containerWidth * imageSize.height) / imageSize.width : 0,
  };
  const content: Size = { width: viewport.width * zoom, height: viewport.height * zoom };
  const rect = containRect(content, imageSize);

  const pinned = useMemo(
    () => comments.filter((c) => c.parentId === null && (c.anchor.type === 'POINT' || c.anchor.type === 'REGION') && c.anchor.x != null && c.anchor.y != null),
    [comments],
  );
  const pinNumbers = useMemo(() => new Map(pinned.map((c, i) => [c.id, i + 1])), [pinned]);
  const others = useMemo(() => comments.filter((c) => !pinNumbers.has(c.id)), [comments, pinNumbers]);

  function onLayout(e: LayoutChangeEvent) {
    setContainerWidth(e.nativeEvent.layout.width);
  }

  function focus(point: Point, level: number) {
    const target = scrollToCenter(point, { width: viewport.width * level, height: viewport.height * level }, viewport);
    // Espera o novo tamanho ser aplicado antes de rolar.
    requestAnimationFrame(() => {
      horizontal.current?.scrollTo({ x: target.x, animated: true });
      vertical.current?.scrollTo({ y: target.y, animated: true });
    });
  }

  function changeZoom(next: number) {
    setZoom(next);
    const selected = pinned.find((c) => c.id === selectedId);
    focus(selected ? { x: selected.anchor.x ?? 0.5, y: selected.anchor.y ?? 0.5 } : { x: 0.5, y: 0.5 }, next);
  }

  function select(comment: ReviewComment) {
    setSelectedId(comment.id);
    if (pinNumbers.has(comment.id) && zoom > MIN_ZOOM) {
      focus({ x: comment.anchor.x ?? 0.5, y: comment.anchor.y ?? 0.5 }, zoom);
    }
  }

  return (
    <View style={styles.container}>
      <View onLayout={onLayout} style={styles.measure}>
        {containerWidth > 0 ? (
          <View style={[styles.viewport, { height: viewport.height, backgroundColor: colors.surfaceMuted }]}>
            <ScrollView
              ref={horizontal}
              horizontal
              scrollEnabled={zoom > MIN_ZOOM}
              showsHorizontalScrollIndicator={zoom > MIN_ZOOM}
              bounces={false}
            >
              <ScrollView
                ref={vertical}
                nestedScrollEnabled
                scrollEnabled={zoom > MIN_ZOOM}
                showsVerticalScrollIndicator={zoom > MIN_ZOOM}
                bounces={false}
                style={{ height: viewport.height }}
              >
                <View testID="image-content" style={{ width: content.width, height: content.height }}>
                  <Pressable
                    testID="image-canvas"
                    accessibilityRole={canComment ? 'button' : 'image'}
                    accessibilityLabel={canComment ? 'Imagem em revisão. Toque num ponto para comentar.' : 'Imagem em revisão'}
                    disabled={!canComment}
                    style={StyleSheet.absoluteFill}
                    onPress={(e) => {
                      const point = toNormalizedPoint({ x: e.nativeEvent.locationX, y: e.nativeEvent.locationY }, rect);
                      if (point) {
                        onRequestComment(
                          { type: 'POINT', x: point.x, y: point.y },
                          `Pin em ${Math.round(point.x * 100)}% da largura e ${Math.round(point.y * 100)}% da altura`,
                        );
                      }
                    }}
                  >
                    <Image source={{ uri: imageUrl }} style={StyleSheet.absoluteFill} resizeMode="contain" />
                  </Pressable>

                  {pinned.map((c) => {
                    const pos = fromNormalizedPoint({ x: c.anchor.x ?? 0, y: c.anchor.y ?? 0 }, rect);
                    const selected = c.id === selectedId;
                    return (
                      <Pressable
                        key={c.id}
                        testID={`pin-${c.id}`}
                        accessibilityRole="button"
                        accessibilityLabel={`Pin ${pinNumbers.get(c.id)}: ${c.body}`}
                        hitSlop={8}
                        onPress={() => setSelectedId(c.id)}
                        style={[
                          styles.pin,
                          {
                            left: pos.x - PIN_SIZE / 2,
                            top: pos.y - PIN_SIZE / 2,
                            backgroundColor: selected ? colors.text : colors.primary,
                            borderColor: colors.surface,
                          },
                        ]}
                      >
                        <AppText variant="tiny" weight="700" color={selected ? colors.background : colors.onPrimary}>
                          {pinNumbers.get(c.id)}
                        </AppText>
                      </Pressable>
                    );
                  })}

                  {draftPin ? (
                    <View
                      pointerEvents="none"
                      style={[
                        styles.pin,
                        styles.draft,
                        {
                          left: fromNormalizedPoint(draftPin, rect).x - PIN_SIZE / 2,
                          top: fromNormalizedPoint(draftPin, rect).y - PIN_SIZE / 2,
                          borderColor: colors.primary,
                          backgroundColor: colors.surface,
                        },
                      ]}
                    />
                  ) : null}
                </View>
              </ScrollView>
            </ScrollView>
          </View>
        ) : null}
      </View>

      <View style={styles.zoomBar}>
        <Button
          compact
          variant="secondary"
          icon="remove"
          label="Reduzir"
          disabled={zoom <= MIN_ZOOM}
          onPress={() => changeZoom(zoomOut(zoom))}
        />
        <AppText variant="small" weight="600" accessibilityLabel={`Zoom em ${Math.round(zoom * 100)} por cento`}>
          {Math.round(zoom * 100)}%
        </AppText>
        <Button
          compact
          variant="secondary"
          icon="add"
          label="Ampliar"
          disabled={zoom >= MAX_ZOOM}
          onPress={() => changeZoom(zoomIn(zoom))}
        />
        {zoom > MIN_ZOOM ? <Button compact variant="ghost" label="Ajustar à tela" onPress={() => changeZoom(MIN_ZOOM)} /> : null}
      </View>

      {canComment ? (
        <AppText variant="small" muted>
          Toque num ponto da imagem para deixar um comentário preso a ele. Amplie para marcar detalhes.
        </AppText>
      ) : null}

      <View style={styles.section}>
        <AppText variant="heading">Comentários ({comments.filter((c) => c.parentId === null).length})</AppText>
        <CommentList
          comments={[...pinned, ...others]}
          pinNumbers={pinNumbers}
          selectedId={selectedId}
          onSelect={select}
          onReply={onReply}
          onChangeStatus={onChangeStatus}
        />
      </View>
    </View>
  );
}

const styles = StyleSheet.create({
  container: { gap: spacing.md },
  measure: { width: '100%' },
  viewport: { borderRadius: radius.md, overflow: 'hidden' },
  pin: {
    position: 'absolute',
    width: PIN_SIZE,
    height: PIN_SIZE,
    borderRadius: PIN_SIZE / 2,
    borderWidth: 2,
    alignItems: 'center',
    justifyContent: 'center',
  },
  draft: { borderWidth: 3, borderStyle: 'dashed' },
  zoomBar: { flexDirection: 'row', alignItems: 'center', gap: spacing.sm, flexWrap: 'wrap' },
  section: { gap: spacing.md },
});
