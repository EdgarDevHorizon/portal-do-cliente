import { Stack, useLocalSearchParams } from 'expo-router';
import { useState } from 'react';
import { Alert, RefreshControl, ScrollView, StyleSheet, View } from 'react-native';
import { useSafeAreaInsets } from 'react-native-safe-area-context';

import { userMessage } from '@/api/errors';
import { useChangeCommentStatus, useComments, useDecision, usePlayback, useVersion } from '@/api/queries';
import type { Anchor, CommentStatus, ReviewComment } from '@/api/types';
import { useSessionStore } from '@/auth/session-store';
import { AppText } from '@/components/AppText';
import { Badge } from '@/components/Badge';
import { ErrorView, LoadingView } from '@/components/StateViews';
import { MockBanner } from '@/components/MockBanner';
import { canChangeCommentStatus, canWriteInternalNote } from '@/domain/comments';
import { VERSION_STATUS } from '@/domain/labels';
import { spacing } from '@/theme/colors';
import { useAppTheme } from '@/theme/theme';

import { ApproveBar } from './ApproveBar';
import { CommentComposer, type ComposerTarget } from './CommentComposer';
import { ImageReview } from './ImageReview';
import { ReviewTools } from './ReviewTools';
import { VideoReview } from './VideoReview';

export function ReviewScreen() {
  const { versionId: rawId } = useLocalSearchParams<{ versionId: string }>();
  const versionId = String(rawId);
  const { colors } = useAppTheme();
  const insets = useSafeAreaInsets();
  const user = useSessionStore((s) => s.user);

  const version = useVersion(versionId);
  const playback = usePlayback(versionId);
  const comments = useComments(versionId);
  const decision = useDecision(versionId, version.data?.projectId);
  const changeStatus = useChangeCommentStatus(versionId);

  const [composer, setComposer] = useState<ComposerTarget | null>(null);

  if (version.isPending || playback.isPending) {
    return <LoadingView label="Carregando a versão..." />;
  }
  if (version.error || playback.error) {
    return (
      <ErrorView
        error={version.error ?? playback.error}
        onRetry={() => {
          void version.refetch();
          void playback.refetch();
        }}
      />
    );
  }

  const v = version.data;
  const media = playback.data;
  const list = comments.data ?? [];
  // Admin, equipe e usuários do cliente comentam; versões aprovadas ou substituídas ficam só leitura.
  const canComment = v.reviewStatus === 'IN_REVIEW' && v.current;
  const draftPin =
    composer?.kind === 'new' && composer.anchor.type === 'POINT' && composer.anchor.x != null && composer.anchor.y != null
      ? { x: composer.anchor.x, y: composer.anchor.y }
      : null;

  const requestComment = (anchor: Anchor, label: string) => setComposer({ kind: 'new', anchor, label });
  // Qualquer um que vê a conversa pode responder; o backend aplica as regras de visibilidade.
  const reply = (root: ReviewComment) =>
    setComposer({
      kind: 'reply',
      parentId: root.id,
      label: `Resposta para ${root.authorName}: "${root.body.length > 60 ? `${root.body.slice(0, 60)}...` : root.body}"`,
      parentInternal: root.visibility === 'INTERNAL',
    });
  // Status do ajuste: só a equipe (o cliente nem vê o botão; o backend responde 403).
  const onChangeStatus = canChangeCommentStatus(user)
    ? (root: ReviewComment, status: CommentStatus) =>
        changeStatus.mutate(
          { commentId: root.id, change: { status } },
          { onError: (e) => Alert.alert('Não foi possível mudar o status', userMessage(e)) },
        )
    : undefined;

  return (
    <View style={[styles.flex, { backgroundColor: colors.background }]}>
      <Stack.Screen options={{ title: `${v.deliverableTitle} · v${v.versionNumber}` }} />
      <MockBanner />
      <ScrollView
        contentContainerStyle={styles.content}
        refreshControl={
          <RefreshControl
            refreshing={comments.isRefetching || version.isRefetching}
            tintColor={colors.primary}
            onRefresh={() => {
              void comments.refetch();
              void version.refetch();
            }}
          />
        }
      >
        <View style={styles.header}>
          <Badge status={VERSION_STATUS[v.reviewStatus]} />
          {v.openCommentsCount > 0 ? (
            <AppText variant="small" muted>
              {v.openCommentsCount === 1 ? '1 ajuste em aberto' : `${v.openCommentsCount} ajustes em aberto`}
            </AppText>
          ) : null}
        </View>

        <ReviewTools user={user} version={v} />

        {media.kind === 'VIDEO' ? (
          <VideoReview
            version={v}
            sourceUrl={media.hlsUrl}
            comments={list}
            canComment={canComment}
            onRequestComment={requestComment}
            onReply={reply}
            onChangeStatus={onChangeStatus}
          />
        ) : (
          <ImageReview
            imageUrl={media.imageUrl}
            imageSize={{ width: media.width, height: media.height }}
            comments={list}
            canComment={canComment}
            draftPin={draftPin}
            onRequestComment={requestComment}
            onReply={reply}
            onChangeStatus={onChangeStatus}
          />
        )}
      </ScrollView>

      <View style={[styles.footer, { paddingBottom: Math.max(insets.bottom, spacing.md) }]}>
        <ApproveBar
          user={user}
          version={v}
          onCommit={async (acknowledgedOpenComments, idempotencyKey) => {
            await decision.mutateAsync({
              request: { decision: 'APPROVED', acknowledgedOpenComments },
              idempotencyKey,
            });
          }}
        />
      </View>

      <CommentComposer
        versionId={versionId}
        target={composer}
        allowInternal={canWriteInternalNote(user)}
        onClose={() => setComposer(null)}
      />
    </View>
  );
}

const styles = StyleSheet.create({
  flex: { flex: 1 },
  content: { padding: spacing.lg, gap: spacing.lg, paddingBottom: spacing.xxl },
  header: { flexDirection: 'row', alignItems: 'center', gap: spacing.md },
  footer: { paddingHorizontal: spacing.md, paddingTop: spacing.sm },
});
