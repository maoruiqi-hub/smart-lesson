import { router } from '@kit.ArkUI';
import { Constants } from '../common/Constants';
import { CourseService } from '../service/CourseService';
import { CourseVideo, VideoProgress } from '../models/CourseModels';

@Entry
@Component
struct VideoPlayerView {
  @State videoId: number = 0;
  @State classId: number = 0;
  @State video: CourseVideo | null = null;
  @State loading: boolean = true;
  @State watchedSeconds: number = 0;
  @State isPlaying: boolean = false;
  @State noteText: string = '';
  @State savedMsg: string = '';

  private progressTimer: number = 0;

  aboutToDisappear(): void {
    if (this.progressTimer) {
      clearInterval(this.progressTimer);
    }
  }

  async aboutToAppear(): Promise<void> {
    const params = router.getParams() as Record<string, Object>;
    if (params) {
      this.videoId = params.videoId as number;
      this.classId = params.classId as number;
    }
    await this.loadData();
  }

  async loadData(): Promise<void> {
    if (!this.videoId) return;
    this.loading = true;
    try {
      const videoData = await CourseService.getVideoDetail(this.videoId);
      let progressData: VideoProgress = { watchedSeconds: 0 } as VideoProgress;
      try {
        progressData = await CourseService.getVideoProgress(this.videoId);
      } catch (e) {
        progressData = { watchedSeconds: 0 } as VideoProgress;
      }
      this.video = videoData;
      this.watchedSeconds = progressData.watchedSeconds;
    } catch (e) {
      console.error('加载视频失败', JSON.stringify(e));
    } finally {
      this.loading = false;
    }
  }

  build() {
    Column() {
      this.TopBar()

      if (this.loading) {
        this.CenterState('加载视频', '正在同步学习进度')
      } else if (this.video) {
        Scroll() {
          Column({ space: 16 }) {
            this.VideoStage()
            this.VideoInfo()
            this.ProgressSection()
            this.NotesSection()
          }
          .width('100%')
          .padding({ left: 16, right: 16, bottom: 28 })
        }
        .layoutWeight(1)
      } else {
        this.CenterState('视频不存在', '请返回课程详情重新进入')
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

      Text('视频学习')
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
  VideoStage() {
    Column({ space: 14 }) {
      Column({ space: 12 }) {
        Text(this.isPlaying ? 'Pause' : 'Play')
          .fontSize(22)
          .fontWeight(FontWeight.Bold)
          .fontColor('#FFFFFF')
          .width(86)
          .height(46)
          .textAlign(TextAlign.Center)
          .backgroundColor('#33FFFFFF')
          .borderRadius(23)
        Text(this.isPlaying ? '正在播放课程视频' : '点击开始学习')
          .fontSize(16)
          .fontWeight(FontWeight.Bold)
          .fontColor('#FFFFFF')
        Text('演示播放面板')
          .fontSize(12)
          .fontColor('#CBD5E1')
      }
      .width('100%')
      .height(230)
      .justifyContent(FlexAlign.Center)
      .alignItems(HorizontalAlign.Center)
      .backgroundColor('#111827')
      .borderRadius(16)
      .onClick(() => {
        this.togglePlay();
      })

      Row({ space: 12 }) {
        Button(this.isPlaying ? '暂停' : '播放')
          .type(ButtonType.Capsule)
          .height(38)
          .fontSize(13)
          .fontColor('#FFFFFF')
          .backgroundColor(Constants.PRIMARY_COLOR)
          .onClick(() => {
            this.togglePlay();
          })

        Progress({
          value: this.video?.durationSeconds ? this.watchedSeconds : 0,
          total: this.video?.durationSeconds || 100,
          type: ProgressType.Linear
        })
          .layoutWeight(1)
          .height(6)
          .color(Constants.PRIMARY_COLOR)
          .backgroundColor(Constants.PRIMARY_SOFT)

        Text(`${CourseService.formatDuration(this.watchedSeconds) || '0:00'} / ${CourseService.formatDuration(this.video?.durationSeconds || 0) || '0:00'}`)
          .fontSize(11)
          .fontColor(Constants.TEXT_MUTED)
      }
      .width('100%')
      .padding(14)
      .backgroundColor(Constants.BG_WHITE)
      .borderRadius(14)
    }
    .width('100%')
  }

  @Builder
  VideoInfo() {
    Column({ space: 12 }) {
      Text(this.video?.title || '')
        .fontSize(21)
        .fontWeight(FontWeight.Bold)
        .fontColor(Constants.TEXT_MAIN)
        .width('100%')

      if (this.video?.chapterTitle) {
        Text(this.video.chapterTitle)
          .fontSize(13)
          .fontColor(Constants.PRIMARY_COLOR)
          .padding({ left: 9, right: 9, top: 4, bottom: 4 })
          .backgroundColor(Constants.PRIMARY_TINT)
          .borderRadius(8)
      }

      if (this.video?.description) {
        Text(this.video.description)
          .fontSize(14)
          .fontColor(Constants.TEXT_REGULAR)
          .width('100%')
          .lineHeight(22)
      }
    }
    .width('100%')
    .padding(16)
    .backgroundColor(Constants.BG_WHITE)
    .borderRadius(16)
  }

  @Builder
  ProgressSection() {
    Column({ space: 12 }) {
      Text('学习进度')
        .fontSize(17)
        .fontWeight(FontWeight.Bold)
        .fontColor(Constants.TEXT_MAIN)
        .width('100%')

      Row({ space: 10 }) {
        this.ProgressStat('已观看', CourseService.formatDuration(this.watchedSeconds) || '0:00')
        this.ProgressStat('总时长', CourseService.formatDuration(this.video?.durationSeconds || 0) || '0:00')
        this.ProgressStat('完成率', this.getProgressPercent())
      }
      .width('100%')
    }
    .width('100%')
    .padding(16)
    .backgroundColor(Constants.BG_WHITE)
    .borderRadius(16)
  }

  @Builder
  NotesSection() {
    Column({ space: 12 }) {
      Text('学习笔记')
        .fontSize(17)
        .fontWeight(FontWeight.Bold)
        .fontColor(Constants.TEXT_MAIN)
        .width('100%')
      TextInput({ placeholder: '记录一个本节课的关键点', text: this.noteText })
        .height(48)
        .width('100%')
        .borderRadius(12)
        .backgroundColor(Constants.BG_MUTED)
        .border({ width: 1, color: Constants.CARD_BORDER })
        .padding({ left: 14, right: 14 })
        .fontSize(14)
        .fontColor(Constants.TEXT_MAIN)
        .onChange((value: string) => {
          this.noteText = value;
          this.savedMsg = '';
        })
      Button('保存笔记')
        .type(ButtonType.Capsule)
        .height(42)
        .fontSize(13)
        .fontColor('#FFFFFF')
        .backgroundColor(Constants.PRIMARY_COLOR)
        .onClick(() => {
          this.savedMsg = this.noteText.trim() ? '笔记已保存到本次学习记录' : '请先输入笔记内容';
        })
      if (this.savedMsg) {
        Text(this.savedMsg)
          .fontSize(12)
          .fontColor(this.noteText.trim() ? Constants.SUCCESS_COLOR : Constants.DANGER_COLOR)
          .width('100%')
      }
    }
    .width('100%')
    .padding(16)
    .backgroundColor(Constants.BG_WHITE)
    .borderRadius(16)
  }

  @Builder
  ProgressStat(label: string, value: string) {
    Column({ space: 6 }) {
      Text(value)
        .fontSize(16)
        .fontWeight(FontWeight.Bold)
        .fontColor(Constants.PRIMARY_COLOR)
      Text(label)
        .fontSize(11)
        .fontColor(Constants.TEXT_MUTED)
    }
    .layoutWeight(1)
    .height(64)
    .justifyContent(FlexAlign.Center)
    .backgroundColor(Constants.PRIMARY_TINT)
    .borderRadius(12)
  }

  togglePlay(): void {
    this.isPlaying = !this.isPlaying;
    if (this.isPlaying) {
      this.simulateProgress();
    } else if (this.progressTimer) {
      clearInterval(this.progressTimer);
      this.progressTimer = 0;
    }
  }

  getProgressPercent(): string {
    if (!this.video?.durationSeconds || this.video.durationSeconds === 0) return '0%';
    const percent = Math.round(this.watchedSeconds * 100 / this.video.durationSeconds);
    return `${Math.min(percent, 100)}%`;
  }

  simulateProgress(): void {
    if (this.progressTimer) {
      clearInterval(this.progressTimer);
    }
    this.progressTimer = setInterval(() => {
      if (!this.isPlaying || !this.video) {
        clearInterval(this.progressTimer);
        this.progressTimer = 0;
        return;
      }
      if (this.watchedSeconds >= (this.video.durationSeconds || 0)) {
        this.isPlaying = false;
        clearInterval(this.progressTimer);
        this.progressTimer = 0;
        return;
      }
      this.watchedSeconds++;
    }, 1000);
  }
}
