import { router } from '@kit.ArkUI';
import { Constants } from '../common/Constants';
import { TokenManager } from '../common/TokenManager';
import { AuthService } from '../service/AuthService';

@Entry
@Component
struct LoginPage {
  @State username: string = '';
  @State password: string = '';
  @State rememberLogin: boolean = true;
  @State isLoading: boolean = false;
  @State errorMsg: string = '';

  aboutToAppear(): void {
    this.loadRememberState();
  }

  private async loadRememberState(): Promise<void> {
    this.rememberLogin = await TokenManager.getRememberLogin();
    if (this.rememberLogin) {
      this.username = await TokenManager.getRememberUsername();
    }
  }

  build() {
    Scroll() {
      Column({ space: 22 }) {
        this.BrandSection()
        this.FormSection()
      }
      .width('100%')
      .height('100%')
      .padding({ left: 22, right: 22, top: 34, bottom: 28 })
    }
    .width('100%')
    .height('100%')
    .backgroundColor(Constants.BG_PAGE)
  }

  @Builder
  BrandSection() {
    Column({ space: 16 }) {
      Text('文')
        .fontSize(30)
        .fontWeight(FontWeight.Bold)
        .fontColor('#FFFFFF')
        .width(68)
        .height(68)
        .textAlign(TextAlign.Center)
        .backgroundColor(Constants.PRIMARY_COLOR)
        .borderRadius(20)

      Column({ space: 8 }) {
        Text('文枢')
          .fontSize(34)
          .fontWeight(FontWeight.Bold)
          .fontColor(Constants.TEXT_MAIN)
        Text('课程学习入口')
          .fontSize(14)
          .fontColor(Constants.TEXT_MUTED)
          .textAlign(TextAlign.Center)
          .lineHeight(21)
      }
      .alignItems(HorizontalAlign.Center)
    }
    .width('100%')
    .padding({ top: 22, bottom: 12 })
    .alignItems(HorizontalAlign.Center)
  }

  @Builder
  FormSection() {
    Column({ space: 16 }) {
      Column({ space: 6 }) {
        Text('登录学生端')
          .fontSize(22)
          .fontWeight(FontWeight.Bold)
          .fontColor(Constants.TEXT_MAIN)
          .width('100%')
        Text('使用学号或账号继续学习')
          .fontSize(13)
          .fontColor(Constants.TEXT_MUTED)
          .width('100%')
      }
      .width('100%')

      Text('账号')
        .fontSize(13)
        .fontWeight(FontWeight.Medium)
        .fontColor(Constants.TEXT_REGULAR)
        .width('100%')
      TextInput({ placeholder: '请输入学号或账号', text: this.username })
        .type(InputType.Normal)
        .height(50)
        .width('100%')
        .borderRadius(12)
        .backgroundColor(Constants.BG_MUTED)
        .border({ width: 1, color: Constants.CARD_BORDER })
        .padding({ left: 16, right: 16 })
        .fontSize(15)
        .fontColor(Constants.TEXT_MAIN)
        .onChange((value: string) => {
          this.username = value;
          this.errorMsg = '';
        })

      Text('密码')
        .fontSize(13)
        .fontWeight(FontWeight.Medium)
        .fontColor(Constants.TEXT_REGULAR)
        .width('100%')
      TextInput({ placeholder: '请输入密码', text: this.password })
        .type(InputType.Password)
        .height(50)
        .width('100%')
        .borderRadius(12)
        .backgroundColor(Constants.BG_MUTED)
        .border({ width: 1, color: Constants.CARD_BORDER })
        .padding({ left: 16, right: 16 })
        .fontSize(15)
        .fontColor(Constants.TEXT_MAIN)
        .onChange((value: string) => {
          this.password = value;
          this.errorMsg = '';
        })

      Row() {
        Row({ space: 8 }) {
          Checkbox()
            .select(this.rememberLogin)
            .selectedColor(Constants.PRIMARY_COLOR)
            .onChange((isChecked: boolean) => {
              this.rememberLogin = isChecked;
            })
          Text('记住状态')
            .fontSize(13)
            .fontColor(Constants.TEXT_MUTED)
            .onClick(() => {
              this.rememberLogin = !this.rememberLogin;
            })
        }

        Blank()

        Text('忘记密码')
          .fontSize(13)
          .fontWeight(FontWeight.Medium)
          .fontColor(Constants.PRIMARY_COLOR)
          .onClick(() => {
            router.pushUrl({ url: 'pages/ForgotPasswordPage' });
          })
        Blank().width(18)
        Text('注册账号')
          .fontSize(13)
          .fontWeight(FontWeight.Medium)
          .fontColor(Constants.PRIMARY_COLOR)
          .onClick(() => {
            router.pushUrl({ url: 'pages/RegisterPage' });
          })
      }
      .width('100%')

      if (this.errorMsg) {
        Text(this.errorMsg)
          .fontSize(13)
          .fontColor(Constants.DANGER_COLOR)
          .width('100%')
          .padding({ left: 12, right: 12, top: 10, bottom: 10 })
          .backgroundColor(Constants.DANGER_TINT)
          .borderRadius(10)
      }

      Button(this.isLoading ? '正在进入...' : '进入学生端')
        .type(ButtonType.Capsule)
        .width('100%')
        .height(50)
        .fontSize(15)
        .fontWeight(FontWeight.Bold)
        .fontColor('#FFFFFF')
        .backgroundColor(Constants.PRIMARY_COLOR)
        .enabled(!this.isLoading)
        .onClick(() => {
          this.handleLogin();
        })
    }
    .width('100%')
    .padding(20)
    .backgroundColor(Constants.BG_WHITE)
    .border({ width: 1, color: Constants.CARD_BORDER })
    .borderRadius(16)
  }

  async handleLogin() {
    if (!this.username.trim()) {
      this.errorMsg = '请输入学号或账号';
      return;
    }
    if (!this.password.trim()) {
      this.errorMsg = '请输入密码';
      return;
    }

    this.isLoading = true;
    this.errorMsg = '';

    try {
      const username = this.username.trim();
      const user = await AuthService.login(username, this.password, this.rememberLogin);
      await TokenManager.setRememberLogin(this.rememberLogin);
      if (this.rememberLogin) {
        await TokenManager.setRememberUsername(username);
      } else {
        await TokenManager.removeRememberUsername();
      }
      if (user.userType === 'TEACHER') {
        this.errorMsg = '教师端当前未适配鸿蒙端';
      } else {
        router.replaceUrl({ url: 'pages/MainTabPage' });
      }
    } catch (e) {
      this.errorMsg = (e as Error).message || '登录失败，请重试';
    } finally {
      this.isLoading = false;
    }
  }
}
