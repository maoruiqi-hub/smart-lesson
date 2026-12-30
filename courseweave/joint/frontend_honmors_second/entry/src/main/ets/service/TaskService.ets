import { HttpUtil } from '../common/HttpUtil';

export interface LearningTask {
  id: number;
  classId: number;
  creatorId: number;
  taskTitle: string;
  taskType: string;
  description: string;
  startAt: string;
  deadlineAt: string;
  submitMethod: string;
  totalScore: number;
  allowLateSubmit: boolean;
  status: string;
  createdAt: string;
}

export interface TaskSubmission {
  id: number;
  taskId: number;
  studentId: number;
  submitText: string;
  submitFileUrl: string;
  submitFileName: string;
  submitAt: string;
  status: string;
  score: number;
  teacherComment: string;
  gradedAt: string;
}

export interface PageResult<T> {
  records: T[];
  page: number;
  pageSize: number;
  total: number;
}

export interface TaskQueryParams {
  classId?: number;
  taskType?: string;
  status?: string;
  page?: number;
  pageSize?: number;
}

export interface TaskSubmitData {
  studentId: number;
  submitText?: string;
  submitFileUrl?: string;
  submitFileName?: string;
}

export class TaskService {
  static async getTasks(params?: TaskQueryParams): Promise<PageResult<LearningTask>> {
    const result = await HttpUtil.get<PageResult<LearningTask>>('/api/tasks', params as Record<string, string | number>);
    return result.data;
  }

  static async getTaskDetail(taskId: number): Promise<LearningTask> {
    const result = await HttpUtil.get<LearningTask>(`/api/tasks/${taskId}`);
    return result.data;
  }

  static async submitTask(taskId: number, data: TaskSubmitData): Promise<TaskSubmission> {
    const result = await HttpUtil.post<TaskSubmission>(`/api/tasks/${taskId}/submissions`, data);
    return result.data;
  }

  static formatDeadline(time: string): string {
    if (!time) return '无截止日期';
    const d = new Date(time);
    const now = new Date();
    const diffMs = d.getTime() - now.getTime();
    const diffHours = Math.round(diffMs / (1000 * 60 * 60));
    if (diffHours < 0) return '已过期';
    if (diffHours < 24) return `今天 ${d.getHours().toString().padStart(2, '0')}:${d.getMinutes().toString().padStart(2, '0')}`;
    if (diffHours < 48) return `明天 ${d.getHours().toString().padStart(2, '0')}:${d.getMinutes().toString().padStart(2, '0')}`;
    return `${(d.getMonth() + 1).toString().padStart(2, '0')}-${d.getDate().toString().padStart(2, '0')}`;
  }

  static getTaskTypeLabel(taskType: string): string {
    switch (taskType) {
      case 'HOMEWORK': return '作业';
      case 'EXAM': return '测验';
      case 'READING': return '阅读';
      case 'VIDEO': return '视频';
      default: return taskType;
    }
  }

  static getStatusLabel(status: string): string {
    switch (status) {
      case 'completed': return '已完成';
      case 'in-progress': return '进行中';
      case 'overdue': return '已逾期';
      default: return '待完成';
    }
  }

  static getStatusColor(status: string): string {
    switch (status) {
      case 'completed': return '#10B981';
      case 'in-progress': return '#3B6CFF';
      case 'overdue': return '#F53F3F';
      default: return '#94A3B8';
    }
  }

  static getTaskTypeColor(taskType: string): string {
    switch (taskType) {
      case 'HOMEWORK': return '#F97316';
      case 'EXAM': return '#3B6CFF';
      default: return '#94A3B8';
    }
  }
}
