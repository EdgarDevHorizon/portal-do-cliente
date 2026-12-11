import { StyleSheet, View } from 'react-native';

import { spacing } from '@/theme/colors';

import { AppText } from './AppText';

/** Título de seção do painel, com um texto de apoio opcional à direita. */
export function SectionTitle({ title, aside }: { title: string; aside?: string }) {
  return (
    <View style={styles.row}>
      <AppText variant="label" weight="700">
        {title}
      </AppText>
      {aside ? (
        <AppText variant="tiny" muted>
          {aside}
        </AppText>
      ) : null}
    </View>
  );
}

const styles = StyleSheet.create({
  row: { flexDirection: 'row', justifyContent: 'space-between', alignItems: 'baseline', marginTop: spacing.sm },
});
