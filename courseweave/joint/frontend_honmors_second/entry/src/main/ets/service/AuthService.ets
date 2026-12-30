import { HttpUtil } from '../common/HttpUtil';
import { TokenManager } from '../common/TokenManager';
import { LoginData, UserInfo } from '../models/User';

export interface LoginRequest {
  username: string;
  password: string;
}

export interface RegisterRequest {
  userType: string;
  school: string;
  studentNo?: string;
  teacherNo?: string;
  email: string;
  code: string;
  password: string;
  confirmPassword: string;
  realName?: string;
}

export interface VerificationCodeRequest {
  email: string;
  purpose: string;
}

export interface UpdateProfileRequest {
  realName?: string;
  email?: string;
  emailCode?: string;
  avatarUrl?: string;
  school?: string;
  department?: string;
  title?: string;
}

export interface ChangePasswordRequest {
  oldPassword: string;
  newPassword: string;
  confirmPassword: string;
}

export interface ResetPasswordRequest {
  email: string;
  code: string;
  password: string;
  confirmPassword: string;
}

export class AuthService {
  static async login(username: string, password: string, rememberLogin: boolean = true): Promise<UserInfo> {
    const loginReq: LoginRequest = { username: username, password: password };
    const result = await HttpUtil.post<LoginData>('/api/auth/login', loginReq);
    if (rememberLogin) {
      await TokenManager.setToken(result.data.token);
      await TokenManager.setUser(JSON.stringify(result.data.user));
    } else {
      await TokenManager.setSessionToken(result.data.token);
      await TokenManager.setSessionUser(JSON.stringify(result.data.user));
    }
    return result.data.user;
  }

  static async register(params: RegisterRequest): Promise<UserInfo> {
    const result = await HttpUtil.post<LoginData>('/api/auth/register', params);
    await TokenManager.setToken(result.data.token);
    await TokenManager.setUser(JSON.stringify(result.data.user));
    return result.data.user;
  }

  static async sendVerificationCode(email: string, purpose: string): Promise<void> {
    const req: VerificationCodeRequest = { email: email, purpose: purpose };
    await HttpUtil.post<void>('/api/auth/verification-code', req);
  }

  static async resetPassword(email: string, code: string, password: string, confirmPassword: string): Promise<void> {
    const req: ResetPasswordRequest = {
      email: email,
      code: code,
      password: password,
      confirmPassword: confirmPassword
    };
    await HttpUtil.post<void>('/api/auth/reset-password', req);
  }

  static async getMe(): Promise<UserInfo> {
    const result = await HttpUtil.get<UserInfo>('/api/auth/me');
    await TokenManager.setUser(JSON.stringify(result.data));
    return result.data;
  }

  static async updateProfile(data: UpdateProfileRequest): Promise<UserInfo> {
    const result = await HttpUtil.put<UserInfo>('/api/auth/users/me', data);
    await TokenManager.setUser(JSON.stringify(result.data));
    return result.data;
  }

  static async changePassword(oldPassword: string, newPassword: string, confirmPassword: string): Promise<void> {
    const req: ChangePasswordRequest = { oldPassword: oldPassword, newPassword: newPassword, confirmPassword: confirmPassword };
    await HttpUtil.put<void>('/api/auth/users/me/password', req);
  }

  static async logout(): Promise<void> {
    await TokenManager.clearAll();
  }

  static async isLoggedIn(): Promise<boolean> {
    const token = await TokenManager.getToken();
    return token !== '';
  }

  static async getCachedUser(): Promise<UserInfo | null> {
    const userJson = await TokenManager.getUser();
    if (!userJson) return null;
    try {
      return JSON.parse(userJson) as UserInfo;
    } catch {
      return null;
    }
  }
}
