import { apiRequest, setStoredToken, USE_MOCK_API } from './client';
import { API_ENDPOINTS } from './endpoints';
import type { AuthUser, LoginRequest, LoginResponse, UserRole } from './types';

const MOCK_USER_STORAGE_KEY = 'cie_co_mock_user';

const MOCK_USERS: Record<UserRole, AuthUser> = {
  FACULTY: {
    id: 'usr-faculty-01',
    username: 'ananya.sharma',
    fullName: 'Dr. Ananya Sharma',
    email: 'ananya.sharma@institution.edu',
    role: 'FACULTY',
    departmentCode: 'CSE',
    departmentName: 'Computer Science & Engineering',
    designation: 'Associate Professor',
  },
  HOD: {
    id: 'usr-hod-01',
    username: 'rajesh.kulkarni',
    fullName: 'Prof. Rajesh Kulkarni',
    email: 'hod.cse@institution.edu',
    role: 'HOD',
    departmentCode: 'CSE',
    departmentName: 'Computer Science & Engineering',
    designation: 'Head of Department',
  },
  ADMIN: {
    id: 'usr-admin-01',
    username: 'iqac.admin',
    fullName: 'Meera Deshmukh',
    email: 'admin@institution.edu',
    role: 'ADMIN',
    departmentCode: 'IQAC',
    departmentName: 'Academic Quality & Administration',
    designation: 'System Administrator',
  },
};

function readMockUser(): AuthUser | null {
  try {
    const raw = window.localStorage.getItem(MOCK_USER_STORAGE_KEY);
    return raw ? (JSON.parse(raw) as AuthUser) : null;
  } catch {
    return null;
  }
}

function saveMockUser(user: AuthUser | null): void {
  try {
    if (user) {
      window.localStorage.setItem(MOCK_USER_STORAGE_KEY, JSON.stringify(user));
    } else {
      window.localStorage.removeItem(MOCK_USER_STORAGE_KEY);
    }
  } catch {
    // Ignore storage errors
  }
}

export async function login(credentials: LoginRequest): Promise<LoginResponse> {
  if (USE_MOCK_API) {
    await new Promise((resolve) => setTimeout(resolve, 420));
    const baseUser = MOCK_USERS[credentials.role];
    const normalizedUsername = credentials.username.trim();
    const user: AuthUser = {
      ...baseUser,
      username: normalizedUsername || baseUser.username,
    };
    setStoredToken(`demo-jwt-${credentials.role.toLowerCase()}`);
    saveMockUser(user);
    return { token: `demo-jwt-${credentials.role.toLowerCase()}`, user };
  }

  const response = await apiRequest<LoginResponse>(API_ENDPOINTS.auth.login, {
    method: 'POST',
    body: credentials,
  });

  if (response.token) {
    setStoredToken(response.token);
  }
  return response;
}

export async function fetchCurrentUser(): Promise<AuthUser | null> {
  if (USE_MOCK_API) {
    return readMockUser();
  }

  try {
    return await apiRequest<AuthUser>(API_ENDPOINTS.auth.me, { method: 'GET' });
  } catch {
    return null;
  }
}

export async function logout(): Promise<void> {
  if (!USE_MOCK_API) {
    try {
      await apiRequest<void>(API_ENDPOINTS.auth.logout, { method: 'POST' });
    } catch {
      // Clear local session even if server session already expired
    }
  }
  setStoredToken(null);
  saveMockUser(null);
}

export function getDemoAccountHint(role: UserRole): { username: string; department: string } {
  const user = MOCK_USERS[role];
  return {
    username: user.username,
    department: user.departmentName ?? 'Institution',
  };
}
