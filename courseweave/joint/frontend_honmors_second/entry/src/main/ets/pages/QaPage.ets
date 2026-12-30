import { router } from '@kit.ArkUI';
import { Constants } from '../common/Constants';

interface QaMeeting {
  id: number;
  topic: string;
  teacher: string;
  time: string;
  status: string;
  count: number;
}

interface QaQuestionItem {
  id: number;
  title: string;
  course: string;
  status: string;
  time: string;
  content: string;
  answer: string;
}

const meetings: QaMeeting[] = [
  { id: 101, topic: 'Python 函数与模块', teacher: '郭老师', time: '20:00', status: 'ACTIVE', count: 42 },
  { id: 102, topic: '期中试卷解析', teacher: '李老师', time: '明天 14:00', status: 'PENDING', count: 15 }
];

const seedQuestions: QaQuestionItem[] = [
  {
    id: 1,
    title: '数据库索引什么时候会失效？',
    course: '数据库系统设计',
    status: 'ANSWERED',
    time: '10:12',
    content: '函数和隐式转换会影响索引吗？',
    answer: '会。优先检查函数处理、类型转换和最左前缀。'
  },
  {
    id: 2,
    title: '递归函数出口怎么判断？',
    course: '程序设计基础',
    status: 'OPEN',
    time: '09:40',
    content: '递归出口怎么判断？',
    answer: ''
  }
];

@Entry
@Component
struct QaPage {
  @State questions: QaQuestionItem[] = seedQuestions;
  @State selectedId: number = 1;
  @State courseName: string = '数据库系统设计';
  @State title: string = '';
  @State content: string = '';
  @State message: string = '';

  build() {
    Column() {
      this.TopBar()
      Scroll() {
        Column({ space: 14 }) {
          this.Dashboard()
          this.LiveMeetings()
          this.QuestionForm()
          this.QuestionList()
          this.DetailCard()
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
      Text('互动答疑')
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
  Dashboard() {
    Column({ space: 12 }) {
      Text('答疑中心')
        .fontSize(24)
        .fontWeight(FontWeight.Bold)
        .fontColor(Constants.TEXT_MAIN)
        .width('100%')

      Row({ space: 10 }) {
        this.StatCard('待回复', `${this.openCount()}`, Constants.WARNING_COLOR, Constants.WARNING_TINT)
        this.StatCard('已回复', `${this.answeredCount()}`, Constants.SUCCESS_COLOR, Constants.SUCCESS_TINT)
        this.StatCard('视频答疑', `${meetings.length}`, Constants.PRIMARY_COLOR, Constants.PRIMARY_TINT)
      }
      .width('100%')
    }
    .width('100%')
  }

  @Builder
  LiveMeetings() {
    Column({ space: 10 }) {
      this.SectionTitle('视频实时答疑')
      ForEach(meetings, (item: QaMeeting) => {
        Column({ space: 10 }) {
          Row() {
            Column({ space: 5 }) {
              Row({ space: 8 }) {
                Text(item.status === 'ACTIVE' ? '正在进行' : '即将开始')
                  .fontSize(11)
                  .fontColor(item.status === 'ACTIVE' ? Constants.DANGER_COLOR : Constants.PRIMARY_COLOR)
                  .padding({ left: 8, right: 8, top: 3, bottom: 3 })
                  .backgroundColor(item.status === 'ACTIVE' ? Constants.DANGER_TINT : Constants.PRIMARY_TINT)
                  .borderRadius(8)
                Text(item.time)
                  .fontSize(12)
                  .fontColor(Constants.TEXT_MUTED)
              }
              Text(item.topic)
                .fontSize(16)
                .fontWeight(FontWeight.Bold)
                .fontColor(Constants.TEXT_MAIN)
                .maxLines(1)
                .textOverflow({ overflow: TextOverflow.Ellipsis })
              Text(`${item.teacher} · ${item.count} 人`)
                .fontSize(12)
                .fontColor(Constants.TEXT_MUTED)
            }
            .alignItems(HorizontalAlign.Start)
            .layoutWeight(1)

            Button(item.status === 'ACTIVE' ? '进入' : '预约')
              .type(ButtonType.Capsule)
              .height(36)
              .fontSize(12)
              .fontColor(item.status === 'ACTIVE' ? '#FFFFFF' : Constants.PRIMARY_COLOR)
              .backgroundColor(item.status === 'ACTIVE' ? Constants.PRIMARY_COLOR : Constants.PRIMARY_TINT)
              .onClick(() => {
                this.message = item.status === 'ACTIVE' ? '正在连接答疑室' : '已预约提醒';
              })
          }
          .width('100%')
        }
        .width('100%')
        .padding(14)
        .backgroundColor(Constants.BG_WHITE)
        .border({ width: 1, color: item.status === 'ACTIVE' ? Constants.PRIMARY_SOFT : Constants.CARD_BORDER })
        .borderRadius(14)
      }, (item: QaMeeting) => item.id.toString())

      if (this.message) {
        Text(this.message)
          .fontSize(12)
          .fontColor(Constants.PRIMARY_COLOR)
          .width('100%')
      }
    }
    .width('100%')
  }

  @Builder
  QuestionForm() {
    Column({ space: 12 }) {
      this.SectionTitle('图文提问')
      this.InputField('课程', '选择课程', this.courseName, (value: string) => {
        this.courseName = value;
      })
      this.InputField('标题', '问题标题', this.title, (value: string) => {
        this.title = value;
      })
      TextInput({ placeholder: '问题描述', text: this.content })
        .height(86)
        .width('100%')
        .borderRadius(12)
        .backgroundColor(Constants.BG_MUTED)
        .border({ width: 1, color: Constants.CARD_BORDER })
        .padding({ left: 14, right: 14 })
        .fontSize(14)
        .fontColor(Constants.TEXT_MAIN)
        .onChange((value: string) => {
          this.content = value;
          this.message = '';
        })
      Button('发送问题')
        .type(ButtonType.Capsule)
        .height(44)
        .width('100%')
        .fontSize(14)
        .fontColor('#FFFFFF')
        .backgroundColor(Constants.PRIMARY_COLOR)
        .onClick(() => {
          this.submitQuestion();
        })
    }
    .width('100%')
    .padding(16)
    .backgroundColor(Constants.BG_WHITE)
    .borderRadius(16)
  }

  @Builder
  QuestionList() {
    Column({ space: 10 }) {
      this.SectionTitle('历史提问')
      ForEach(this.questions, (item: QaQuestionItem) => {
        Row({ space: 12 }) {
          Column({ space: 6 }) {
            Row() {
              this.StatusTag(item.status)
              Blank()
              Text(item.time)
                .fontSize(11)
                .fontColor(Constants.TEXT_SECONDARY)
            }
            .width('100%')
            Text(item.title)
              .fontSize(15)
              .fontWeight(FontWeight.Bold)
              .fontColor(Constants.TEXT_MAIN)
              .maxLines(1)
              .textOverflow({ overflow: TextOverflow.Ellipsis })
            Text(item.course)
              .fontSize(12)
              .fontColor(Constants.TEXT_MUTED)
          }
          .alignItems(HorizontalAlign.Start)
          .layoutWeight(1)
        }
        .width('100%')
        .padding(14)
        .backgroundColor(this.selectedId === item.id ? Constants.PRIMARY_TINT : Constants.BG_WHITE)
        .border({ width: 1, color: this.selectedId === item.id ? Constants.PRIMARY_SOFT : Constants.CARD_BORDER })
        .borderRadius(14)
        .onClick(() => {
          this.selectedId = item.id;
        })
      }, (item: QaQuestionItem) => item.id.toString())
    }
    .width('100%')
  }

  @Builder
  DetailCard() {
    Column({ space: 12 }) {
      this.SectionTitle('问题详情')
      if (this.selectedQuestion()) {
        Text(this.selectedQuestion()?.title || '')
          .fontSize(17)
          .fontWeight(FontWeight.Bold)
          .fontColor(Constants.TEXT_MAIN)
          .width('100%')
        Text(this.selectedQuestion()?.content || '')
          .fontSize(14)
          .fontColor(Constants.TEXT_REGULAR)
          .lineHeight(22)
          .width('100%')
          .padding(12)
          .backgroundColor(Constants.BG_MUTED)
          .borderRadius(12)
        if (this.selectedQuestion()?.answer) {
          Column({ space: 6 }) {
            Text('教师回复')
              .fontSize(12)
              .fontWeight(FontWeight.Bold)
              .fontColor(Constants.PRIMARY_COLOR)
            Text(this.selectedQuestion()?.answer || '')
              .fontSize(14)
              .fontColor(Constants.TEXT_REGULAR)
              .lineHeight(22)
          }
          .width('100%')
          .padding(12)
          .backgroundColor(Constants.PRIMARY_TINT)
          .borderRadius(12)
        } else {
          Text('等待教师回复')
            .fontSize(13)
            .fontColor(Constants.WARNING_COLOR)
            .width('100%')
            .padding(12)
            .backgroundColor(Constants.WARNING_TINT)
            .borderRadius(12)
        }
      }
    }
    .width('100%')
    .padding(16)
    .backgroundColor(Constants.BG_WHITE)
    .borderRadius(16)
  }

  @Builder
  SectionTitle(title: string) {
    Text(title)
      .fontSize(17)
      .fontWeight(FontWeight.Bold)
      .fontColor(Constants.TEXT_MAIN)
      .width('100%')
  }

  @Builder
  StatCard(label: string, value: string, color: string, bg: string) {
    Column({ space: 5 }) {
      Text(value)
        .fontSize(20)
        .fontWeight(FontWeight.Bold)
        .fontColor(color)
      Text(label)
        .fontSize(11)
        .fontColor(Constants.TEXT_MUTED)
    }
    .height(76)
    .layoutWeight(1)
    .justifyContent(FlexAlign.Center)
    .backgroundColor(bg)
    .borderRadius(12)
  }

  @Builder
  StatusTag(status: string) {
    Text(status === 'ANSWERED' ? '已回复' : '待回复')
      .fontSize(11)
      .fontColor(status === 'ANSWERED' ? Constants.SUCCESS_COLOR : Constants.WARNING_COLOR)
      .padding({ left: 8, right: 8, top: 3, bottom: 3 })
      .backgroundColor(status === 'ANSWERED' ? Constants.SUCCESS_TINT : Constants.WARNING_TINT)
      .borderRadius(8)
  }

  @Builder
  InputField(label: string, placeholder: string, value: string, onChange: (v: string) => void) {
    Column({ space: 7 }) {
      Text(label)
        .fontSize(13)
        .fontColor(Constants.TEXT_REGULAR)
        .fontWeight(FontWeight.Medium)
      TextInput({ placeholder: placeholder, text: value })
        .height(46)
        .width('100%')
        .borderRadius(12)
        .backgroundColor(Constants.BG_MUTED)
        .border({ width: 1, color: Constants.CARD_BORDER })
        .padding({ left: 14, right: 14 })
        .fontSize(14)
        .fontColor(Constants.TEXT_MAIN)
        .onChange((next: string) => {
          onChange(next);
          this.message = '';
        })
    }
    .width('100%')
  }

  selectedQuestion(): QaQuestionItem | null {
    const result = this.questions.find((item: QaQuestionItem) => item.id === this.selectedId);
    return result || null;
  }

  openCount(): number {
    return this.questions.filter((item: QaQuestionItem) => item.status === 'OPEN').length;
  }

  answeredCount(): number {
    return this.questions.filter((item: QaQuestionItem) => item.status === 'ANSWERED').length;
  }

  submitQuestion(): void {
    if (!this.title.trim() || !this.content.trim()) {
      this.message = '请填写标题和内容';
      return;
    }
    const now = new Date();
    const next: QaQuestionItem = {
      id: now.getTime(),
      title: this.title.trim(),
      course: this.courseName.trim() || '未选择课程',
      status: 'OPEN',
      time: `${now.getHours().toString().padStart(2, '0')}:${now.getMinutes().toString().padStart(2, '0')}`,
      content: this.content.trim(),
      answer: ''
    };
    this.questions = [next].concat(this.questions);
    this.selectedId = next.id;
    this.title = '';
    this.content = '';
    this.message = '问题已发送';
  }
}
