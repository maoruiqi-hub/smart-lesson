import { HttpUtil } from '../common/HttpUtil';
import { CourseItem, CourseOutline, CourseVideo, VideoProgress } from '../models/CourseModels';

export interface VideoLogRequest {
  studentId: number;
  playStartSecond: number;
  playEndSecond: number;
  watchedSeconds: number;
  actionType: string;
}

export interface JoinClassRequest {
  inviteCode: string;
}

export class CourseService {
  static async getMyCourses(): Promise<CourseItem[]> {
    const result = await HttpUtil.get<CourseItem[]>('/api/student/courses');
    return result.data;
  }

  static async getCourseOutline(classId: number): Promise<CourseOutline> {
    const result = await HttpUtil.get<CourseOutline>(`/api/student/courses/${classId}/outline`);
    return result.data;
  }

  static async getVideoDetail(videoId: number): Promise<CourseVideo> {
    const result = await HttpUtil.get<CourseVideo>(`/api/videos/${videoId}`);
    return result.data;
  }

  static async getVideoProgress(videoId: number): Promise<VideoProgress> {
    const result = await HttpUtil.get<VideoProgress>(`/api/videos/${videoId}/progress`);
    return result.data;
  }

  static async createVideoLog(videoId: number, data: VideoLogRequest): Promise<void> {
    await HttpUtil.post<void>(`/api/videos/${videoId}/logs`, data);
  }

  static async joinByInviteCode(inviteCode: string): Promise<CourseItem> {
    const req: JoinClassRequest = { inviteCode: inviteCode };
    const result = await HttpUtil.post<CourseItem>('/api/classes/join', req);
    return result.data;
  }

  static formatDuration(seconds: number | null): string {
    if (!seconds) return '';
    const m = Math.floor(seconds / 60);
    const s = seconds % 60;
    return `${m}:${s.toString().padStart(2, '0')}`;
  }

  static formatFileSize(bytes: number | null): string {
    if (!bytes) return '';
    if (bytes < 1024) return `${bytes} B`;
    if (bytes < 1024 * 1024) return `${(bytes / 1024).toFixed(1)} KB`;
    return `${(bytes / (1024 * 1024)).toFixed(1)} MB`;
  }
}
