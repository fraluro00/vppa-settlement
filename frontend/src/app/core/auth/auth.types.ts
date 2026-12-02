export interface AuthState {
  token: string;
  username: string;
  role: 'ADMIN' | 'VIEWER';
  expiresAt: number; // Date.now() + expiresIn * 1000
}

export interface LoginResponse {
  token: string;
  role: string;
  /** Nombre canónico del usuario; los servidores anteriores no lo envían. */
  username?: string;
  expiresIn: number;
}
