import { router } from '@kit.ArkUI';
import { Course } from '../models/CourseModels';

@Component
export struct CourseCard {
  @Prop course: Course = {} as Course;

  build() {
    Column({ space: 12 }) {
      Row() {
        Text(this.course.tag)
          .fontSize(12)
          .fontWeight(FontWeight.Medium)
          .fontColor(this.course.accentColor)
          .padding({ left: 10, right: 10, top: 4, bottom: 4 })
          .backgroundColor('#EEF6F3')
          .borderRadius(6)

        Blank()

        Text(this.course.period)
          .fontSize(12)
          .fontColor('#6B7280')
      }
      .width('100%')

      Text(this.course.title)
        .fontSize(18)
        .fontWeight(FontWeight.Bold)
        .fontColor('#111827')
        .maxLines(1)
        .textOverflow({ overflow: TextOverflow.Ellipsis })

      Text(this.course.teacher)
        .fontSize(13)
        .fontColor('#6B7280')

      Column({ space: 8 }) {
        Row() {
          Text('学习进度')
            .fontSize(12)
            .fontColor('#6B7280')
          Blank()
          Text(`${this.course.progress}%`)
            .fontSize(12)
            .fontWeight(FontWeight.Medium)
            .fontColor('#111827')
        }
        .width('100%')

        Progress({ value: this.course.progress, total: 100, type: ProgressType.Linear })
          .width('100%')
          .height(8)
          .color(this.course.accentColor)
          .backgroundColor('#E5E7EB')
      }
      .width('100%')
    }
    .width('100%')
    .padding(16)
    .backgroundColor('#FFFFFF')
    .borderRadius(8)
    .shadow({ radius: 10, color: '#14000000', offsetY: 4 })
    .onClick(() => {
      router.pushUrl({
        url: 'pages/CourseDetail',
        params: {
          courseId: this.course.id,
          title: this.course.title,
          teacher: this.course.teacher,
          progress: this.course.progress
        }
      });
    })
  }
}
