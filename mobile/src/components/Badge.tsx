import { StyleSheet, View } from 'react-native';

import type { StatusLabel } from '@/domain/labels';
import { radius, spacing } from '@/theme/colors';
import { useAppTheme } from '@/theme/theme';

import { AppText } from './AppText';

export function Badge({ status }: { status: StatusLabel }) {
  const { colors } = useAppTheme();
  const tone = colors.tones[status.tone];
  return (
    <View style={[styles.badge, { backgroundColor: tone.bg }]}>
      <AppText variant="tiny" color={tone.fg} weight="600">
        {status.label}
      </AppText>
    </View>
  );
}

const styles = StyleSheet.create({
  badge: {
    alignSelf: 'flex-start',
    paddingHorizontal: spacing.sm,
    paddingVertical: 3,
    borderRadius: radius.pill,
  },
});
