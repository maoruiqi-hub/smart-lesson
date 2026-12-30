export interface QuickAction {
  title: string;
  desc: string;
  route: string;
  color: string;
}

export interface ReportMetric {
  label: string;
  value: string;
  trend: string;
  color: string;
}

export interface WeakPoint {
  title: string;
  desc: string;
  level: string;
}

export interface ReportCourse {
  name: string;
  progress: number;
  note: string;
}

export interface WeekBar {
  day: string;
  value: number;
}

export interface QaMessage {
  role: string;
  content: string;
  time: string;
}

export interface DemoResource {
  id: number;
  title: string;
  course: string;
  type: string;
  size: string;
  updatedAt: string;
}

export class StudentMockData {
  static readonly quickActions: QuickAction[] = [
    { title: '资源学习', desc: '查看课件与资料', route: 'pages/ResourcesPage', color: '#3B6CFF' },
    { title: '学习报告', desc: '查看进度和建议', route: 'pages/ReportPage', color: '#10B981' },
    { title: '互动答疑', desc: '记录问题与思路', route: 'pages/QaPage', color: '#8B5CF6' },
  ];

  static readonly reportMetrics: ReportMetric[] = [
    { label: '本周学习', value: '8.5h', trend: '比上周多 1.2h', color: '#3B6CFF' },
    { label: '任务完成', value: '82%', trend: '还有 2 项待处理', color: '#10B981' },
    { label: '连续学习', value: '6天', trend: '保持节奏很好', color: '#F97316' },
  ];

  static readonly reportCourses: ReportCourse[] = [
    { name: '软件工程实践', progress: 76, note: '需求分析和原型部分掌握较好' },
    { name: '数据库系统设计', progress: 58, note: '建议复习事务与索引优化' },
    { name: '移动应用开发', progress: 84, note: '视频学习进度稳定' },
  ];

  static readonly weakPoints: WeakPoint[] = [
    { title: '数据库事务隔离', desc: '最近测验相关题目正确率偏低，建议回看章节视频。', level: '重点复习' },
    { title: '需求边界描述', desc: '作业反馈中多次出现范围表达不清，可以参考优秀案例。', level: '继续加强' },
    { title: '移动端状态管理', desc: '代码题完成度不错，注意异步错误状态处理。', level: '保持练习' },
  ];

  static readonly weekBars: WeekBar[] = [
    { day: '一', value: 42 },
    { day: '二', value: 68 },
    { day: '三', value: 56 },
    { day: '四', value: 80 },
    { day: '五', value: 62 },
    { day: '六', value: 34 },
    { day: '日', value: 48 },
  ];

  static readonly qaMessages: QaMessage[] = [
    { role: 'assistant', content: '你可以把学习中卡住的问题记录在这里，我会先帮你整理思路。', time: '09:20' },
    { role: 'student', content: '数据库索引什么时候会失效？', time: '10:12' },
    { role: 'assistant', content: '常见情况包括对索引列做函数处理、隐式类型转换、最左前缀不满足，以及低选择度字段被优化器放弃。', time: '10:13' },
  ];

  static readonly demoResources: DemoResource[] = [
    { id: 1, title: '需求分析模板', course: '软件工程实践', type: 'DOC', size: '248 KB', updatedAt: '06-21' },
    { id: 2, title: '数据库事务课件', course: '数据库系统设计', type: 'PPT', size: '2.4 MB', updatedAt: '06-22' },
    { id: 3, title: '移动端页面状态示例', course: '移动应用开发', type: 'CODE', size: '86 KB', updatedAt: '06-24' },
    { id: 4, title: '课程参考阅读', course: '软件工程实践', type: 'LINK', size: '在线链接', updatedAt: '06-25' },
  ];

  static getGreeting(): string {
    const hour = new Date().getHours();
    if (hour < 12) {
      return '上午好';
    }
    if (hour < 18) {
      return '下午好';
    }
    return '晚上好';
  }
}
