import type { Me, UserRole } from '@/api/types';

/** Área do app por papel: a equipe QWERTY (admin e staff) e os usuários do cliente. */
export type AppArea = 'equipe' | 'cliente';

export type SessionStatus = 'loading' | 'signedOut' | 'signedIn';

export function isStaffRole(role: UserRole): boolean {
  return role === 'ADMIN' || role === 'STAFF';
}

export function areaForRole(role: UserRole): AppArea {
  return isStaffRole(role) ? 'equipe' : 'cliente';
}

/**
 * Rota inicial depois do login. Retorna null enquanto a sessão ainda está carregando,
 * para o app mostrar a tela de abertura em vez de piscar o login.
 */
export function homeRouteFor(status: SessionStatus, user: Me | null): '/login' | '/equipe' | '/cliente' | null {
  if (status === 'loading') {
    return null;
  }
  if (status === 'signedOut' || !user) {
    return '/login';
  }
  return areaForRole(user.role) === 'equipe' ? '/equipe' : '/cliente';
}

/** Pode entrar na área? Usado nos guards do Expo Router (Stack.Protected). */
export function canEnterArea(area: AppArea, status: SessionStatus, user: Me | null): boolean {
  return status === 'signedIn' && user !== null && areaForRole(user.role) === area;
}

export const ROLE_LABELS: Record<UserRole, string> = {
  ADMIN: 'Administrador',
  STAFF: 'Equipe QWERTY',
  CLIENT: 'Cliente',
};
