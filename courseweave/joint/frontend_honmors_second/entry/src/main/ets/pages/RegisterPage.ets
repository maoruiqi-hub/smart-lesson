import { router } from '@kit.ArkUI';
import { Constants } from '../common/Constants';
import { AuthService, RegisterRequest } from '../service/AuthService';

@Entry
@Component
struct RegisterPage {
  @State school: string = '';
  @State studentNo: string = '';
  @State email: string = '';
  @State code: string = '';
  @State realName: string = '';
  @State password: string = '';
  @State confirmPassword: string = '';
  @State isLoading: boolean = false;
  @State isSendingCode: boolean = false;
  @State errorMsg: string = '';
  @State countdown: number = 0;
  @State showSchoolOptions: boolean = false;

  private schools: string[] = ['东北大学', '清华大学', '北京大学', '浙江大学', '上海交通大学', '复旦大学', '哈尔滨工业大学'];

  private timer: number = 0;

  aboutToDisappear(): void {
    if (this.timer) {
      clearInterval(this.timer);
    }
  }

  build() {
    Column() {
      this.TopBar()

      Scroll() {
        Column({ space: 14 }) {
          Text('创建学生账号')
            .fontSize(24)
            .fontWeight(FontWeight.Bold)
            .fontColor(Constants.TEXT_MAIN)
            .width('100%')
            .padding({ top: 4, bottom: 2 })

          this.SectionTitle('学校信息')
          this.SchoolSelectField()
          this.FormField('学号', '请输入学号', this.studentNo, (v: string) => {
            this.studentNo = v;
          })
          this.FormField('姓名', '请输入姓名（选填）', this.realName, (v: string) => {
            this.realName = v;
          })

          this.SectionTitle('账号验证')
          this.EmailCodeField()
          this.FormField('验证码', '请输入邮箱验证码', this.code, (v: string) => {
            this.code = v;
          })

          this.SectionTitle('设置密码')
          this.PasswordField('密码', '请输入密码（至少6位）', this.password, (v: string) => {
            this.password = v;
          })
          this.PasswordField('确认密码', '请再次输入密码', this.confirmPassword, (v: string) => {
            this.confirmPassword = v;
          })

          if (this.errorMsg) {
            Text(this.errorMsg)
              .fontSize(13)
              .fontColor(Constants.DANGER_COLOR)
              .width('100%')
              .padding({ left: 12, right: 12, top: 10, bottom: 10 })
              .backgroundColor(Constants.DANGER_TINT)
              .borderRadius(10)
          }

          Button(this.isLoading ? '注册中...' : '创建并进入')
            .type(ButtonType.Capsule)
            .width('100%')
            .height(50)
            .fontSize(15)
            .fontWeight(FontWeight.Bold)
            .fontColor('#FFFFFF')
            .backgroundColor(Constants.PRIMARY_COLOR)
            .enabled(!this.isLoading)
            .onClick(() => {
              this.handleRegister();
            })

          Row({ space: 5 }) {
            Text('已有账号？')
              .fontSize(13)
              .fontColor(Constants.TEXT_MUTED)
            Text('返回登录')
              .fontSize(13)
              .fontWeight(FontWeight.Medium)
              .fontColor(Constants.PRIMARY_COLOR)
              .onClick(() => {
                router.back();
              })
          }
          .justifyContent(FlexAlign.Center)
          .width('100%')
          .margin({ bottom: 18 })
        }
        .width('100%')
        .padding({ left: 22, right: 22, top: 12, bottom: 28 })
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
      Text('注册')
        .fontSize(18)
        .fontWeight(FontWeight.Bold)
        .fontColor(Constants.TEXT_MAIN)
        .layoutWeight(1)
        .textAlign(TextAlign.Center)
      Blank().width(42)
    }
    .width('100%')
    .padding({ left: 16, right: 16, top: 14, bottom: 8 })
  }

  @Builder
  SectionTitle(title: string) {
    Text(title)
      .fontSize(15)
      .fontWeight(FontWeight.Bold)
      .fontColor(Constants.TEXT_MAIN)
      .width('100%')
      .margin({ top: 8 })
  }

  @Builder
  FormField(label: string, placeholder: string, value: string, onChange: (v: string) => void) {
    Column({ space: 8 }) {
      Text(label)
        .fontSize(13)
        .fontWeight(FontWeight.Medium)
        .fontColor(Constants.TEXT_REGULAR)
        .width('100%')
        .textAlign(TextAlign.Start)
      TextInput({ placeholder: placeholder, text: value })
        .type(InputType.Normal)
        .height(50)
        .width('100%')
        .borderRadius(12)
        .backgroundColor(Constants.BG_WHITE)
        .border({ width: 1, color: Constants.CARD_BORDER })
        .padding({ left: 16, right: 16 })
        .fontSize(14)
        .fontColor(Constants.TEXT_MAIN)
        .onChange((next: string) => {
          onChange(next);
          this.errorMsg = '';
        })
    }
    .width('100%')
  }

  @Builder
  SchoolSelectField() {
    Column({ space: 8 }) {
      Text('学校')
        .fontSize(13)
        .fontWeight(FontWeight.Medium)
        .fontColor(Constants.TEXT_REGULAR)
        .width('100%')
        .textAlign(TextAlign.Start)
      Row() {
        Text(this.school || '请选择学校')
          .fontSize(14)
          .fontColor(this.school ? Constants.TEXT_MAIN : Constants.TEXT_SECONDARY)
          .layoutWeight(1)
        Text(this.showSchoolOptions ? '收起' : '选择')
          .fontSize(13)
          .fontColor(Constants.PRIMARY_COLOR)
      }
      .width('100%')
      .height(50)
      .padding({ left: 16, right: 16 })
      .backgroundColor(Constants.BG_WHITE)
      .border({ width: 1, color: Constants.CARD_BORDER })
      .borderRadius(12)
      .onClick(() => {
        this.showSchoolOptions = !this.showSchoolOptions;
      })

      if (this.showSchoolOptions) {
        Column({ space: 0 }) {
          ForEach(this.schools, (item: string) => {
            Text(item)
              .fontSize(14)
              .fontColor(this.school === item ? Constants.PRIMARY_COLOR : Constants.TEXT_MAIN)
              .fontWeight(this.school === item ? FontWeight.Bold : FontWeight.Normal)
              .width('100%')
              .height(42)
              .padding({ left: 16, right: 16 })
              .backgroundColor(this.school === item ? Constants.PRIMARY_TINT : Constants.BG_WHITE)
              .onClick(() => {
                this.school = item;
                this.showSchoolOptions = false;
                this.errorMsg = '';
              })
          }, (item: string) => item)
        }
        .width('100%')
        .backgroundColor(Constants.BG_WHITE)
        .border({ width: 1, color: Constants.CARD_BORDER })
        .borderRadius(12)
      }
    }
    .width('100%')
  }

  @Builder
  PasswordField(label: string, placeholder: string, value: string, onChange: (v: string) => void) {
    Column({ space: 8 }) {
      Text(label)
        .fontSize(13)
        .fontWeight(FontWeight.Medium)
        .fontColor(Constants.TEXT_REGULAR)
        .width('100%')
        .textAlign(TextAlign.Start)
      TextInput({ placeholder: placeholder, text: value })
        .type(InputType.Password)
        .height(50)
        .width('100%')
        .borderRadius(12)
        .backgroundColor(Constants.BG_WHITE)
        .border({ width: 1, color: Constants.CARD_BORDER })
        .padding({ left: 16, right: 16 })
        .fontSize(14)
        .fontColor(Constants.TEXT_MAIN)
        .onChange((next: string) => {
          onChange(next);
          this.errorMsg = '';
        })
    }
    .width('100%')
  }

  @Builder
  EmailCodeField() {
    Column({ space: 8 }) {
      Text('邮箱')
        .fontSize(13)
        .fontWeight(FontWeight.Medium)
        .fontColor(Constants.TEXT_REGULAR)
        .width('100%')
        .textAlign(TextAlign.Start)
      Row({ space: 10 }) {
        TextInput({ placeholder: '请输入邮箱', text: this.email })
          .type(InputType.Email)
          .height(50)
          .layoutWeight(1)
          .borderRadius(12)
          .backgroundColor(Constants.BG_WHITE)
          .border({ width: 1, color: Constants.CARD_BORDER })
          .padding({ left: 16, right: 16 })
          .fontSize(14)
          .fontColor(Constants.TEXT_MAIN)
          .onChange((value: string) => {
            this.email = value;
            this.errorMsg = '';
          })
        Button(this.getCodeButtonText())
          .type(ButtonType.Capsule)
          .height(50)
          .fontSize(13)
          .fontColor('#FFFFFF')
          .backgroundColor(Constants.PRIMARY_COLOR)
          .enabled(!this.isSendingCode && this.countdown === 0)
          .onClick(() => {
            this.handleSendCode();
          })
      }
      .width('100%')
    }
    .width('100%')
  }

  getCodeButtonText(): string {
    if (this.isSendingCode) {
      return '发送中...';
    }
    if (this.countdown > 0) {
      return `${this.countdown}s`;
    }
    return '发送验证码';
  }

  async handleSendCode() {
    if (!this.email.trim()) {
      this.errorMsg = '请输入邮箱';
      return;
    }
    this.isSendingCode = true;
    try {
      await AuthService.sendVerificationCode(this.email.trim(), 'REGISTER');
      this.countdown = 60;
      this.timer = setInterval(() => {
        this.countdown--;
        if (this.countdown <= 0) {
          clearInterval(this.timer);
        }
      }, 1000);
    } catch (e) {
      this.errorMsg = (e as Error).message || '发送失败';
    } finally {
      this.isSendingCode = false;
    }
  }

  async handleRegister() {
    if (!this.school.trim() || !this.studentNo.trim() || !this.email.trim() ||
        !this.code.trim() || !this.password.trim() || !this.confirmPassword.trim()) {
      this.errorMsg = '请填写完整信息';
      return;
    }
    if (this.password !== this.confirmPassword) {
      this.errorMsg = '两次输入的密码不一致';
      return;
    }
    if (this.password.length < 6) {
      this.errorMsg = '密码长度不能少于6位';
      return;
    }

    this.isLoading = true;
    this.errorMsg = '';

    try {
      const regReq: RegisterRequest = {
        userType: 'STUDENT',
        school: this.school.trim(),
        studentNo: this.studentNo.trim(),
        email: this.email.trim(),
        code: this.code.trim(),
        password: this.password,
        confirmPassword: this.confirmPassword,
        realName: this.realName.trim() || undefined,
      };
      await AuthService.register(regReq);
      router.replaceUrl({ url: 'pages/MainTabPage' });
    } catch (e) {
      this.errorMsg = (e as Error).message || '注册失败，请重试';
    } finally {
      this.isLoading = false;
    }
  }
}
