import { router } from '@kit.ArkUI';
import { Constants } from '../common/Constants';
import { StudentUi } from '../components/StudentUi';
import { CourseService } from '../service/CourseService';
import { TaskService } from '../service/TaskService';
import { CourseOutline, CourseVideo, CourseResource, CourseTask } from '../models/CourseModels';

interface ChapterGroup {
  title: string;
  videos: CourseVideo[];
}

@Entry
@Component
struct CourseDetail {
  @State classId: number = 0;
  @State courseOutline: CourseOutline | null = null;
  @State loading: boolean = true;
  @State toastMsg: string = '';
  @State selectedChapterTitle: string = '';

  async aboutToAppear(): Promise<void> {
    const params = router.getParams() as Record<string, Object>;
    if (params && params.classId) {
      this.classId = params.classId as number;
    }
    await this.loadData();
  }

  async loadData(): Promise<void> {
    if (!this.classId) return;
    this.loading = true;
    try {
      this.courseOutline = await CourseService.getCourseOutline(this.classId);
      this.selectedChapterTitle = '';
    } catch (e) {
      console.error('加载课程失败', JSON.stringify(e));
    } finally {
      this.loading = false;
    }
  }

  get courseName(): string {
    if (!this.courseOutline) return '';
    return StudentUi.courseName(this.courseOutline.course.courseInfo, this.courseOutline.course.className);
  }

  getChapters(): ChapterGroup[] {
    if (!this.courseOutline || this.courseOutline.videos.length === 0) return [];
    const chapterMap = new Map<string, CourseVideo[]>();
    for (const video of this.courseOutline.videos) {
      const chapter = video.chapterTitle || '未分章';
      if (!chapterMap.has(chapter)) {
        chapterMap.set(chapter, []);
      }
      chapterMap.get(chapter)!.push(video);
    }
    const chapters: ChapterGroup[] = [];
    chapterMap.forEach((videos, title) => {
      chapters.push({ title, videos });
    });
    return chapters;
  }

  getSelectedChapter(): ChapterGroup | null {
    if (!this.selectedChapterTitle) return null;
    const chapters = this.getChapters();
    for (const chapter of chapters) {
      if (chapter.title === this.selectedChapterTitle) {
        return chapter;
      }
    }
    return null;
  }

  getSelectedChapterTitle(): string {
    const chapter = this.getSelectedChapter();
    return chapter ? chapter.title : '目录内容';
  }

  getSelectedChapterVideos(): CourseVideo[] {
    const chapter = this.getSelectedChapter();
    return chapter ? chapter.videos : [];
  }

  selectChapter(title: string): void {
    this.selectedChapterTitle = title;
    this.toastMsg = '';
  }

  clearSelectedChapter(): void {
    this.selectedChapterTitle = '';
    this.toastMsg = '';
  }

  build() {
    Column() {
      this.TopBar('课程详情')

      if (this.loading) {
        this.CenterState('加载课程内容', '正在同步视频、任务和资源')
      } else if (this.courseOutline) {
        Scroll() {
          Column({ space: 16 }) {
            if (this.toastMsg) {
              Text(this.toastMsg)
                .fontSize(12)
                .fontColor(Constants.PRIMARY_COLOR)
                .width('100%')
                .padding(10)
                .backgroundColor(Constants.PRIMARY_TINT)
                .borderRadius(10)
            }
            if (this.selectedChapterTitle) {
              this.ChapterContentSection()
            } else {
              this.CatalogSection()
              this.TaskSection()
            }
          }
          .width('100%')
          .padding({ left: 16, right: 16, top: 4, bottom: 28 })
        }
        .layoutWeight(1)
      } else {
        this.CenterState('课程不存在', '请返回课程列表重新进入')
      }
    }
    .width('100%')
    .height('100%')
    .backgroundColor(Constants.BG_PAGE)
  }

  @Builder
  TopBar(title: string) {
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

      Text(title)
        .fontSize(18)
        .fontWeight(FontWeight.Bold)
        .fontColor(Constants.TEXT_MAIN)
        .layoutWeight(1)
        .textAlign(TextAlign.Center)

      Blank().width(42)
    }
    .width('100%')
    .padding({ left: 16, right: 16, top: 14, bottom: 4 })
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
  CatalogSection() {
    Column({ space: 12 }) {
      this.SectionHeader('课程目录', `共 ${this.getChapters().length} 章`)

      if (this.getChapters().length === 0) {
        this.EmptyState('暂无课程目录')
      } else {
        ForEach(this.getChapters(), (chapter: ChapterGroup) => {
          this.ChapterCatalogRow(chapter)
        }, (chapter: ChapterGroup) => chapter.title)
      }
    }
    .width('100%')
    .padding(16)
    .backgroundColor(Constants.BG_WHITE)
    .borderRadius(16)
  }

  @Builder
  ChapterCatalogRow(chapter: ChapterGroup) {
    Row({ space: 12 }) {
      Text('目录')
        .fontSize(11)
        .fontWeight(FontWeight.Bold)
        .fontColor('#FFFFFF')
        .width(42)
        .height(42)
        .textAlign(TextAlign.Center)
        .backgroundColor(Constants.PRIMARY_COLOR)
        .borderRadius(12)

      Column({ space: 5 }) {
        Text(chapter.title)
          .fontSize(15)
          .fontWeight(FontWeight.Bold)
          .fontColor(Constants.TEXT_MAIN)
          .maxLines(1)
          .textOverflow({ overflow: TextOverflow.Ellipsis })
        Text(`${chapter.videos.length} 个视频 · 点击查看资源视频`)
          .fontSize(12)
          .fontColor(Constants.TEXT_MUTED)
      }
      .alignItems(HorizontalAlign.Start)
      .layoutWeight(1)

      Text('>')
        .fontSize(18)
        .fontColor(Constants.TEXT_MUTED)
    }
    .width('100%')
    .padding(12)
    .backgroundColor(Constants.BG_MUTED)
    .borderRadius(12)
    .onClick(() => {
      this.selectChapter(chapter.title);
    })
  }

  @Builder
  ChapterContentSection() {
    Column({ space: 12 }) {
      Row() {
        Text('< 返回目录')
          .fontSize(13)
          .fontWeight(FontWeight.Medium)
          .fontColor(Constants.PRIMARY_COLOR)
          .onClick(() => {
            this.clearSelectedChapter();
          })
        Blank()
      }
      .width('100%')

      this.SectionHeader(this.getSelectedChapterTitle(), `共 ${this.getSelectedChapterVideos().length} 个视频`)

      Column({ space: 10 }) {
        Text('课程视频')
          .fontSize(15)
          .fontWeight(FontWeight.Bold)
          .fontColor(Constants.TEXT_MAIN)
          .width('100%')
        if (this.getSelectedChapterVideos().length === 0) {
          this.EmptyState('暂无课程视频')
        } else {
          ForEach(this.getSelectedChapterVideos(), (video: CourseVideo) => {
            this.VideoRow(video)
          }, (video: CourseVideo) => video.id.toString())
        }
      }
      .width('100%')

      this.ResourceContentBlock()
    }
    .width('100%')
    .padding(16)
    .backgroundColor(Constants.BG_WHITE)
    .borderRadius(16)
  }

  @Builder
  VideoRow(video: CourseVideo) {
    Row({ space: 12 }) {
      Text('Play')
        .fontSize(11)
        .fontWeight(FontWeight.Bold)
        .fontColor('#FFFFFF')
        .width(36)
        .height(36)
        .textAlign(TextAlign.Center)
        .backgroundColor(Constants.PRIMARY_COLOR)
        .borderRadius(10)

      Column({ space: 4 }) {
        Text(video.title)
          .fontSize(14)
          .fontWeight(FontWeight.Medium)
          .fontColor(Constants.TEXT_MAIN)
          .maxLines(1)
          .textOverflow({ overflow: TextOverflow.Ellipsis })
        Text(CourseService.formatDuration(video.durationSeconds) || '未标注时长')
          .fontSize(12)
          .fontColor(Constants.TEXT_MUTED)
      }
      .alignItems(HorizontalAlign.Start)
      .layoutWeight(1)

      this.Tag(this.getVideoStatusLabel(video.status), this.getVideoStatusColor(video.status), this.getVideoStatusBg(video.status))
    }
    .width('100%')
    .padding(10)
    .backgroundColor(Constants.BG_WHITE)
    .border({ width: 1, color: Constants.CARD_BORDER })
    .borderRadius(10)
    .onClick(() => {
      router.pushUrl({
        url: 'pages/VideoPlayerView',
        params: { videoId: video.id, classId: this.classId }
      });
    })
  }

  @Builder
  TaskSection() {
    Column({ space: 12 }) {
      this.SectionHeader('课程任务', '')

      if (!this.courseOutline || this.courseOutline.tasks.length === 0) {
        this.EmptyState('暂无课程任务')
      } else {
        ForEach(this.courseOutline.tasks, (task: CourseTask) => {
          Row({ space: 12 }) {
            Column()
              .width(8)
              .height(48)
              .backgroundColor(TaskService.getTaskTypeColor(task.taskType))
              .borderRadius(5)

            Column({ space: 5 }) {
              Text(task.title)
                .fontSize(15)
                .fontWeight(FontWeight.Bold)
                .fontColor(Constants.TEXT_MAIN)
                .maxLines(1)
                .textOverflow({ overflow: TextOverflow.Ellipsis })
              Text(`${TaskService.getTaskTypeLabel(task.taskType)} · ${TaskService.formatDeadline(task.deadlineAt)}`)
                .fontSize(12)
                .fontColor(Constants.TEXT_MUTED)
            }
            .alignItems(HorizontalAlign.Start)
            .layoutWeight(1)

            this.Tag(TaskService.getStatusLabel(task.status), StudentUi.statusColor(task.status), StudentUi.statusBg(task.status))
          }
          .width('100%')
          .padding(12)
          .backgroundColor(Constants.BG_MUTED)
          .borderRadius(12)
          .onClick(() => {
            router.pushUrl({ url: 'pages/TaskDetailPage', params: { taskId: task.id } });
          })
        }, (task: CourseTask) => task.id.toString())
      }
    }
    .width('100%')
    .padding(16)
    .backgroundColor(Constants.BG_WHITE)
    .borderRadius(16)
  }

  @Builder
  ResourceContentBlock() {
    Column({ space: 10 }) {
      Text('教学资源')
        .fontSize(15)
        .fontWeight(FontWeight.Bold)
        .fontColor(Constants.TEXT_MAIN)
        .width('100%')

      if (!this.courseOutline || this.courseOutline.resources.length === 0) {
        this.EmptyState('暂无教学资源')
      } else {
        ForEach(this.courseOutline.resources, (resource: CourseResource) => {
          this.ResourceRow(resource)
        }, (resource: CourseResource) => resource.id.toString())
      }
    }
    .width('100%')
  }

  @Builder
  ResourceRow(resource: CourseResource) {
    Row({ space: 12 }) {
      Text(StudentUi.resourceLabel(resource.type))
        .fontSize(11)
        .fontWeight(FontWeight.Bold)
        .fontColor('#FFFFFF')
        .width(42)
        .height(42)
        .textAlign(TextAlign.Center)
        .backgroundColor(StudentUi.resourceColor(resource.type))
        .borderRadius(12)

      Column({ space: 5 }) {
        Text(resource.title)
          .fontSize(15)
          .fontWeight(FontWeight.Bold)
          .fontColor(Constants.TEXT_MAIN)
          .maxLines(1)
          .textOverflow({ overflow: TextOverflow.Ellipsis })
        Text(`${resource.fileName || StudentUi.resourceLabel(resource.type)} · ${CourseService.formatFileSize(resource.fileSize) || '在线资料'}`)
          .fontSize(12)
          .fontColor(Constants.TEXT_MUTED)
      }
      .alignItems(HorizontalAlign.Start)
      .layoutWeight(1)
    }
    .width('100%')
    .padding(12)
    .backgroundColor(Constants.BG_MUTED)
    .borderRadius(12)
    .onClick(() => {
      this.toastMsg = resource.downloadEnabled ? '资源已准备打开或下载' : '该资源当前仅支持在线查看';
    })
  }

  @Builder
  SectionHeader(title: string, meta: string) {
    Row() {
      Text(title)
        .fontSize(17)
        .fontWeight(FontWeight.Bold)
        .fontColor(Constants.TEXT_MAIN)
      Blank()
      if (meta) {
        Text(meta)
          .fontSize(12)
          .fontColor(Constants.TEXT_MUTED)
      }
    }
    .width('100%')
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
  EmptyState(title: string) {
    Text(title)
      .fontSize(13)
      .fontColor(Constants.TEXT_MUTED)
      .width('100%')
      .textAlign(TextAlign.Center)
      .padding(24)
      .backgroundColor(Constants.BG_MUTED)
      .borderRadius(12)
  }

  getVideoStatusLabel(status: string): string {
    switch (status) {
      case 'completed': return '已学完';
      case 'in-progress': return '学习中';
      default: return '未开始';
    }
  }

  getVideoStatusColor(status: string): string {
    switch (status) {
      case 'completed': return Constants.SUCCESS_COLOR;
      case 'in-progress': return Constants.PRIMARY_COLOR;
      default: return Constants.TEXT_MUTED;
    }
  }

  getVideoStatusBg(status: string): string {
    switch (status) {
      case 'completed': return Constants.SUCCESS_TINT;
      case 'in-progress': return Constants.PRIMARY_TINT;
      default: return Constants.BG_MUTED;
    }
  }
}
