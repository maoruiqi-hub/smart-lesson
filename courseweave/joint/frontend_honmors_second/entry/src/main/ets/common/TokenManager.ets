import { preferences } from '@kit.ArkData';
import { Constants } from './Constants';

const PREF_NAME = 'smart_course_prefs';

export class TokenManager {
  private static prefs: preferences.Preferences | null = null;
  private static sessionToken: string = '';
  private static sessionUser: string = '';

  static async init(context: Context): Promise<void> {
    TokenManager.prefs = await preferences.getPreferences(context, PREF_NAME);
  }

  static async getToken(): Promise<string> {
    if (TokenManager.sessionToken) return TokenManager.sessionToken;
    if (!TokenManager.prefs) return '';
    return (await TokenManager.prefs.get(Constants.TOKEN_KEY, '')) as string;
  }

  static async setToken(token: string): Promise<void> {
    TokenManager.sessionToken = '';
    if (!TokenManager.prefs) return;
    await TokenManager.prefs.put(Constants.TOKEN_KEY, token);
    await TokenManager.prefs.flush();
  }

  static async setSessionToken(token: string): Promise<void> {
    TokenManager.sessionToken = token;
    if (!TokenManager.prefs) return;
    await TokenManager.prefs.delete(Constants.TOKEN_KEY);
    await TokenManager.prefs.flush();
  }

  static async removeToken(): Promise<void> {
    TokenManager.sessionToken = '';
    if (!TokenManager.prefs) return;
    await TokenManager.prefs.delete(Constants.TOKEN_KEY);
    await TokenManager.prefs.flush();
  }

  static async getUser(): Promise<string> {
    if (TokenManager.sessionUser) return TokenManager.sessionUser;
    if (!TokenManager.prefs) return '';
    return (await TokenManager.prefs.get(Constants.USER_KEY, '')) as string;
  }

  static async setUser(userJson: string): Promise<void> {
    TokenManager.sessionUser = '';
    if (!TokenManager.prefs) return;
    await TokenManager.prefs.put(Constants.USER_KEY, userJson);
    await TokenManager.prefs.flush();
  }

  static async setSessionUser(userJson: string): Promise<void> {
    TokenManager.sessionUser = userJson;
    if (!TokenManager.prefs) return;
    await TokenManager.prefs.delete(Constants.USER_KEY);
    await TokenManager.prefs.flush();
  }

  static async removeUser(): Promise<void> {
    TokenManager.sessionUser = '';
    if (!TokenManager.prefs) return;
    await TokenManager.prefs.delete(Constants.USER_KEY);
    await TokenManager.prefs.flush();
  }

  static async getRememberLogin(): Promise<boolean> {
    if (!TokenManager.prefs) return true;
    return (await TokenManager.prefs.get(Constants.REMEMBER_LOGIN_KEY, true)) as boolean;
  }

  static async setRememberLogin(remember: boolean): Promise<void> {
    if (!TokenManager.prefs) return;
    await TokenManager.prefs.put(Constants.REMEMBER_LOGIN_KEY, remember);
    await TokenManager.prefs.flush();
  }

  static async getRememberUsername(): Promise<string> {
    if (!TokenManager.prefs) return '';
    return (await TokenManager.prefs.get(Constants.REMEMBER_USERNAME_KEY, '')) as string;
  }

  static async setRememberUsername(username: string): Promise<void> {
    if (!TokenManager.prefs) return;
    await TokenManager.prefs.put(Constants.REMEMBER_USERNAME_KEY, username);
    await TokenManager.prefs.flush();
  }

  static async removeRememberUsername(): Promise<void> {
    if (!TokenManager.prefs) return;
    await TokenManager.prefs.delete(Constants.REMEMBER_USERNAME_KEY);
    await TokenManager.prefs.flush();
  }

  static async clearAll(): Promise<void> {
    await TokenManager.removeToken();
    await TokenManager.removeUser();
  }
}
