import { Redirect } from 'expo-router';
import { StyleSheet, View } from 'react-native';

import { homeRouteFor } from '@/auth/roles';
import { useSessionStore } from '@/auth/session-store';
import { LoadingView } from '@/components/StateViews';
import { Wordmark } from '@/components/Wordmark';
import { spacing } from '@/theme/colors';

/** Porta de entrada: manda cada papel para a sua área. */
export default function Index() {
  const status = useSessionStore((s) => s.status);
  const user = useSessionStore((s) => s.user);
  const target = homeRouteFor(status, user);

  if (target) {
    return <Redirect href={target} />;
  }
  return (
    <View style={styles.container}>
      <Wordmark size="lg" />
      <View style={styles.loading}>
        <LoadingView label="Abrindo o portal..." />
      </View>
    </View>
  );
}

const styles = StyleSheet.create({
  container: { flex: 1, alignItems: 'center', justifyContent: 'center', gap: spacing.xl },
  loading: { height: 120 },
});
