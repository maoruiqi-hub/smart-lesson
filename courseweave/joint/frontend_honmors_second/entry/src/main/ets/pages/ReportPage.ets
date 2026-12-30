import { router } from '@kit.ArkUI';
import { Constants } from '../common/Constants';
import { StudentMockData, ReportMetric, ReportCourse, WeakPoint, WeekBar } from '../common/StudentMockData';

@Entry
@Component
struct ReportPage {
  build() {
    Column() {
      this.TopBar()
      Scroll() {
        Column({ space: 16 }) {
          this.Intro()
          this.Metrics()
          this.WeeklyBars()
          this.CourseProgress()
          this.WeakPoints()
        }
        .width('100%')
        .padding({ left: 16, right: 16, bottom: 28 })
      }
      .layoutWeight(1)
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
      Text('学习报告')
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
  Intro() {
    Text('学习报告')
      .fontSize(24)
      .fontWeight(FontWeight.Bold)
      .fontColor(Constants.TEXT_MAIN)
      .width('100%')
  }

  @Builder
  Metrics() {
    Row({ space: 10 }) {
      ForEach(StudentMockData.reportMetrics, (item: ReportMetric) => {
        Column({ space: 6 }) {
          Text(item.value)
            .fontSize(20)
            .fontWeight(FontWeight.Bold)
            .fontColor(item.color)
          Text(item.label)
            .fontSize(12)
            .fontColor(Constants.TEXT_MAIN)
          Text(item.trend)
            .fontSize(10)
            .fontColor(Constants.TEXT_MUTED)
            .maxLines(1)
            .textOverflow({ overflow: TextOverflow.Ellipsis })
        }
        .layoutWeight(1)
        .height(104)
        .padding(10)
        .justifyContent(FlexAlign.Center)
        .backgroundColor(Constants.BG_WHITE)
        .borderRadius(14)
      }, (item: ReportMetric) => item.label)
    }
    .width('100%')
  }

  @Builder
  WeeklyBars() {
    Column({ space: 12 }) {
      Text('学习节奏')
        .fontSize(17)
        .fontWeight(FontWeight.Bold)
        .fontColor(Constants.TEXT_MAIN)
        .width('100%')
      Row({ space: 8 }) {
        ForEach(StudentMockData.weekBars, (bar: WeekBar) => {
          Column({ space: 6 }) {
            Column()
              .width(18)
              .height(bar.value)
              .backgroundColor(Constants.PRIMARY_COLOR)
              .borderRadius(9)
            Text(bar.day)
              .fontSize(11)
              .fontColor(Constants.TEXT_MUTED)
          }
          .layoutWeight(1)
          .height(110)
          .justifyContent(FlexAlign.End)
          .alignItems(HorizontalAlign.Center)
        }, (bar: WeekBar) => bar.day)
      }
      .width('100%')
    }
    .width('100%')
    .padding(16)
    .backgroundColor(Constants.BG_WHITE)
    .borderRadius(16)
  }

  @Builder
  CourseProgress() {
    Column({ space: 12 }) {
      Text('课程进度')
        .fontSize(17)
        .fontWeight(FontWeight.Bold)
        .fontColor(Constants.TEXT_MAIN)
        .width('100%')
      ForEach(StudentMockData.reportCourses, (course: ReportCourse) => {
        Column({ space: 8 }) {
          Row() {
            Text(course.name)
              .fontSize(14)
              .fontWeight(FontWeight.Bold)
              .fontColor(Constants.TEXT_MAIN)
            Blank()
            Text(`${course.progress}%`)
              .fontSize(12)
              .fontColor(Constants.PRIMARY_COLOR)
          }
          .width('100%')
          Progress({ value: course.progress, total: 100, type: ProgressType.Linear })
            .width('100%')
            .height(6)
            .color(Constants.PRIMARY_COLOR)
            .backgroundColor(Constants.PRIMARY_SOFT)
          Text(course.note)
            .fontSize(12)
            .fontColor(Constants.TEXT_MUTED)
            .width('100%')
        }
        .width('100%')
        .padding(12)
        .backgroundColor(Constants.BG_MUTED)
        .borderRadius(12)
      }, (course: ReportCourse) => course.name)
    }
    .width('100%')
    .padding(16)
    .backgroundColor(Constants.BG_WHITE)
    .borderRadius(16)
  }

  @Builder
  WeakPoints() {
    Column({ space: 12 }) {
      Text('复习建议')
        .fontSize(17)
        .fontWeight(FontWeight.Bold)
        .fontColor(Constants.TEXT_MAIN)
        .width('100%')
      ForEach(StudentMockData.weakPoints, (item: WeakPoint) => {
        Column({ space: 6 }) {
          Row() {
            Text(item.title)
              .fontSize(14)
              .fontWeight(FontWeight.Bold)
              .fontColor(Constants.TEXT_MAIN)
            Blank()
            Text(item.level)
              .fontSize(11)
              .fontColor(Constants.WARNING_COLOR)
              .padding({ left: 8, right: 8, top: 3, bottom: 3 })
              .backgroundColor(Constants.WARNING_TINT)
              .borderRadius(8)
          }
          .width('100%')
          Text(item.desc)
            .fontSize(12)
            .fontColor(Constants.TEXT_MUTED)
            .lineHeight(19)
            .width('100%')
        }
        .width('100%')
        .padding(12)
        .backgroundColor(Constants.BG_MUTED)
        .borderRadius(12)
      }, (item: WeakPoint) => item.title)
    }
    .width('100%')
    .padding(16)
    .backgroundColor(Constants.BG_WHITE)
    .borderRadius(16)
  }
}
