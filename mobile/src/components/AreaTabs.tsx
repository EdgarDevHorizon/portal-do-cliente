import Ionicons from '@expo/vector-icons/Ionicons';
import { Tabs } from 'expo-router';
import type { ComponentProps } from 'react';
import { StyleSheet, View, type ColorValue } from 'react-native';

import { type AppArea } from '@/auth/roles';
import { useSessionStore } from '@/auth/session-store';
import { spacing } from '@/theme/colors';
import { useAppTheme } from '@/theme/theme';

import { AppBackground } from './AppBackground';
import { Wordmark } from './Wordmark';

type IconName = ComponentProps<typeof Ionicons>['name'];

function icon(name: IconName) {
  function TabIcon({ color, size }: { color: ColorValue; size: number }) {
    return <Ionicons name={name} color={color as ComponentProps<typeof Ionicons>['color']} size={size} />;
  }
  return TabIcon;
}

/** Abas de cada área. A equipe vê "Projetos"; o cliente vê "Meus projetos". */
export function AreaTabs({ area }: { area: AppArea }) {
  const { colors, scheme } = useAppTheme();
  const role = useSessionStore((s) => s.user?.role);

  return (
    <Tabs
      screenLayout={({ children }) => <AppBackground>{children}</AppBackground>}
      screenOptions={{
        tabBarActiveTintColor: scheme === 'dark' ? colors.primary : colors.onChrome,
        tabBarInactiveTintColor: colors.onChromeMuted,
        tabBarStyle: { backgroundColor: colors.chrome, borderTopColor: scheme === 'dark' ? colors.border : colors.chrome },
        headerStyle: { backgroundColor: colors.chrome },
        headerTintColor: colors.onChrome,
        headerTitleStyle: { fontWeight: '600' },
        headerShadowVisible: false,
      }}
    >
      <Tabs.Screen
        name="index"
        options={{
          title: area === 'equipe' ? 'Projetos' : 'Meus projetos',
          tabBarIcon: icon('albums-outline'),
          headerRight: () => (
            <View style={styles.headerLogo}>
              <Wordmark size="sm" inverse />
            </View>
          ),
        }}
      />
      {area === 'equipe' ? (
        <Tabs.Screen
          name="rendimentos"
          options={{ title: 'Painel', tabBarIcon: icon('stats-chart-outline'), href: role === 'ADMIN' ? undefined : null }}
        />
      ) : null}
      <Tabs.Screen name="assistente" options={{ title: 'Assistente', tabBarIcon: icon('sparkles-outline') }} />
      <Tabs.Screen name="conta" options={{ title: 'Conta', tabBarIcon: icon('person-circle-outline') }} />
    </Tabs>
  );
}

const styles = StyleSheet.create({
  headerLogo: { paddingRight: spacing.lg },
});
