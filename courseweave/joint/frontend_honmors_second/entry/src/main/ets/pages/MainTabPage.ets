import { router } from '@kit.ArkUI';
import { Constants } from '../common/Constants';
import { StudentMockData, QuickAction } from '../common/StudentMockData';
import { StudentUi } from '../components/StudentUi';
import { AuthService } from '../service/AuthService';
import { UserInfo } from '../models/User';
import { HttpUtil } from '../common/HttpUtil';
import { CourseService } from '../service/CourseService';
import { TaskService, LearningTask } from '../service/TaskService';
import { CourseItem } from '../models/CourseModels';

interface Reminder {
  type: string;
  title: string;
  description: string;
  time: string;
  link: string;
}

interface WeeklyOverview {
  weeklyStudyHours: number;
  continuousStudyDays: number;
  studyDaysThisWeek: number;
  generatedAt: string;
}

@Entry
@Component
struct MainTabPage {
  @State activeTab: string = 'home';
  @State activeTaskFilter: string = 'all';
  @State user: UserInfo | null = null;
  @State courses: CourseItem[] = [];
  @State reminders: Reminder[] = [];
  @State tasks: LearningTask[] = [];
  @State weeklyOverview: WeeklyOverview = {
    weeklyStudyHours: 0,
    continuousStudyDays: 0,
    studyDaysThisWeek: 0,
    generatedAt: ''
  };
  @State loading: boolean = true;
  @State inviteCode: string = '';
  @State joinMsg: string = '';
  @State joinLoading: boolean = false;

  async aboutToAppear(): Promise<void> {
    this.user = await AuthService.getCachedUser();
    await this.loadData();
  }

  async loadData(): Promise<void> {
    this.loading = true;
    try {
      this.courses = await CourseService.getMyCourses();

      try {
        const remindersRes = await HttpUtil.get<Reminder[]>('/api/student/reminders');
        this.reminders = remindersRes.data;
      } catch (e) {
        this.reminders = [];
      }

      try {
        const overviewRes = await HttpUtil.get<WeeklyOverview>('/api/student/weekly-overview');
        this.weeklyOverview = overviewRes.data;
      } catch (e) {
        this.weeklyOverview = {
          weeklyStudyHours: 0,
          continuousStudyDays: 0,
          studyDaysThisWeek: 0,
          generatedAt: ''
        };
      }

      const tasksRes = await TaskService.getTasks({ pageSize: 20 });
      this.tasks = tasksRes.records;
    } catch (e) {
      console.error('加载数据失败', JSON.stringify(e));
    } finally {
      this.loading = false;
    }
  }

  build() {
    Column() {
      if (this.loading) {
        this.LoadingState()
      } else {
        Scroll() {
          Column({ space: 16 }) {
            if (this.activeTab === 'home') {
              this.HomeContent()
            } else if (this.activeTab === 'courses') {
              this.CoursesContent()
            } else if (this.activeTab === 'tasks') {
              this.TasksContent()
            } else {
              this.MineContent()
            }
          }
          .width('100%')
          .constraintSize({ minHeight: '100%' })
          .justifyContent(FlexAlign.Start)
          .padding({ left: 16, right: 16, top: 18, bottom: 96 })
        }
        .layoutWeight(1)
        .backgroundColor(Constants.BG_PAGE)
      }

      this.BottomTabs()
    }
    .width('100%')
    .height('100%')
    .backgroundColor(Constants.BG_PAGE)
  }

  @Builder
  LoadingState() {
    Column({ space: 10 }) {
      Text('加载学习空间')
        .fontSize(16)
        .fontWeight(FontWeight.Medium)
        .fontColor(Constants.TEXT_MAIN)
      Text('正在同步课程、任务和提醒')
        .fontSize(13)
        .fontColor(Constants.TEXT_MUTED)
    }
    .width('100%')
    .layoutWeight(1)
    .justifyContent(FlexAlign.Center)
    .alignItems(HorizontalAlign.Center)
  }

  @Builder
  HomeContent() {
    Column({ space: 16 }) {
      this.LearnerCard()
      this.MetricsRow()
      this.QuickActions()
      this.TodayTasks()
      this.ContinueLearning()
      this.Reminders()
    }
    .width('100%')
    .alignItems(HorizontalAlign.Start)
  }

  @Builder
  LearnerCard() {
    Column({ space: 12 }) {
      Row() {
        Column({ space: 4 }) {
          Text(this.user?.profile?.school || '文枢学习空间')
            .fontSize(13)
            .fontColor('#C7D2FE')
          Text(this.user?.profile?.studentNo ? `学号 ${this.user?.profile?.studentNo}` : '把今天的学习任务先完成')
            .fontSize(20)
            .fontWeight(FontWeight.Bold)
            .fontColor('#FFFFFF')
        }
        .alignItems(HorizontalAlign.Start)
        .layoutWeight(1)
      }
      .width('100%')

      Row({ space: 12 }) {
        this.HeroMiniStat('课程', `${this.courses.length}`)
        this.HeroMiniStat('待办', `${this.getTodoCount()}`)
        this.HeroMiniStat('完成率', this.getCompletionRate())
      }
      .width('100%')
    }
    .width('100%')
    .padding(18)
    .backgroundColor(Constants.PRIMARY_COLOR)
    .borderRadius(16)
  }

  @Builder
  HeroMiniStat(label: string, value: string) {
    Column({ space: 3 }) {
      Text(value)
        .fontSize(18)
        .fontWeight(FontWeight.Bold)
        .fontColor('#FFFFFF')
      Text(label)
        .fontSize(11)
        .fontColor('#DDE8FF')
    }
    .layoutWeight(1)
    .height(54)
    .justifyContent(FlexAlign.Center)
    .backgroundColor('#26FFFFFF')
    .borderRadius(12)
  }

  @Builder
  MetricsRow() {
    Row({ space: 10 }) {
      this.StatCard('课程', `${this.courses.length}`, Constants.PRIMARY_COLOR, Constants.PRIMARY_TINT)
      this.StatCard('待办', `${this.getTodoCount()}`, Constants.WARNING_COLOR, Constants.WARNING_TINT)
      this.StatCard('完成率', this.getCompletionRate(), Constants.SUCCESS_COLOR, Constants.SUCCESS_TINT)
    }
    .width('100%')
  }

  @Builder
  QuickActions() {
    Column({ space: 12 }) {
      this.SectionHeader('快捷入口', '')
      Row({ space: 10 }) {
        ForEach(StudentMockData.quickActions, (item: QuickAction) => {
          Column({ space: 7 }) {
            Text(item.title)
              .fontSize(14)
              .fontWeight(FontWeight.Bold)
              .fontColor(Constants.TEXT_MAIN)
              .maxLines(1)
            Text(item.desc)
              .fontSize(11)
              .fontColor(Constants.TEXT_MUTED)
              .maxLines(1)
              .textOverflow({ overflow: TextOverflow.Ellipsis })
          }
          .layoutWeight(1)
          .height(82)
          .padding(12)
          .alignItems(HorizontalAlign.Start)
          .justifyContent(FlexAlign.Center)
          .backgroundColor(Constants.BG_WHITE)
          .border({ width: 1, color: Constants.CARD_BORDER })
          .borderRadius(12)
          .onClick(() => {
            router.pushUrl({ url: item.route });
          })
        }, (item: QuickAction) => item.title)
      }
      .width('100%')
    }
    .width('100%')
  }

  @Builder
  TodayTasks() {
    Column({ space: 12 }) {
      this.SectionHeader('今日待办', '全部')

      if (this.tasks.length === 0) {
        this.EmptyState('暂无待办', '当前没有需要处理的任务')
      } else {
        ForEach(this.tasks.slice(0, 3), (task: LearningTask) => {
          this.TaskRow(task)
        }, (task: LearningTask) => task.id.toString())
      }
    }
    .width('100%')
    .padding(16)
    .backgroundColor(Constants.BG_WHITE)
    .borderRadius(16)
  }

  @Builder
  ContinueLearning() {
    Column({ space: 12 }) {
      this.SectionHeader('继续学习', '')
      if (this.courses.length === 0) {
        this.EmptyState('还没有课程', '在课程页输入邀请码加入班级')
      } else {
        Column({ space: 10 }) {
          Text(StudentUi.courseName(this.courses[0].courseInfo, this.courses[0].className))
            .fontSize(17)
            .fontWeight(FontWeight.Bold)
            .fontColor(Constants.TEXT_MAIN)
            .width('100%')
          Text(`${this.courses[0].videoCount} 个视频 · ${this.courses[0].resourceCount} 个资源 · ${this.courses[0].taskCount} 个任务`)
            .fontSize(12)
            .fontColor(Constants.TEXT_MUTED)
            .width('100%')
          Progress({ value: this.getCourseProgress(this.courses[0]), total: 100, type: ProgressType.Linear })
            .width('100%')
            .height(6)
            .color(Constants.PRIMARY_COLOR)
            .backgroundColor(Constants.PRIMARY_SOFT)
          Button('进入课程')
            .type(ButtonType.Capsule)
            .height(38)
            .fontSize(13)
            .fontColor('#FFFFFF')
            .backgroundColor(Constants.PRIMARY_COLOR)
            .onClick(() => {
              router.pushUrl({ url: 'pages/CourseDetail', params: { classId: this.courses[0].id } });
            })
        }
        .width('100%')
        .padding(14)
        .backgroundColor(Constants.BG_MUTED)
        .borderRadius(12)
      }
    }
    .width('100%')
    .padding(16)
    .backgroundColor(Constants.BG_WHITE)
    .borderRadius(16)
  }

  @Builder
  Reminders() {
    Column({ space: 12 }) {
      this.SectionHeader('学习提醒', '')
      if (this.reminders.length === 0) {
        this.EmptyState('暂无提醒', '新的成绩、任务和课程更新会出现在这里')
      } else {
        ForEach(this.reminders.slice(0, 4), (item: Reminder) => {
          Row({ space: 10 }) {
            Column()
              .width(7)
              .height(7)
              .borderRadius(4)
              .backgroundColor(this.getReminderColor(item.type))
            Column({ space: 3 }) {
              Text(item.title)
                .fontSize(14)
                .fontWeight(FontWeight.Medium)
                .fontColor(Constants.TEXT_MAIN)
              Text(item.description)
                .fontSize(12)
                .fontColor(Constants.TEXT_MUTED)
                .maxLines(1)
                .textOverflow({ overflow: TextOverflow.Ellipsis })
            }
            .alignItems(HorizontalAlign.Start)
            .layoutWeight(1)
            Text(this.formatTime(item.time))
              .fontSize(11)
              .fontColor(Constants.TEXT_SECONDARY)
          }
          .width('100%')
          .padding({ top: 8, bottom: 8 })
        }, (item: Reminder) => item.title + item.time)
      }
    }
    .width('100%')
    .padding(16)
    .backgroundColor(Constants.BG_WHITE)
    .borderRadius(16)
  }

  @Builder
  CoursesContent() {
    Column({ space: 16 }) {
      this.PageTitle('我的课程', '')
      this.CoursesOverview()
      this.JoinCourseCard()

      if (this.courses.length === 0) {
        this.EmptyState('暂无课程', '输入教师提供的邀请码即可加入班级')
      } else {
        ForEach(this.courses, (course: CourseItem) => {
          this.CourseCard(course)
        }, (course: CourseItem) => course.id.toString())
      }
    }
    .width('100%')
  }

  @Builder
  CoursesOverview() {
    Row({ space: 10 }) {
      this.StatCard('已加入', `${this.courses.length}`, Constants.PRIMARY_COLOR, Constants.PRIMARY_TINT)
      this.StatCard('课程视频', `${this.getVideoTotal()}`, Constants.SUCCESS_COLOR, Constants.SUCCESS_TINT)
      this.StatCard('课程资源', `${this.getResourceTotal()}`, Constants.WARNING_COLOR, Constants.WARNING_TINT)
    }
    .width('100%')
  }

  @Builder
  JoinCourseCard() {
    Column({ space: 12 }) {
      Row() {
        Column({ space: 4 }) {
          Text('加入新班级')
            .fontSize(17)
            .fontWeight(FontWeight.Bold)
            .fontColor(Constants.TEXT_MAIN)
          Text('输入邀请码加入课程')
            .fontSize(12)
            .fontColor(Constants.TEXT_MUTED)
            .maxLines(1)
            .textOverflow({ overflow: TextOverflow.Ellipsis })
        }
        .alignItems(HorizontalAlign.Start)
        .layoutWeight(1)
      }
      .width('100%')
      Row({ space: 10 }) {
        TextInput({ placeholder: '输入课程邀请码', text: this.inviteCode })
          .height(44)
          .layoutWeight(1)
          .borderRadius(12)
          .backgroundColor(Constants.BG_MUTED)
          .border({ width: 1, color: Constants.CARD_BORDER })
          .padding({ left: 14, right: 14 })
          .fontSize(14)
          .fontColor(Constants.TEXT_MAIN)
          .onChange((value: string) => {
            this.inviteCode = value;
            this.joinMsg = '';
          })
        Button(this.joinLoading ? '加入中' : '加入')
          .type(ButtonType.Capsule)
          .height(44)
          .fontSize(13)
          .fontColor('#FFFFFF')
          .backgroundColor(Constants.PRIMARY_COLOR)
          .enabled(!this.joinLoading)
          .onClick(() => {
            this.handleJoinCourse();
          })
      }
      .width('100%')
      if (this.joinMsg) {
        Text(this.joinMsg)
          .fontSize(12)
          .fontColor(this.joinMsg.indexOf('成功') >= 0 ? Constants.SUCCESS_COLOR : Constants.DANGER_COLOR)
          .width('100%')
      }
    }
    .width('100%')
    .padding(16)
    .backgroundColor(Constants.BG_WHITE)
    .borderRadius(16)
  }

  @Builder
  CourseCard(course: CourseItem) {
    Column({ space: 12 }) {
      Row() {
        Column({ space: 4 }) {
          Text(StudentUi.courseName(course.courseInfo, course.className))
            .fontSize(18)
            .fontWeight(FontWeight.Bold)
            .fontColor(Constants.TEXT_MAIN)
            .maxLines(1)
            .textOverflow({ overflow: TextOverflow.Ellipsis })
          Text(`${course.className} · ${course.semester}`)
            .fontSize(12)
            .fontColor(Constants.TEXT_MUTED)
        }
        .alignItems(HorizontalAlign.Start)
        .layoutWeight(1)
        this.Tag(course.status || '学习中', Constants.PRIMARY_COLOR, Constants.PRIMARY_TINT)
      }
      .width('100%')

      Row() {
        Text('学习进度')
          .fontSize(12)
          .fontColor(Constants.TEXT_MUTED)
        Blank()
        Text(`${this.getCourseProgress(course)}%`)
          .fontSize(12)
          .fontWeight(FontWeight.Medium)
          .fontColor(Constants.PRIMARY_COLOR)
      }
      .width('100%')
      Progress({ value: this.getCourseProgress(course), total: 100, type: ProgressType.Linear })
        .width('100%')
        .height(6)
        .color(Constants.PRIMARY_COLOR)
        .backgroundColor(Constants.PRIMARY_SOFT)

      Row({ space: 10 }) {
        this.SmallPill(`${course.videoCount} 视频`)
        this.SmallPill(`${course.resourceCount} 资源`)
        this.SmallPill(`${course.completedTasks}/${course.taskCount} 任务`)
      }
      .width('100%')
    }
    .width('100%')
    .padding(16)
    .backgroundColor(Constants.BG_WHITE)
    .border({ width: 1, color: Constants.CARD_BORDER })
    .borderRadius(16)
    .onClick(() => {
      router.pushUrl({ url: 'pages/CourseDetail', params: { classId: course.id } });
    })
  }

  @Builder
  TasksContent() {
    Column({ space: 16 }) {
      this.PageTitle('任务中心', '')
      this.TaskOverview()
      this.TaskFilters()

      if (this.filteredTasks().length === 0) {
        this.EmptyState('没有匹配任务', '换个筛选条件看看')
      } else {
        ForEach(this.filteredTasks(), (task: LearningTask) => {
          this.TaskRow(task)
        }, (task: LearningTask) => task.id.toString())
      }
    }
    .width('100%')
  }

  @Builder
  TaskOverview() {
    Row({ space: 10 }) {
      this.StatCard('全部任务', `${this.tasks.length}`, Constants.PRIMARY_COLOR, Constants.PRIMARY_TINT)
      this.StatCard('待完成', `${this.getTodoCount()}`, Constants.WARNING_COLOR, Constants.WARNING_TINT)
      this.StatCard('已完成', `${this.getCompletedTaskCount()}`, Constants.SUCCESS_COLOR, Constants.SUCCESS_TINT)
    }
    .width('100%')
  }

  @Builder
  TaskFilters() {
    Row({ space: 8 }) {
      this.FilterChip('all', '全部')
      this.FilterChip('todo', '待完成')
      this.FilterChip('completed', '已完成')
      this.FilterChip('overdue', '已逾期')
    }
    .width('100%')
  }

  @Builder
  FilterChip(key: string, label: string) {
    Text(label)
      .fontSize(13)
      .fontWeight(this.activeTaskFilter === key ? FontWeight.Bold : FontWeight.Normal)
      .fontColor(this.activeTaskFilter === key ? Constants.PRIMARY_COLOR : Constants.TEXT_MUTED)
      .padding({ left: 12, right: 12, top: 8, bottom: 8 })
      .backgroundColor(this.activeTaskFilter === key ? Constants.PRIMARY_TINT : Constants.BG_WHITE)
      .border({ width: 1, color: this.activeTaskFilter === key ? Constants.PRIMARY_SOFT : Constants.CARD_BORDER })
      .borderRadius(16)
      .onClick(() => {
        this.activeTaskFilter = key;
      })
  }

  @Builder
  TaskRow(task: LearningTask) {
    Row({ space: 12 }) {
      Column()
        .width(8)
        .height(52)
        .backgroundColor(TaskService.getTaskTypeColor(task.taskType))
        .borderRadius(5)

      Column({ space: 6 }) {
        Text(task.taskTitle)
          .fontSize(15)
          .fontWeight(FontWeight.Bold)
          .fontColor(Constants.TEXT_MAIN)
          .maxLines(1)
          .textOverflow({ overflow: TextOverflow.Ellipsis })
        Row({ space: 8 }) {
          this.Tag(TaskService.getTaskTypeLabel(task.taskType), Constants.PRIMARY_COLOR, Constants.PRIMARY_TINT)
          Text(TaskService.formatDeadline(task.deadlineAt))
            .fontSize(12)
            .fontColor(Constants.TEXT_MUTED)
        }
      }
      .alignItems(HorizontalAlign.Start)
      .layoutWeight(1)

      this.Tag(TaskService.getStatusLabel(this.normalizeTaskStatus(task)), StudentUi.statusColor(this.normalizeTaskStatus(task)), StudentUi.statusBg(this.normalizeTaskStatus(task)))
    }
    .width('100%')
    .padding(14)
    .backgroundColor(Constants.BG_WHITE)
    .border({ width: 1, color: Constants.CARD_BORDER })
    .borderRadius(14)
    .onClick(() => {
      router.pushUrl({ url: 'pages/TaskDetailPage', params: { taskId: task.id } });
    })
  }

  @Builder
  MineContent() {
    Column({ space: 16 }) {
      Column({ space: 14 }) {
        Row({ space: 14 }) {
          this.Avatar(64)
          Column({ space: 5 }) {
            Text(this.user?.realName || '未登录')
              .fontSize(21)
              .fontWeight(FontWeight.Bold)
              .fontColor(Constants.TEXT_MAIN)
            Text(this.user?.email || '登录后同步学习记录')
              .fontSize(12)
              .fontColor(Constants.TEXT_MUTED)
            Text(`${this.user?.profile?.school || '学校未完善'} ${this.user?.profile?.studentNo || ''}`)
              .fontSize(12)
              .fontColor(Constants.TEXT_SECONDARY)
          }
          .alignItems(HorizontalAlign.Start)
          .layoutWeight(1)
        }
        .width('100%')

        Row({ space: 10 }) {
          this.StatCard('本周', this.formatStudyHours(this.weeklyOverview.weeklyStudyHours), Constants.PRIMARY_COLOR, Constants.PRIMARY_TINT)
          this.StatCard('连续', `${this.weeklyOverview.continuousStudyDays}天`, Constants.WARNING_COLOR, Constants.WARNING_TINT)
          this.StatCard('完成', this.getCompletionRate(), Constants.SUCCESS_COLOR, Constants.SUCCESS_TINT)
        }
        .width('100%')
      }
      .width('100%')
      .padding(16)
      .backgroundColor(Constants.BG_WHITE)
      .borderRadius(16)

      Column({ space: 0 }) {
        this.MenuItem('资源学习', '查看课程资料与推荐资源', 'pages/ResourcesPage')
        this.MenuItem('学习报告', '查看学习趋势与建议', 'pages/ReportPage')
        this.MenuItem('互动答疑', '整理问题并获得启发', 'pages/QaPage')
        this.MenuItem('个人设置', '资料、邮箱和密码', 'pages/SettingsPage')
      }
      .width('100%')
      .backgroundColor(Constants.BG_WHITE)
      .borderRadius(16)

      Button('退出登录')
        .type(ButtonType.Capsule)
        .width('100%')
        .height(46)
        .fontSize(15)
        .fontColor(Constants.DANGER_COLOR)
        .backgroundColor(Constants.DANGER_TINT)
        .onClick(async () => {
          await AuthService.logout();
          router.replaceUrl({ url: 'pages/LoginPage' });
        })
    }
    .width('100%')
  }

  @Builder
  BottomTabs() {
    Row() {
      this.TabItem('home', '首页', 'H')
      this.TabItem('courses', '课程', 'C')
      this.TabItem('tasks', '任务', 'T')
      this.TabItem('mine', '我的', 'M')
    }
    .width('100%')
    .height(76)
    .padding({ left: 10, right: 10, bottom: 8 })
    .backgroundColor(Constants.BG_WHITE)
    .border({ width: { top: 1 }, color: Constants.CARD_BORDER })
  }

  @Builder
  TabItem(key: string, label: string, mark: string) {
    Column({ space: 4 }) {
      Text(mark)
        .fontSize(13)
        .fontWeight(FontWeight.Bold)
        .fontColor(this.activeTab === key ? Constants.PRIMARY_COLOR : Constants.TEXT_SECONDARY)
        .width(30)
        .height(24)
        .textAlign(TextAlign.Center)
        .backgroundColor(this.activeTab === key ? Constants.PRIMARY_TINT : '#00FFFFFF')
        .borderRadius(12)
      Text(label)
        .fontSize(12)
        .fontColor(this.activeTab === key ? Constants.PRIMARY_COLOR : Constants.TEXT_MUTED)
        .fontWeight(this.activeTab === key ? FontWeight.Bold : FontWeight.Normal)
    }
    .layoutWeight(1)
    .height('100%')
    .justifyContent(FlexAlign.Center)
    .onClick(() => {
      this.activeTab = key;
    })
  }

  @Builder
  PageTitle(title: string, desc: string) {
    Column({ space: 4 }) {
      Text(title)
        .fontSize(24)
        .fontWeight(FontWeight.Bold)
        .fontColor(Constants.TEXT_MAIN)
        .width('100%')
      if (desc) {
        Text(desc)
          .fontSize(12)
          .fontColor(Constants.TEXT_MUTED)
          .width('100%')
      }
    }
    .width('100%')
  }

  @Builder
  SectionHeader(title: string, action: string) {
    Row() {
      Text(title)
        .fontSize(17)
        .fontWeight(FontWeight.Bold)
        .fontColor(Constants.TEXT_MAIN)
      Blank()
      if (action) {
        Text(action)
          .fontSize(13)
          .fontColor(Constants.PRIMARY_COLOR)
          .onClick(() => {
            this.activeTab = 'tasks';
          })
      }
    }
    .width('100%')
  }

  @Builder
  Avatar(size: number) {
    Text(this.user?.realName ? this.user.realName.charAt(0) : '学')
      .fontSize(size > 50 ? 24 : 18)
      .fontWeight(FontWeight.Bold)
      .fontColor('#FFFFFF')
      .width(size)
      .height(size)
      .textAlign(TextAlign.Center)
      .backgroundColor(Constants.PRIMARY_COLOR)
      .borderRadius(size / 2)
  }

  @Builder
  StatCard(label: string, value: string, color: string, bg: string) {
    Column({ space: 6 }) {
      Text(value)
        .fontSize(20)
        .fontWeight(FontWeight.Bold)
        .fontColor(color)
      Text(label)
        .fontSize(12)
        .fontColor(Constants.TEXT_MUTED)
    }
    .height(76)
    .layoutWeight(1)
    .justifyContent(FlexAlign.Center)
    .backgroundColor(bg)
    .borderRadius(12)
  }

  @Builder
  Tag(label: string, color: string, bg: string) {
    Text(label)
      .fontSize(11)
      .fontColor(color)
      .fontWeight(FontWeight.Medium)
      .padding({ left: 7, right: 7, top: 3, bottom: 3 })
      .backgroundColor(bg)
      .borderRadius(8)
  }

  @Builder
  SmallPill(label: string) {
    Text(label)
      .fontSize(11)
      .fontColor(Constants.TEXT_MUTED)
      .padding({ left: 8, right: 8, top: 4, bottom: 4 })
      .backgroundColor(Constants.BG_MUTED)
      .borderRadius(8)
  }

  @Builder
  EmptyState(title: string, desc: string) {
    Row({ space: 12 }) {
      Column()
        .width(8)
        .height(42)
        .backgroundColor(Constants.PRIMARY_SOFT)
        .borderRadius(4)
      Column({ space: 6 }) {
        Text(title)
          .fontSize(15)
          .fontWeight(FontWeight.Bold)
          .fontColor(Constants.TEXT_MAIN)
          .width('100%')
        Text(desc)
          .fontSize(12)
          .fontColor(Constants.TEXT_MUTED)
          .width('100%')
      }
      .alignItems(HorizontalAlign.Start)
      .layoutWeight(1)
    }
    .width('100%')
    .padding(16)
    .alignItems(VerticalAlign.Center)
    .backgroundColor(Constants.BG_MUTED)
    .borderRadius(12)
  }

  @Builder
  MenuItem(title: string, desc: string, route: string) {
    Row() {
      Column({ space: 4 }) {
        Text(title)
          .fontSize(15)
          .fontWeight(FontWeight.Medium)
          .fontColor(Constants.TEXT_MAIN)
        Text(desc)
          .fontSize(12)
          .fontColor(Constants.TEXT_MUTED)
      }
      .alignItems(HorizontalAlign.Start)
      .layoutWeight(1)
      Text('>')
        .fontSize(16)
        .fontColor(Constants.TEXT_SECONDARY)
    }
    .width('100%')
    .height(64)
    .padding({ left: 16, right: 16 })
    .border({ width: { bottom: 1 }, color: Constants.CARD_BORDER })
    .onClick(() => {
      router.pushUrl({ url: route });
    })
  }

  async handleJoinCourse(): Promise<void> {
    if (!this.inviteCode.trim()) {
      this.joinMsg = '请输入邀请码';
      return;
    }
    this.joinLoading = true;
    this.joinMsg = '';
    try {
      await CourseService.joinByInviteCode(this.inviteCode.trim());
      this.joinMsg = '加入成功';
      this.inviteCode = '';
      await this.loadData();
    } catch (e) {
      this.joinMsg = (e as Error).message || '加入失败，请检查邀请码';
    } finally {
      this.joinLoading = false;
    }
  }

  filteredTasks(): LearningTask[] {
    if (this.activeTaskFilter === 'all') {
      return this.tasks;
    }
    return this.tasks.filter((task: LearningTask) => this.normalizeTaskStatus(task) === this.activeTaskFilter);
  }

  normalizeTaskStatus(task: LearningTask): string {
    if (task.status === 'completed' || task.status === 'overdue' || task.status === 'in-progress') {
      return task.status;
    }
    if (task.deadlineAt && TaskService.formatDeadline(task.deadlineAt) === '已过期') {
      return 'overdue';
    }
    return 'todo';
  }

  getTodoCount(): number {
    return this.tasks.filter((task: LearningTask) => this.normalizeTaskStatus(task) !== 'completed').length;
  }

  getCompletedTaskCount(): number {
    return this.tasks.filter((task: LearningTask) => this.normalizeTaskStatus(task) === 'completed').length;
  }

  getVideoTotal(): number {
    return this.courses.reduce((sum, course) => sum + course.videoCount, 0);
  }

  getResourceTotal(): number {
    return this.courses.reduce((sum, course) => sum + course.resourceCount, 0);
  }

  getCompletionRate(): string {
    if (this.courses.length === 0) return '0%';
    const totalTasks = this.courses.reduce((sum, c) => sum + c.taskCount, 0);
    const completed = this.courses.reduce((sum, c) => sum + c.completedTasks, 0);
    if (totalTasks === 0) return '0%';
    return `${Math.round(completed * 100 / totalTasks)}%`;
  }

  formatStudyHours(hours: number): string {
    if (!hours || hours <= 0) {
      return '0h';
    }
    return `${hours.toFixed(1)}h`;
  }

  getCourseProgress(course: CourseItem): number {
    if (course.taskCount === 0) return 0;
    return Math.round(course.completedTasks * 100 / course.taskCount);
  }

  getReminderColor(type: string): string {
    switch (type) {
      case 'GRADE': return Constants.SUCCESS_COLOR;
      case 'TASK_DUE': return Constants.WARNING_COLOR;
      default: return Constants.PRIMARY_COLOR;
    }
  }

  formatTime(time: string): string {
    if (!time) return '';
    const d = new Date(time);
    return `${(d.getMonth() + 1).toString().padStart(2, '0')}-${d.getDate().toString().padStart(2, '0')} ${d.getHours().toString().padStart(2, '0')}:${d.getMinutes().toString().padStart(2, '0')}`;
  }
}
