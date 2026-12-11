import Ionicons from '@expo/vector-icons/Ionicons';
import { useEvent, useEventListener } from 'expo';
import { useVideoPlayer, VideoView } from 'expo-video';
import { useMemo, useState } from 'react';
import { StyleSheet, View } from 'react-native';

import type { Anchor, CommentStatus, ReviewComment, Version } from '@/api/types';
import { AppText } from '@/components/AppText';
import { Button } from '@/components/Button';
import { formatTime, formatTimecode } from '@/domain/timecode';
import { radius, spacing } from '@/theme/colors';
import { useAppTheme } from '@/theme/theme';

import { CommentList } from './CommentList';
import { Timeline } from './Timeline';

interface VideoReviewProps {
  version: Version;
  sourceUrl: string;
  comments: ReviewComment[];
  canComment: boolean;
  onRequestComment: (anchor: Anchor, label: string) => void;
  onReply?: (root: ReviewComment) => void;
  onChangeStatus?: (root: ReviewComment, status: CommentStatus) => void;
}

export function VideoReview({
  version,
  sourceUrl,
  comments,
  canComment,
  onRequestComment,
  onReply,
  onChangeStatus,
}: VideoReviewProps) {
  const { colors } = useAppTheme();
  const [selectedId, setSelectedId] = useState<string | null>(null);
  const [loadedDurationMs, setLoadedDurationMs] = useState<number | null>(null);

  const player = useVideoPlayer(
    { uri: sourceUrl, contentType: sourceUrl.includes('.m3u8') ? 'hls' : 'auto' },
    (p) => {
      p.timeUpdateEventInterval = 0.25;
    },
  );
  const { currentTime } = useEvent(player, 'timeUpdate', {
    currentTime: player.currentTime,
    currentLiveTimestamp: null,
    currentOffsetFromLive: null,
    bufferedPosition: 0,
  });
  const { isPlaying } = useEvent(player, 'playingChange', { isPlaying: player.playing });
  useEventListener(player, 'sourceLoad', ({ duration }) => {
    if (duration > 0) {
      setLoadedDurationMs(Math.round(duration * 1000));
    }
  });

  const durationMs = version.durationMs ?? loadedDurationMs ?? 0;
  const currentMs = Math.round(currentTime * 1000);

  const timed = useMemo(
    () =>
      comments
        // Respostas herdam a âncora do original: um marcador por conversa.
        .filter((c) => c.parentId === null && c.anchor.type === 'TIMECODE' && typeof c.anchor.timeMs === 'number')
        .sort((a, b) => (a.anchor.timeMs ?? 0) - (b.anchor.timeMs ?? 0)),
    [comments],
  );
  const general = useMemo(() => {
    const timedIds = new Set(timed.map((c) => c.id));
    return comments.filter((c) => !timedIds.has(c.id));
  }, [comments, timed]);

  function seek(timeMs: number) {
    player.currentTime = timeMs / 1000;
  }

  function pauseAndComment() {
    player.pause();
    const ms = Math.round(player.currentTime * 1000);
    onRequestComment(
      { type: 'TIMECODE', timeMs: ms },
      `No instante ${formatTimecode(ms, version.fps)}`,
    );
  }

  return (
    <View style={styles.container}>
      <View style={[styles.videoBox, { aspectRatio: aspect(version) }]}>
        <VideoView
          player={player}
          style={StyleSheet.absoluteFill}
          contentFit="contain"
          nativeControls
          fullscreenOptions={{ enable: true }}
        />
      </View>

      <View style={styles.controls}>
        <Timeline
          durationMs={durationMs}
          currentMs={currentMs}
          selectedId={selectedId}
          markers={timed.map((c) => ({ id: c.id, timeMs: c.anchor.timeMs ?? 0, status: c.status }))}
          onSeek={(ms) => {
            seek(ms);
            const hit = timed.find((c) => c.anchor.timeMs === ms);
            setSelectedId(hit?.id ?? null);
          }}
        />
        <View style={styles.row}>
          <AppText variant="small" muted accessibilityLabel={`Tempo atual ${formatTime(currentMs)}`}>
            {formatTimecode(currentMs, version.fps)} / {formatTime(durationMs)}
          </AppText>
          <View style={styles.buttons}>
            <Button
              compact
              variant="secondary"
              label={isPlaying ? 'Pausar' : 'Reproduzir'}
              icon={isPlaying ? 'pause' : 'play'}
              onPress={() => (isPlaying ? player.pause() : player.play())}
            />
            {canComment ? (
              <Button compact label="Comentar aqui" icon="chatbubble-ellipses-outline" onPress={pauseAndComment} />
            ) : null}
          </View>
        </View>
      </View>

      <View style={styles.section}>
        <View style={styles.row}>
          <AppText variant="heading">Comentários ({comments.filter((c) => c.parentId === null).length})</AppText>
          <Ionicons name="time-outline" size={18} color={colors.textMuted} />
        </View>
        <CommentList
          comments={[...timed, ...general]}
          onReply={onReply}
          onChangeStatus={onChangeStatus}
          selectedId={selectedId}
          onSelect={(c) => {
            setSelectedId(c.id);
            if (typeof c.anchor.timeMs === 'number') {
              seek(c.anchor.timeMs);
            }
          }}
        />
      </View>
    </View>
  );
}

function aspect(version: Version): number {
  return version.width && version.height ? version.width / version.height : 16 / 9;
}

const styles = StyleSheet.create({
  container: { gap: spacing.lg },
  videoBox: { width: '100%', backgroundColor: '#000', borderRadius: radius.md, overflow: 'hidden' },
  controls: { gap: spacing.sm },
  row: { flexDirection: 'row', alignItems: 'center', justifyContent: 'space-between', gap: spacing.sm, flexWrap: 'wrap' },
  buttons: { flexDirection: 'row', gap: spacing.sm },
  section: { gap: spacing.md },
});
