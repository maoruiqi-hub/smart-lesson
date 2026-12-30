import { http } from '@kit.NetworkKit';
import { Constants } from './Constants';
import { TokenManager } from './TokenManager';

export interface ApiResponse<T> {
  code: number;
  message: string;
  data: T;
}

export class HttpUtil {
  private static buildUrl(path: string): string {
    return `${Constants.BASE_URL}${path}`;
  }

  private static async getHeaders(): Promise<Record<string, string>> {
    const headers: Record<string, string> = {
      'Content-Type': 'application/json',
    };
    const token = await TokenManager.getToken();
    if (token) {
      headers['Authorization'] = `Bearer ${token}`;
    }
    return headers;
  }

  static async get<T>(path: string, params?: Record<string, string | number>): Promise<ApiResponse<T>> {
    let url = HttpUtil.buildUrl(path);
    if (params) {
      const keys = Object.keys(params);
      const queryParts: string[] = [];
      for (const key of keys) {
        const value = params[key];
        if (value !== undefined && value !== null && value !== '') {
          queryParts.push(`${key}=${encodeURIComponent(String(value))}`);
        }
      }
      if (queryParts.length > 0) {
        url += `?${queryParts.join('&')}`;
      }
    }

    const httpRequest = http.createHttp();
    try {
      const headers = await HttpUtil.getHeaders();
      const response = await httpRequest.request(url, {
        method: http.RequestMethod.GET,
        header: headers,
        readTimeout: 15000,
        connectTimeout: 10000,
      });

      const result = JSON.parse(response.result as string) as ApiResponse<T>;
      if (result.code !== 200) {
        throw new Error(result.message || '请求失败');
      }
      return result;
    } finally {
      httpRequest.destroy();
    }
  }

  static async post<T>(path: string, body?: object): Promise<ApiResponse<T>> {
    const url = HttpUtil.buildUrl(path);
    const httpRequest = http.createHttp();
    try {
      const headers = await HttpUtil.getHeaders();
      const response = await httpRequest.request(url, {
        method: http.RequestMethod.POST,
        header: headers,
        extraData: body ? JSON.stringify(body) : undefined,
        readTimeout: 15000,
        connectTimeout: 10000,
      });

      const result = JSON.parse(response.result as string) as ApiResponse<T>;
      if (result.code !== 200) {
        throw new Error(result.message || '请求失败');
      }
      return result;
    } finally {
      httpRequest.destroy();
    }
  }

  static async put<T>(path: string, body?: object): Promise<ApiResponse<T>> {
    const url = HttpUtil.buildUrl(path);
    const httpRequest = http.createHttp();
    try {
      const headers = await HttpUtil.getHeaders();
      const response = await httpRequest.request(url, {
        method: http.RequestMethod.PUT,
        header: headers,
        extraData: body ? JSON.stringify(body) : undefined,
        readTimeout: 15000,
        connectTimeout: 10000,
      });

      const result = JSON.parse(response.result as string) as ApiResponse<T>;
      if (result.code !== 200) {
        throw new Error(result.message || '请求失败');
      }
      return result;
    } finally {
      httpRequest.destroy();
    }
  }
}
