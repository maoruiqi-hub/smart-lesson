import { Constants } from '../common/Constants';

export class StudentUi {
  static statusBg(status: string): string {
    switch (status) {
      case 'completed':
      case 'SUBMITTED':
      case 'GRADED':
        return Constants.SUCCESS_TINT;
      case 'in-progress':
      case 'todo':
      case 'PUBLISHED':
        return Constants.PRIMARY_TINT;
      case 'overdue':
        return Constants.DANGER_TINT;
      default:
        return Constants.BG_MUTED;
    }
  }

  static statusColor(status: string): string {
    switch (status) {
      case 'completed':
      case 'SUBMITTED':
      case 'GRADED':
        return Constants.SUCCESS_COLOR;
      case 'in-progress':
      case 'todo':
      case 'PUBLISHED':
        return Constants.PRIMARY_COLOR;
      case 'overdue':
        return Constants.DANGER_COLOR;
      default:
        return Constants.TEXT_MUTED;
    }
  }

  static resourceColor(type: string): string {
    switch (type) {
      case 'PPT':
        return '#3B6CFF';
      case 'PDF':
      case 'DOC':
        return '#10B981';
      case 'CODE':
        return '#F97316';
      case 'LINK':
        return '#8B5CF6';
      default:
        return '#64748B';
    }
  }

  static resourceLabel(type: string): string {
    switch (type) {
      case 'PPT':
        return '课件';
      case 'PDF':
      case 'DOC':
        return '文档';
      case 'CODE':
        return '代码';
      case 'LINK':
        return '链接';
      default:
        return type || '资料';
    }
  }

  static courseName(courseInfo: Record<string, Object>, fallback: string): string {
    if (courseInfo && courseInfo['courseName']) {
      return courseInfo['courseName'] as string;
    }
    return fallback;
  }
}
