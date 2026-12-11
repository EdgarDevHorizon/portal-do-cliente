import { useState } from 'react';
import { Pressable, StyleSheet, View, type LayoutChangeEvent } from 'react-native';

import type { CommentStatus } from '@/api/types';
import { COMMENT_STATUS } from '@/domain/labels';
import { formatTime, timelineFraction } from '@/domain/timecode';
import { useAppTheme } from '@/theme/theme';

export interface TimelineMarker {
  id: string;
  timeMs: number;
  status: CommentStatus | null;
}

interface TimelineProps {
  durationMs: number;
  currentMs: number;
  markers: TimelineMarker[];
  onSeek: (timeMs: number) => void;
  selectedId?: string | null;
}

const MARKER_SIZE = 14;
const TRACK_HEIGHT = 36;

/** Barra de tempo com um marcador por comentário. Tocar no marcador leva o vídeo àquele instante. */
export function Timeline({ durationMs, currentMs, markers, onSeek, selectedId }: TimelineProps) {
  const { colors } = useAppTheme();
  const [width, setWidth] = useState(0);

  const onLayout = (e: LayoutChangeEvent) => setWidth(e.nativeEvent.layout.width);
  const progress = timelineFraction(currentMs, durationMs);

  return (
    <View
      testID="timeline"
      onLayout={onLayout}
      style={styles.container}
      accessibilityLabel={`Linha do tempo, ${formatTime(currentMs)} de ${formatTime(durationMs)}`}
    >
      <Pressable
        accessibilityRole="adjustable"
        accessibilityLabel="Ir para um ponto do vídeo"
        style={styles.trackHit}
        onPress={(e) => {
          if (width > 0 && durationMs > 0) {
            onSeek(Math.round((e.nativeEvent.locationX / width) * durationMs));
          }
        }}
      >
        <View style={[styles.track, { backgroundColor: colors.surfaceMuted }]}>
          <View style={[styles.played, { width: `${progress * 100}%`, backgroundColor: colors.primary }]} />
        </View>
      </Pressable>

      {width > 0
        ? markers.map((m) => {
            const left = timelineFraction(m.timeMs, durationMs) * width - MARKER_SIZE / 2;
            const tone = m.status ? colors.tones[COMMENT_STATUS[m.status].tone].fg : colors.textMuted;
            const selected = m.id === selectedId;
            return (
              <Pressable
                key={m.id}
                testID={`marker-${m.id}`}
                accessibilityRole="button"
                accessibilityLabel={`Comentário em ${formatTime(m.timeMs)}`}
                hitSlop={12}
                onPress={() => onSeek(m.timeMs)}
                style={[
                  styles.marker,
                  {
                    left: Math.min(Math.max(left, 0), width - MARKER_SIZE),
                    backgroundColor: tone,
                    borderColor: selected ? colors.text : colors.surface,
                    transform: [{ scale: selected ? 1.3 : 1 }],
                  },
                ]}
              />
            );
          })
        : null}
    </View>
  );
}

const styles = StyleSheet.create({
  container: { height: TRACK_HEIGHT, justifyContent: 'center' },
  trackHit: { height: TRACK_HEIGHT, justifyContent: 'center' },
  track: { height: 6, borderRadius: 3, overflow: 'hidden' },
  played: { height: '100%' },
  marker: {
    position: 'absolute',
    top: (TRACK_HEIGHT - MARKER_SIZE) / 2,
    width: MARKER_SIZE,
    height: MARKER_SIZE,
    borderRadius: MARKER_SIZE / 2,
    borderWidth: 2,
  },
});
