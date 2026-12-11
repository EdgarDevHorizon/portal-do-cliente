import { QueryClientProvider, useQueryClient } from '@tanstack/react-query';
import { DarkTheme, DefaultTheme, Stack, ThemeProvider } from 'expo-router';
import { StatusBar } from 'expo-status-bar';
import { useEffect, useState } from 'react';
import { SafeAreaProvider } from 'react-native-safe-area-context';

import { createQueryClient } from '@/api/queries';
import { AppBackground } from '@/components/AppBackground';
import { IntroOverlay } from '@/components/IntroOverlay';
import { canEnterArea } from '@/auth/roles';
import { useSessionStore } from '@/auth/session-store';
import { AppThemeProvider, useAppTheme } from '@/theme/theme';

const OWN_BACKGROUND = new Set(['login', 'equipe', 'cliente']);

export default function RootLayout() {
  const [queryClient] = useState(createQueryClient);
  return (
    <SafeAreaProvider>
      <AppThemeProvider>
        <QueryClientProvider client={queryClient}>
          <RootNavigator />
        </QueryClientProvider>
      </AppThemeProvider>
    </SafeAreaProvider>
  );
}

function RootNavigator() {
  const { colors, scheme } = useAppTheme();
  const status = useSessionStore((s) => s.status);
  const user = useSessionStore((s) => s.user);
  const bootstrap = useSessionStore((s) => s.bootstrap);
  const queryClient = useQueryClient();

  useEffect(() => {
    void bootstrap();
  }, [bootstrap]);

  // Ao sair (inclusive por 401), descarta o cache: o próximo usuário do aparelho não pode ver,
  // nem por um instante, projetos e versões carregados para o anterior. Neste ponto as telas
  // protegidas já foram desmontadas pelos guards.
  useEffect(() => {
    if (status === 'signedOut') {
      queryClient.clear();
    }
  }, [queryClient, status]);

  const base = scheme === 'dark' ? DarkTheme : DefaultTheme;
  const navigationTheme = {
    ...base,
    colors: {
      ...base.colors,
      primary: colors.primary,
      background: colors.background,
      card: colors.chrome,
      text: colors.text,
      border: colors.border,
    },
  };

  const signedIn = status === 'signedIn';

  return (
    <ThemeProvider value={navigationTheme}>
      <StatusBar style="light" />
      <Stack
        // Fundo padrão em todas as telas. O login tem fundo próprio e as áreas com abas
        // aplicam o fundo em cada aba (AreaTabs).
        screenLayout={({ children, route }) =>
          OWN_BACKGROUND.has(route.name) ? children : <AppBackground>{children}</AppBackground>
        }
        screenOptions={{
          headerStyle: { backgroundColor: colors.chrome },
          headerTintColor: colors.onChrome,
          headerTitleStyle: { fontWeight: '600' },
          headerBackButtonDisplayMode: 'minimal',
          contentStyle: { backgroundColor: colors.background },
        }}
      >
        {/* index decide para onde ir (login, área da equipe ou do cliente). */}
        <Stack.Screen name="index" options={{ headerShown: false }} />
        <Stack.Protected guard={status === 'signedOut'}>
          <Stack.Screen name="login" options={{ headerShown: false }} />
          <Stack.Screen name="convite" options={{ title: 'Tenho um convite' }} />
        </Stack.Protected>
        <Stack.Protected guard={canEnterArea('equipe', status, user)}>
          <Stack.Screen name="equipe" options={{ headerShown: false }} />
        </Stack.Protected>
        <Stack.Protected guard={canEnterArea('cliente', status, user)}>
          <Stack.Screen name="cliente" options={{ headerShown: false }} />
        </Stack.Protected>
        <Stack.Protected guard={signedIn}>
          <Stack.Screen name="projeto/[id]" options={{ title: 'Projeto' }} />
          <Stack.Screen name="revisao/[versionId]" options={{ title: 'Revisão' }} />
        </Stack.Protected>
        <Stack.Protected guard={signedIn && user?.role === 'ADMIN'}>
          <Stack.Screen name="projeto/novo" options={{ title: 'Novo projeto' }} />
        </Stack.Protected>
      </Stack>
      {/* Abertura animada (~3 s) por cima do app; a sessão carrega por trás enquanto isso. */}
      <IntroOverlay />
    </ThemeProvider>
  );
}
