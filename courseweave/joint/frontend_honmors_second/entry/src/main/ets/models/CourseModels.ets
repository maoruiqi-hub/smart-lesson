export interface CourseVideo {
  id: number;
  classId: number;
  uploaderId: number;
  title: string;
  description: string;
  chapterTitle: string;
  fileUrl: string;
  fileName: string;
  fileSize: number;
  mimeType: string;
  durationSeconds: number;
  sortOrder: number;
  status: string;
  createdAt: string;
}

export interface CourseResource {
  id: number;
  title: string;
  type: string;
  fileName: string;
  fileSize: number;
  fileUrl: string;
  downloadEnabled: boolean;
  sortOrder: number;
}

export interface CourseTask {
  id: number;
  title: string;
  taskType: string;
  deadlineAt: string;
  totalScore: number;
  status: string;
  score?: number;
}

export interface CourseBaseInfo {
  id: number;
  className: string;
  semester: string;
  courseInfo: Record<string, Object>;
  status: string;
}

export interface CourseOutline {
  course: CourseBaseInfo;
  videos: CourseVideo[];
  resources: CourseResource[];
  tasks: CourseTask[];
}

export interface CourseItem {
  id: number;
  className: string;
  semester: string;
  courseInfo: Record<string, Object>;
  status: string;
  resourceCount: number;
  videoCount: number;
  taskCount: number;
  completedTasks: number;
}

export interface Chapter {
  title: string;
  status: string;
}

export interface Course {
  id: number;
  title: string;
  teacher: string;
  period: string;
  progress: number;
  tag: string;
  accentColor: string;
}

export interface TaskItem {
  title: string;
  course: string;
  due: string;
}

export interface VideoProgress {
  watchedSeconds: number;
}
