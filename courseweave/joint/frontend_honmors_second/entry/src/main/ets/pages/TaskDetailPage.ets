import { router } from '@kit.ArkUI';
import { Constants } from '../common/Constants';
import { StudentUi } from '../components/StudentUi';
import { AuthService } from '../service/AuthService';
import { UserInfo } from '../models/User';
import { TaskService, LearningTask } from '../service/TaskService';

@Entry
@Component
struct TaskDetailPage {
  @State taskId: number = 0;
  @State task: LearningTask | null = null;
  @State user: UserInfo | null = null;
  @State loading: boolean = true;
  @State submitText: string = '';
  @State submitted: boolean = false;
  @State message: string = '';
  @State submitting: boolean = false;

  async aboutToAppear(): Promise<void> {
    const params = router.getParams() as Record<string, Object>;
    if (params && params.taskId) {
      this.taskId = params.taskId as number;
    }
    this.user = await AuthService.getCachedUser();
    await this.loadData();
  }

  async loadData(): Promise<void> {
    if (!this.taskId) return;
    this.loading = true;
    try {
      this.task = await TaskService.getTaskDetail(this.taskId);
    } catch (e) {
      this.message = (e as Error).message || '任务加载失败';
    } finally {
      this.loading = false;
    }
  }

  build() {
    Column() {
      this.TopBar()
      if (this.loading) {
        this.CenterState('加载任务', '正在同步任务说明')
      } else if (this.task) {
        Scroll() {
          Column({ space: 16 }) {
            this.TaskHero()
            this.DescriptionCard()
            this.SubmitCard()
          }
          .width('100%')
          .padding({ left: 16, right: 16, bottom: 28 })
        }
        .layoutWeight(1)
      } else {
        this.CenterState('任务不存在', this.message || '请返回任务中心重新进入')
      }
    }
    .width('100%')
    .height('100%')
    .backgroundColor(Constants.BG_PAGE)
  }

  @Builder
  TopBar() {
    Row() {
      Text('<')
        .fontSize(24)
        .fontWeight(FontWeight.Bold)
        .fontColor(Constants.TEXT_MAIN)
        .width(42)
        .height(42)
        .textAlign(TextAlign.Center)
        .backgroundColor(Constants.BG_WHITE)
        .borderRadius(12)
        .onClick(() => {
          router.back();
        })
      Text('任务详情')
        .fontSize(18)
        .fontWeight(FontWeight.Bold)
        .fontColor(Constants.TEXT_MAIN)
        .layoutWeight(1)
        .textAlign(TextAlign.Center)
      Blank().width(42)
    }
    .width('100%')
    .padding({ left: 16, right: 16, top: 14, bottom: 10 })
  }

  @Builder
  CenterState(title: string, desc: string) {
    Column({ space: 8 }) {
      Text(title)
        .fontSize(16)
        .fontWeight(FontWeight.Bold)
        .fontColor(Constants.TEXT_MAIN)
      Text(desc)
        .fontSize(13)
        .fontColor(Constants.TEXT_MUTED)
    }
    .width('100%')
    .layoutWeight(1)
    .justifyContent(FlexAlign.Center)
    .alignItems(HorizontalAlign.Center)
  }

  @Builder
  TaskHero() {
    Column({ space: 12 }) {
      Row() {
        this.Tag(TaskService.getTaskTypeLabel(this.task?.taskType || ''), Constants.PRIMARY_COLOR, Constants.PRIMARY_TINT)
        Blank()
        this.Tag(TaskService.getStatusLabel(this.normalizeStatus()), StudentUi.statusColor(this.normalizeStatus()), StudentUi.statusBg(this.normalizeStatus()))
      }
      .width('100%')
      Text(this.task?.taskTitle || '')
        .fontSize(23)
        .fontWeight(FontWeight.Bold)
        .fontColor(Constants.TEXT_MAIN)
        .width('100%')
      Text(`截止时间：${TaskService.formatDeadline(this.task?.deadlineAt || '')}`)
        .fontSize(13)
        .fontColor(Constants.TEXT_MUTED)
        .width('100%')
    }
    .width('100%')
    .padding(18)
    .backgroundColor(Constants.BG_WHITE)
    .borderRadius(16)
  }

  @Builder
  DescriptionCard() {
    Column({ space: 12 }) {
      Text('任务说明')
        .fontSize(17)
        .fontWeight(FontWeight.Bold)
        .fontColor(Constants.TEXT_MAIN)
        .width('100%')
      Text(this.task?.description || '老师还没有填写详细说明，请按照课堂要求完成。')
        .fontSize(14)
        .fontColor(Constants.TEXT_REGULAR)
        .lineHeight(22)
        .width('100%')
      Row({ space: 10 }) {
        this.InfoPill(`满分 ${this.task?.totalScore || 0}`)
        this.InfoPill(this.task?.allowLateSubmit ? '允许迟交' : '不允许迟交')
        this.InfoPill(this.task?.submitMethod || '文本提交')
      }
      .width('100%')
    }
    .width('100%')
    .padding(16)
    .backgroundColor(Constants.BG_WHITE)
    .borderRadius(16)
  }

  @Builder
  SubmitCard() {
    Column({ space: 12 }) {
      Text('提交作业')
        .fontSize(17)
        .fontWeight(FontWeight.Bold)
        .fontColor(Constants.TEXT_MAIN)
        .width('100%')
      TextInput({ placeholder: '写下你的答案、链接或提交说明', text: this.submitText })
        .height(92)
        .width('100%')
        .borderRadius(12)
        .backgroundColor(Constants.BG_MUTED)
        .border({ width: 1, color: Constants.CARD_BORDER })
        .padding({ left: 14, right: 14 })
        .fontSize(14)
        .fontColor(Constants.TEXT_MAIN)
        .onChange((value: string) => {
          this.submitText = value;
          this.message = '';
        })
      Button(this.submitting ? '提交中...' : (this.submitted ? '重新提交' : '提交任务'))
        .type(ButtonType.Capsule)
        .height(46)
        .width('100%')
        .fontSize(14)
        .fontColor('#FFFFFF')
        .backgroundColor(Constants.PRIMARY_COLOR)
        .enabled(!this.submitting)
        .onClick(() => {
          this.handleSubmit();
        })
      if (this.message) {
        Text(this.message)
          .fontSize(12)
          .fontColor(this.submitted ? Constants.SUCCESS_COLOR : Constants.DANGER_COLOR)
          .width('100%')
      }
    }
    .width('100%')
    .padding(16)
    .backgroundColor(Constants.BG_WHITE)
    .borderRadius(16)
  }

  @Builder
  Tag(label: string, color: string, bg: string) {
    Text(label)
      .fontSize(11)
      .fontWeight(FontWeight.Medium)
      .fontColor(color)
      .padding({ left: 8, right: 8, top: 4, bottom: 4 })
      .backgroundColor(bg)
      .borderRadius(8)
  }

  @Builder
  InfoPill(label: string) {
    Text(label)
      .fontSize(11)
      .fontColor(Constants.TEXT_MUTED)
      .padding({ left: 8, right: 8, top: 4, bottom: 4 })
      .backgroundColor(Constants.BG_MUTED)
      .borderRadius(8)
  }

  normalizeStatus(): string {
    if (!this.task) return 'todo';
    if (this.task.status === 'completed' || this.task.status === 'overdue' || this.task.status === 'in-progress') {
      return this.task.status;
    }
    if (TaskService.formatDeadline(this.task.deadlineAt) === '已过期') {
      return 'overdue';
    }
    return this.submitted ? 'completed' : 'todo';
  }

  async handleSubmit(): Promise<void> {
    if (!this.submitText.trim()) {
      this.message = '请输入提交内容';
      return;
    }
    this.submitting = true;
    this.message = '';
    try {
      await TaskService.submitTask(this.taskId, {
        studentId: this.user?.id || 0,
        submitText: this.submitText.trim(),
        submitFileUrl: '',
        submitFileName: ''
      });
      this.submitted = true;
      this.message = '提交成功，老师批改后会显示反馈';
    } catch (e) {
      this.message = (e as Error).message || '提交失败，请稍后重试';
    } finally {
      this.submitting = false;
    }
  }
}
