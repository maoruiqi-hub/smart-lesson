import { router } from '@kit.ArkUI';
import { Constants } from '../common/Constants';
import { AuthService } from '../service/AuthService';

@Entry
@Component
struct ForgotPasswordPage {
  @State email: string = '';
  @State code: string = '';
  @State password: string = '';
  @State confirmPassword: string = '';
  @State isSendingCode: boolean = false;
  @State isSubmitting: boolean = false;
  @State countdown: number = 0;
  @State message: string = '';
  @State success: boolean = false;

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
        Column({ space: 16 }) {
          Text('忘记密码')
            .fontSize(24)
            .fontWeight(FontWeight.Bold)
            .fontColor(Constants.TEXT_MAIN)
            .width('100%')
            .padding({ top: 4, bottom: 2 })

          this.EmailField()
          this.FormField('验证码', '请输入验证码', this.code, false, (value: string) => {
            this.code = value;
          })
          this.FormField('新密码', '请输入新密码', this.password, true, (value: string) => {
            this.password = value;
          })
          this.FormField('确认密码', '请再次输入新密码', this.confirmPassword, true, (value: string) => {
            this.confirmPassword = value;
          })

          if (this.message) {
            Text(this.message)
              .fontSize(13)
              .fontColor(this.success ? Constants.SUCCESS_COLOR : Constants.DANGER_COLOR)
              .width('100%')
              .padding({ left: 12, right: 12, top: 10, bottom: 10 })
              .backgroundColor(this.success ? Constants.SUCCESS_TINT : Constants.DANGER_TINT)
              .borderRadius(10)
          }

          Button(this.isSubmitting ? '重置中...' : '重置密码')
            .type(ButtonType.Capsule)
            .width('100%')
            .height(50)
            .fontSize(15)
            .fontWeight(FontWeight.Bold)
            .fontColor('#FFFFFF')
            .backgroundColor(Constants.PRIMARY_COLOR)
            .enabled(!this.isSubmitting)
            .onClick(() => {
              this.handleReset();
            })

          Text('返回登录')
            .fontSize(13)
            .fontWeight(FontWeight.Medium)
            .fontColor(Constants.PRIMARY_COLOR)
            .width('100%')
            .textAlign(TextAlign.Center)
            .onClick(() => {
              router.back();
            })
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
      Text('找回密码')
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
  EmailField() {
    Column({ space: 8 }) {
      Text('邮箱')
        .fontSize(13)
        .fontWeight(FontWeight.Medium)
        .fontColor(Constants.TEXT_REGULAR)
        .width('100%')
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
            this.message = '';
          })
        Button(this.codeButtonText())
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

  @Builder
  FormField(label: string, placeholder: string, value: string, password: boolean, onChange: (v: string) => void) {
    Column({ space: 8 }) {
      Text(label)
        .fontSize(13)
        .fontWeight(FontWeight.Medium)
        .fontColor(Constants.TEXT_REGULAR)
        .width('100%')
      TextInput({ placeholder: placeholder, text: value })
        .type(password ? InputType.Password : InputType.Normal)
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
          this.message = '';
        })
    }
    .width('100%')
  }

  codeButtonText(): string {
    if (this.isSendingCode) {
      return '发送中...';
    }
    if (this.countdown > 0) {
      return `${this.countdown}s`;
    }
    return '获取验证码';
  }

  async handleSendCode(): Promise<void> {
    if (!this.email.trim()) {
      this.success = false;
      this.message = '请输入邮箱';
      return;
    }
    this.isSendingCode = true;
    this.message = '';
    try {
      await AuthService.sendVerificationCode(this.email.trim(), 'RESET_PASSWORD');
      this.success = true;
      this.message = '验证码已发送';
      this.countdown = 60;
      this.timer = setInterval(() => {
        this.countdown--;
        if (this.countdown <= 0) {
          clearInterval(this.timer);
        }
      }, 1000);
    } catch (e) {
      this.success = false;
      this.message = (e as Error).message || '验证码发送失败';
    } finally {
      this.isSendingCode = false;
    }
  }

  async handleReset(): Promise<void> {
    if (!this.email.trim() || !this.code.trim() || !this.password.trim() || !this.confirmPassword.trim()) {
      this.success = false;
      this.message = '请填写完整信息';
      return;
    }
    if (this.password !== this.confirmPassword) {
      this.success = false;
      this.message = '两次输入的新密码不一致';
      return;
    }
    if (this.password.length < 6) {
      this.success = false;
      this.message = '密码长度不能少于6位';
      return;
    }
    this.isSubmitting = true;
    this.message = '';
    try {
      await AuthService.resetPassword(this.email.trim(), this.code.trim(), this.password, this.confirmPassword);
      this.success = true;
      this.message = '密码已重置，请返回登录';
    } catch (e) {
      this.success = false;
      this.message = (e as Error).message || '密码重置失败';
    } finally {
      this.isSubmitting = false;
    }
  }
}
