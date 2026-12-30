export class Constants {
  // 后端地址
  static readonly BASE_URL: string = 'http://172.18.182.73:8080';

  // 颜色规范（与 Web 端统一）
  static readonly PRIMARY_COLOR: string = '#3B6CFF';
  static readonly PRIMARY_HOVER: string = '#2955D9';
  static readonly PRIMARY_TINT: string = '#EEF4FF';
  static readonly PRIMARY_SOFT: string = '#DDE8FF';
  static readonly AI_PURPLE: string = '#8B5CF6';

  static readonly TEXT_MAIN: string = '#1E293B';
  static readonly TEXT_REGULAR: string = '#475569';
  static readonly TEXT_SECONDARY: string = '#94A3B8';
  static readonly TEXT_MUTED: string = '#64748B';

  static readonly BORDER_COLOR: string = '#E2E8F0';
  static readonly CARD_BORDER: string = '#E6EBF2';
  static readonly BG_PAGE: string = '#F4F6F9';
  static readonly BG_MUTED: string = '#F8FAFD';
  static readonly BG_WHITE: string = '#FFFFFF';

  static readonly SUCCESS_COLOR: string = '#10B981';
  static readonly SUCCESS_TINT: string = '#EAFBF4';
  static readonly WARNING_COLOR: string = '#F97316';
  static readonly WARNING_TINT: string = '#FFF4E8';
  static readonly DANGER_COLOR: string = '#F53F3F';
  static readonly DANGER_TINT: string = '#FFF0F0';

  // Token 存储 key
  static readonly TOKEN_KEY: string = 'auth_token';
  static readonly USER_KEY: string = 'user_info';
  static readonly REMEMBER_LOGIN_KEY: string = 'remember_login';
  static readonly REMEMBER_USERNAME_KEY: string = 'remember_username';
}
