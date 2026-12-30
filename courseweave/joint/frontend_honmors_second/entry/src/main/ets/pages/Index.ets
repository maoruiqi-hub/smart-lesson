import { CourseCard } from '../components/CourseCard';
import { Course, TaskItem } from '../models/CourseModels';

const courses: Course[] = [
  {
    id: 1,
    title: '软件工程实践',
    teacher: '李老师',
    period: '周一 09:00',
    progress: 72,
    tag: '进行中',
    accentColor: '#206A5D'
  },
  {
    id: 2,
    title: '数据库系统设计',
    teacher: '王老师',
    period: '周三 14:00',
    progress: 48,
    tag: '作业待交',
    accentColor: '#B45309'
  },
  {
    id: 3,
    title: '移动应用开发',
    teacher: '陈老师',
    period: '周五 10:00',
    progress: 86,
    tag: '已更新',
    accentColor: '#2563EB'
  }
];

const tasks: TaskItem[] = [
  {
    title: '提交需求分析文档',
    course: '软件工程实践',
    due: '今晚 22:00'
  },
  {
    title: '完成第 5 章测验',
    course: '数据库系统设计',
    due: '明天 12:00'
  }
];

@Entry
@Component
struct Index {
  @State activeTab: string = 'course';

  build() {
    Column() {
      Scroll() {
        Column({ space: 18 }) {
          this.Header()
          this.Overview()
          this.TaskPanel()
          this.CourseSection()
        }
        .width('100%')
        .padding({ left: 16, right: 16, top: 18, bottom: 92 })
      }
      .layoutWeight(1)

      this.BottomTabs()
    }
    .width('100%')
    .height('100%')
    .backgroundColor('#F7F8FA')
  }

  @Builder
  Header() {
    Row() {
      Column({ space: 6 }) {
        Text('智慧课程')
          .fontSize(28)
          .fontWeight(FontWeight.Bold)
          .fontColor('#111827')
        Text('今天还有 2 个学习任务需要处理')
          .fontSize(14)
          .fontColor('#6B7280')
      }
      .alignItems(HorizontalAlign.Start)
      .layoutWeight(1)

      Text('学')
        .fontSize(18)
        .fontWeight(FontWeight.Bold)
        .fontColor('#FFFFFF')
        .width(44)
        .height(44)
        .textAlign(TextAlign.Center)
        .backgroundColor('#206A5D')
        .borderRadius(22)
    }
    .width('100%')
  }

  @Builder
  Overview() {
    Row({ space: 10 }) {
      this.StatItem('课程', '8', '#206A5D')
      this.StatItem('待办', '2', '#B45309')
      this.StatItem('完成率', '76%', '#2563EB')
    }
    .width('100%')
  }

  @Builder
  StatItem(label: string, value: string, color: string) {
    Column({ space: 6 }) {
      Text(value)
        .fontSize(22)
        .fontWeight(FontWeight.Bold)
        .fontColor(color)
      Text(label)
        .fontSize(12)
        .fontColor('#6B7280')
    }
    .height(84)
    .layoutWeight(1)
    .justifyContent(FlexAlign.Center)
    .backgroundColor('#FFFFFF')
    .borderRadius(8)
  }

  @Builder
  TaskPanel() {
    Column({ space: 12 }) {
      Row() {
        Text('今日任务')
          .fontSize(18)
          .fontWeight(FontWeight.Bold)
          .fontColor('#111827')
        Blank()
        Text('全部')
          .fontSize(13)
          .fontColor('#206A5D')
      }
      .width('100%')

      ForEach(tasks, (item: TaskItem) => {
        Row({ space: 12 }) {
          Column()
            .width(8)
            .height(42)
            .backgroundColor('#F2C94C')
            .borderRadius(4)

          Column({ space: 4 }) {
            Text(item.title)
              .fontSize(15)
              .fontWeight(FontWeight.Medium)
              .fontColor('#111827')
              .maxLines(1)
              .textOverflow({ overflow: TextOverflow.Ellipsis })
            Text(`${item.course} · ${item.due}`)
              .fontSize(12)
              .fontColor('#6B7280')
          }
          .alignItems(HorizontalAlign.Start)
          .layoutWeight(1)
        }
        .width('100%')
      }, (item: TaskItem) => item.title)
    }
    .width('100%')
    .padding(16)
    .backgroundColor('#FFFFFF')
    .borderRadius(8)
  }

  @Builder
  CourseSection() {
    Column({ space: 12 }) {
      Text('我的课程')
        .fontSize(18)
        .fontWeight(FontWeight.Bold)
        .fontColor('#111827')
        .width('100%')

      ForEach(courses, (course: Course) => {
        CourseCard({ course: course })
      }, (course: Course) => course.id.toString())
    }
    .width('100%')
    .alignItems(HorizontalAlign.Start)
  }

  @Builder
  BottomTabs() {
    Row() {
      this.TabItem('course', '课程')
      this.TabItem('task', '任务')
      this.TabItem('message', '消息')
      this.TabItem('mine', '我的')
    }
    .width('100%')
    .height(72)
    .padding({ left: 10, right: 10, bottom: 8 })
    .backgroundColor('#FFFFFF')
    .border({ width: { top: 1 }, color: '#E5E7EB' })
  }

  @Builder
  TabItem(key: string, label: string) {
    Column({ space: 4 }) {
      Text(this.activeTab === key ? '●' : '○')
        .fontSize(16)
        .fontColor(this.activeTab === key ? '#206A5D' : '#9CA3AF')
      Text(label)
        .fontSize(12)
        .fontColor(this.activeTab === key ? '#206A5D' : '#6B7280')
    }
    .layoutWeight(1)
    .height('100%')
    .justifyContent(FlexAlign.Center)
    .onClick(() => {
      this.activeTab = key;
    })
  }
}
