import { router } from '@kit.ArkUI';
import { Constants } from '../common/Constants';
import { StudentUi } from '../components/StudentUi';
import { CourseService } from '../service/CourseService';
import { HttpUtil } from '../common/HttpUtil';
import { CourseItem } from '../models/CourseModels';

interface ResourcePageResult {
  records: ResourceListItem[];
  page: number;
  pageSize: number;
  total: number;
}

interface ResourceListItem {
  id: number;
  resourceTitle: string;
  resourceType: string;
  fileName: string;
  fileSize: number;
  fileUrl: string;
  createdAt: string;
}

@Entry
@Component
struct ResourcesPage {
  @State courses: CourseItem[] = [];
  @State resources: ResourceListItem[] = [];
  @State loading: boolean = true;
  @State activeFilter: string = '全部';
  @State message: string = '';

  async aboutToAppear(): Promise<void> {
    await this.loadData();
  }

  async loadData(): Promise<void> {
    this.loading = true;
    try {
      this.courses = await CourseService.getMyCourses();
      const query: Record<string, string | number> = { 'pageSize': 50 };
      const res = await HttpUtil.get<ResourcePageResult>('/api/resources', query);
      this.resources = res.data.records || [];
    } catch (e) {
      this.courses = [];
      this.resources = [];
    } finally {
      this.loading = false;
    }
  }

  build() {
    Column() {
      this.TopBar()
      Scroll() {
        Column({ space: 16 }) {
          this.PageIntro()
          this.FilterRow()
          if (this.message) {
            Text(this.message)
              .fontSize(12)
              .fontColor(Constants.PRIMARY_COLOR)
              .width('100%')
              .padding(10)
              .backgroundColor(Constants.PRIMARY_TINT)
              .borderRadius(10)
          }
          this.CourseShortcut()
          this.ResourceList()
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
      Text('资源学习')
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
  PageIntro() {
    Text('课程资料')
      .fontSize(24)
      .fontWeight(FontWeight.Bold)
      .fontColor(Constants.TEXT_MAIN)
      .width('100%')
  }

  @Builder
  FilterRow() {
    Row({ space: 8 }) {
      this.FilterChip('全部')
      this.FilterChip('课件')
      this.FilterChip('文档')
      this.FilterChip('代码')
      this.FilterChip('链接')
    }
    .width('100%')
  }

  @Builder
  FilterChip(label: string) {
    Text(label)
      .fontSize(13)
      .fontColor(this.activeFilter === label ? Constants.PRIMARY_COLOR : Constants.TEXT_MUTED)
      .fontWeight(this.activeFilter === label ? FontWeight.Bold : FontWeight.Normal)
      .padding({ left: 12, right: 12, top: 8, bottom: 8 })
      .backgroundColor(this.activeFilter === label ? Constants.PRIMARY_TINT : Constants.BG_WHITE)
      .border({ width: 1, color: this.activeFilter === label ? Constants.PRIMARY_SOFT : Constants.CARD_BORDER })
      .borderRadius(16)
      .onClick(() => {
        this.activeFilter = label;
      })
  }

  @Builder
  CourseShortcut() {
    Column({ space: 12 }) {
      Text('按课程进入')
        .fontSize(17)
        .fontWeight(FontWeight.Bold)
        .fontColor(Constants.TEXT_MAIN)
        .width('100%')
      if (this.loading) {
        Text('正在加载课程')
          .fontSize(13)
          .fontColor(Constants.TEXT_MUTED)
          .width('100%')
      } else if (this.courses.length === 0) {
        Text('暂无课程资料')
          .fontSize(13)
          .fontColor(Constants.TEXT_MUTED)
          .width('100%')
      } else {
        ForEach(this.courses.slice(0, 3), (course: CourseItem) => {
          Row() {
            Column({ space: 4 }) {
              Text(StudentUi.courseName(course.courseInfo, course.className))
                .fontSize(15)
                .fontWeight(FontWeight.Bold)
                .fontColor(Constants.TEXT_MAIN)
              Text(`${course.resourceCount} 个资源 · ${course.videoCount} 个视频`)
                .fontSize(12)
                .fontColor(Constants.TEXT_MUTED)
            }
            .alignItems(HorizontalAlign.Start)
            .layoutWeight(1)
            Text('进入')
              .fontSize(12)
              .fontColor(Constants.PRIMARY_COLOR)
          }
          .width('100%')
          .padding(12)
          .backgroundColor(Constants.BG_MUTED)
          .borderRadius(12)
          .onClick(() => {
            router.pushUrl({ url: 'pages/CourseDetail', params: { classId: course.id } });
          })
        }, (course: CourseItem) => course.id.toString())
      }
    }
    .width('100%')
    .padding(16)
    .backgroundColor(Constants.BG_WHITE)
    .borderRadius(16)
  }

  @Builder
  ResourceList() {
    Column({ space: 12 }) {
      Text('推荐资源')
        .fontSize(17)
        .fontWeight(FontWeight.Bold)
        .fontColor(Constants.TEXT_MAIN)
        .width('100%')

      if (this.loading) {
        Text('正在加载资源...')
          .fontSize(13)
          .fontColor(Constants.TEXT_MUTED)
          .width('100%')
          .textAlign(TextAlign.Center)
          .padding(24)
      } else if (this.filteredResources().length === 0) {
        Text('暂无资源')
          .fontSize(13)
          .fontColor(Constants.TEXT_MUTED)
          .width('100%')
          .textAlign(TextAlign.Center)
          .padding(24)
      } else {
        ForEach(this.filteredResources(), (item: ResourceListItem) => {
          Row({ space: 12 }) {
            Text(StudentUi.resourceLabel(item.resourceType))
              .fontSize(11)
              .fontWeight(FontWeight.Bold)
              .fontColor('#FFFFFF')
              .width(42)
              .height(42)
              .textAlign(TextAlign.Center)
              .backgroundColor(StudentUi.resourceColor(item.resourceType))
              .borderRadius(12)
            Column({ space: 4 }) {
              Text(item.resourceTitle)
                .fontSize(15)
                .fontWeight(FontWeight.Bold)
                .fontColor(Constants.TEXT_MAIN)
              Text(`${item.fileName || '在线资源'} · ${CourseService.formatFileSize(item.fileSize) || ''}`)
                .fontSize(12)
                .fontColor(Constants.TEXT_MUTED)
            }
            .alignItems(HorizontalAlign.Start)
            .layoutWeight(1)
          }
          .width('100%')
          .padding(12)
          .backgroundColor(Constants.BG_WHITE)
          .border({ width: 1, color: Constants.CARD_BORDER })
          .borderRadius(14)
          .onClick(() => {
            this.message = `${item.resourceTitle} 已加入学习记录`;
          })
        }, (item: ResourceListItem) => item.id.toString())
      }
    }
    .width('100%')
  }

  filteredResources(): ResourceListItem[] {
    if (this.activeFilter === '全部') {
      return this.resources;
    }
    const typeMap: Record<string, string> = {
      '课件': 'PPT',
      '文档': 'PDF',
      '代码': 'CODE',
      '链接': 'LINK',
    };
    const filterType = typeMap[this.activeFilter] || '';
    return this.resources.filter((item: ResourceListItem) => item.resourceType === filterType);
  }
}
