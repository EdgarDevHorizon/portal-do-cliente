import { StyleSheet, View } from 'react-native';

import { radius } from '@/theme/colors';
import { useAppTheme } from '@/theme/theme';

export function ProgressBar({ value, label }: { value: number; label: string }) {
  const { colors } = useAppTheme();
  const pct = Math.min(100, Math.max(0, Math.round(value)));
  return (
    <View
      accessible
      accessibilityRole="progressbar"
      accessibilityLabel={label}
      accessibilityValue={{ min: 0, max: 100, now: pct }}
      style={[styles.track, { backgroundColor: colors.surfaceMuted }]}
    >
      <View style={[styles.fill, { width: `${pct}%`, backgroundColor: colors.primary }]} />
    </View>
  );
}

const styles = StyleSheet.create({
  track: { height: 6, borderRadius: radius.pill, overflow: 'hidden' },
  fill: { height: '100%', borderRadius: radius.pill },
});
