import { Alert, Pressable, StyleSheet, View } from 'react-native';

import type { CommentStatus, ReviewComment } from '@/api/types';
import { AppText } from '@/components/AppText';
import { Badge } from '@/components/Badge';
import { Button } from '@/components/Button';
import { groupThreads, isChangeRequest, STATUS_FLOW } from '@/domain/comments';
import { COMMENT_STATUS } from '@/domain/labels';
import { formatTime } from '@/domain/timecode';
import { radius, spacing } from '@/theme/colors';
import { useAppTheme } from '@/theme/theme';

interface CommentListProps {
  /** Lista plana da API (raízes na ordem desejada; respostas com parentId). */
  comments: ReviewComment[];
  selectedId?: string | null;
  onSelect: (comment: ReviewComment) => void;
  /** Número exibido nos pins da imagem, por id do comentário. */
  pinNumbers?: Map<string, number>;
  /** Mostra "Responder" em cada conversa. */
  onReply?: (root: ReviewComment) => void;
  /** Só para a equipe: muda o status do pedido de ajuste. */
  onChangeStatus?: (root: ReviewComment, status: CommentStatus) => void;
}

export function anchorChip(comment: ReviewComment, pinNumbers?: Map<string, number>): string {
  const { anchor } = comment;
  if (anchor.type === 'TIMECODE' && typeof anchor.timeMs === 'number') {
    return formatTime(anchor.timeMs);
  }
  if ((anchor.type === 'POINT' || anchor.type === 'REGION') && pinNumbers?.has(comment.id)) {
    return `Pin ${pinNumbers.get(comment.id)}`;
  }
  return 'Geral';
}

function askStatus(root: ReviewComment, onChange: (root: ReviewComment, status: CommentStatus) => void) {
  const options = STATUS_FLOW.filter((s) => s !== root.status).map((s) => ({
    text: COMMENT_STATUS[s].label,
    onPress: () => onChange(root, s),
  }));
  Alert.alert('Status do ajuste', 'Quem iniciar o ajuste sem responsável definido passa a ser o responsável.', [
    ...options,
    { text: 'Cancelar', style: 'cancel' },
  ]);
}

export function CommentList({ comments, selectedId, onSelect, pinNumbers, onReply, onChangeStatus }: CommentListProps) {
  const { colors } = useAppTheme();
  const threads = groupThreads(comments);
  if (threads.length === 0) {
    return (
      <AppText muted style={styles.empty}>
        Nenhum comentário nesta versão ainda.
      </AppText>
    );
  }
  return (
    <View style={styles.list}>
      {threads.map(({ root, replies }) => {
        const selected = root.id === selectedId;
        const chip = anchorChip(root, pinNumbers);
        const internal = root.visibility === 'INTERNAL';
        return (
          <View
            key={root.id}
            testID={`thread-${root.id}`}
            style={[
              styles.item,
              {
                backgroundColor: internal ? colors.tones.warning.bg : selected ? colors.surfaceMuted : colors.surface,
                borderColor: selected ? colors.primary : colors.border,
              },
            ]}
          >
            <Pressable
              accessibilityRole="button"
              accessibilityLabel={`${chip}. ${internal ? 'Nota interna. ' : ''}${root.authorName}: ${root.body}`}
              accessibilityHint={root.anchor.type === 'TIMECODE' ? 'Leva o vídeo a este instante' : 'Destaca o pin na imagem'}
              accessibilityState={{ selected }}
              onPress={() => onSelect(root)}
              style={styles.body}
            >
              <View style={styles.row}>
                <View style={[styles.chip, { backgroundColor: colors.tones.brand.bg }]}>
                  <AppText variant="tiny" weight="700" color={colors.tones.brand.fg}>
                    {chip}
                  </AppText>
                </View>
                <AppText variant="small" weight="600" style={styles.flex} numberOfLines={1}>
                  {root.authorName}
                </AppText>
                {internal ? <Badge status={{ label: 'Nota interna', tone: 'warning' }} /> : null}
                {root.status ? <Badge status={COMMENT_STATUS[root.status]} /> : null}
              </View>
              <AppText>{root.body}</AppText>
              {root.assigneeName ? (
                <AppText variant="small" muted>
                  Responsável: {root.assigneeName}
                </AppText>
              ) : null}
            </Pressable>

            {replies.map((r) => (
              <View
                key={r.id}
                testID={`reply-${r.id}`}
                style={[styles.reply, { borderLeftColor: r.visibility === 'INTERNAL' ? colors.tones.warning.fg : colors.border }]}
                accessible
                accessibilityLabel={`Resposta de ${r.authorName}${r.visibility === 'INTERNAL' ? ', nota interna' : ''}: ${r.body}`}
              >
                <AppText variant="small" weight="600">
                  {r.authorName}
                  {r.visibility === 'INTERNAL' ? ' · nota interna' : ''}
                </AppText>
                <AppText variant="small">{r.body}</AppText>
              </View>
            ))}

            {onReply || (onChangeStatus && isChangeRequest(root)) ? (
              <View style={styles.actions}>
                {onReply ? (
                  <Button
                    compact
                    variant="ghost"
                    icon="return-down-forward-outline"
                    label="Responder"
                    accessibilityLabel={`Responder ao comentário de ${root.authorName}`}
                    onPress={() => onReply(root)}
                  />
                ) : null}
                {onChangeStatus && isChangeRequest(root) ? (
                  <Button
                    compact
                    variant="ghost"
                    icon="swap-horizontal-outline"
                    label="Mudar status"
                    accessibilityLabel={`Mudar status do ajuste de ${root.authorName}`}
                    onPress={() => askStatus(root, onChangeStatus)}
                  />
                ) : null}
              </View>
            ) : null}
          </View>
        );
      })}
    </View>
  );
}

const styles = StyleSheet.create({
  list: { gap: spacing.sm },
  empty: { paddingVertical: spacing.lg, textAlign: 'center' },
  item: { borderWidth: 1, borderRadius: radius.md, padding: spacing.md, gap: spacing.sm },
  body: { gap: spacing.xs },
  row: { flexDirection: 'row', alignItems: 'center', gap: spacing.sm },
  chip: { paddingHorizontal: spacing.sm, paddingVertical: 2, borderRadius: radius.sm },
  flex: { flex: 1 },
  reply: { borderLeftWidth: 3, paddingLeft: spacing.md, marginLeft: spacing.sm, gap: 2 },
  actions: { flexDirection: 'row', gap: spacing.sm, flexWrap: 'wrap' },
});
