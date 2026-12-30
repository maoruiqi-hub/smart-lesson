import { router } from '@kit.ArkUI';
import { Constants } from '../common/Constants';
import { AuthService, UpdateProfileRequest } from '../service/AuthService';
import { UserInfo } from '../models/User';

@Entry
@Component
struct SettingsPage {
  @State user: UserInfo | null = null;
  @State realName: string = '';
  @State email: string = '';
  @State emailCode: string = '';
  @State isSendingEmailCode: boolean = false;
  @State emailCountdown: number = 0;
  @State oldPassword: string = '';
  @State newPassword: string = '';
  @State confirmPassword: string = '';
  @State message: string = '';
  @State saving: boolean = false;
  private emailTimer: number = 0;

  async aboutToAppear(): Promise<void> {
    this.user = await AuthService.getCachedUser();
    this.realName = this.user?.realName || '';
    this.email = this.user?.email || '';
  }

  aboutToDisappear(): void {
    if (this.emailTimer) {
      clearInterval(this.emailTimer);
      this.emailTimer = 0;
    }
  }

  build() {
    Column() {
      this.TopBar()
      Scroll() {
        Column({ space: 16 }) {
          this.ProfileCard()
          this.PasswordCard()
          if (this.message) {
            Text(this.message)
              .fontSize(12)
              .fontColor(this.message.indexOf('成功') >= 0 ? Constants.SUCCESS_COLOR : Constants.DANGER_COLOR)
              .width('100%')
          }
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
      Text('个人设置')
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
  ProfileCard() {
    Column({ space: 12 }) {
      Text('资料信息')
        .fontSize(17)
        .fontWeight(FontWeight.Bold)
        .fontColor(Constants.TEXT_MAIN)
        .width('100%')
      this.InputField('姓名', '请输入姓名', this.realName, false, (v: string) => {
        this.realName = v;
      })
      this.InputField('邮箱', '请输入邮箱', this.email, false, (v: string) => {
        this.email = v;
        this.emailCode = '';
      })
      if (this.isEmailChanged()) {
        this.EmailCodeField()
      }
      Text(`${this.user?.profile?.school || '学校未完善'} · ${this.user?.profile?.studentNo || '学号未完善'}`)
        .fontSize(12)
        .fontColor(Constants.TEXT_MUTED)
        .width('100%')
      Button(this.saving ? '保存中...' : '保存资料')
        .type(ButtonType.Capsule)
        .height(44)
        .fontSize(13)
        .fontColor('#FFFFFF')
        .backgroundColor(Constants.PRIMARY_COLOR)
        .enabled(!this.saving)
        .onClick(() => {
          this.saveProfile();
        })
    }
    .width('100%')
    .padding(16)
    .backgroundColor(Constants.BG_WHITE)
    .borderRadius(16)
  }

  @Builder
  PasswordCard() {
    Column({ space: 12 }) {
      Text('修改密码')
        .fontSize(17)
        .fontWeight(FontWeight.Bold)
        .fontColor(Constants.TEXT_MAIN)
        .width('100%')
      this.InputField('旧密码', '请输入旧密码', this.oldPassword, true, (v: string) => {
        this.oldPassword = v;
      })
      this.InputField('新密码', '请输入新密码', this.newPassword, true, (v: string) => {
        this.newPassword = v;
      })
      this.InputField('确认新密码', '请再次输入新密码', this.confirmPassword, true, (v: string) => {
        this.confirmPassword = v;
      })
      Button('更新密码')
        .type(ButtonType.Capsule)
        .height(44)
        .fontSize(13)
        .fontColor(Constants.PRIMARY_COLOR)
        .backgroundColor(Constants.PRIMARY_TINT)
        .onClick(() => {
          this.changePassword();
        })
    }
    .width('100%')
    .padding(16)
    .backgroundColor(Constants.BG_WHITE)
    .borderRadius(16)
  }

  @Builder
  InputField(label: string, placeholder: string, value: string, password: boolean, onChange: (v: string) => void) {
    Column({ space: 8 }) {
      Text(label)
        .fontSize(13)
        .fontColor(Constants.TEXT_REGULAR)
        .fontWeight(FontWeight.Medium)
        .width('100%')
        .textAlign(TextAlign.Start)
      TextInput({ placeholder: placeholder, text: value })
        .type(password ? InputType.Password : InputType.Normal)
        .height(48)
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

  @Builder
  EmailCodeField() {
    Column({ space: 8 }) {
      Text('邮箱验证码')
        .fontSize(13)
        .fontColor(Constants.TEXT_REGULAR)
        .fontWeight(FontWeight.Medium)
        .width('100%')
        .textAlign(TextAlign.Start)
      Row({ space: 10 }) {
        TextInput({ placeholder: '请输入验证码', text: this.emailCode })
          .height(48)
          .layoutWeight(1)
          .borderRadius(12)
          .backgroundColor(Constants.BG_MUTED)
          .border({ width: 1, color: Constants.CARD_BORDER })
          .padding({ left: 14, right: 14 })
          .fontSize(14)
          .fontColor(Constants.TEXT_MAIN)
          .onChange((next: string) => {
            this.emailCode = next;
            this.message = '';
          })
        Button(this.emailCountdown > 0 ? `${this.emailCountdown}s` : '发送验证码')
          .type(ButtonType.Capsule)
          .height(48)
          .width(112)
          .fontSize(13)
          .fontColor(Constants.PRIMARY_COLOR)
          .backgroundColor(Constants.PRIMARY_TINT)
          .enabled(!this.isSendingEmailCode && this.emailCountdown <= 0)
          .onClick(() => {
            this.sendEmailCode();
          })
      }
      .width('100%')
    }
    .width('100%')
  }

  async saveProfile(): Promise<void> {
    if (!this.realName.trim() || !this.email.trim()) {
      this.message = '姓名和邮箱不能为空';
      return;
    }
    if (this.isEmailChanged() && !this.emailCode.trim()) {
      this.message = '请输入邮箱验证码';
      return;
    }
    this.saving = true;
    try {
      const payload: UpdateProfileRequest = {
        realName: this.realName.trim(),
        email: this.email.trim()
      };
      if (this.isEmailChanged()) {
        payload.emailCode = this.emailCode.trim();
      }
      const updatedUser = await AuthService.updateProfile(payload);
      this.user = updatedUser;
      this.emailCode = '';
      this.message = '资料保存成功';
    } catch (e) {
      this.message = (e as Error).message || '资料保存失败';
    } finally {
      this.saving = false;
    }
  }

  async changePassword(): Promise<void> {
    if (!this.oldPassword.trim() || !this.newPassword.trim() || !this.confirmPassword.trim()) {
      this.message = '请填写完整密码信息';
      return;
    }
    if (this.newPassword !== this.confirmPassword) {
      this.message = '两次输入的新密码不一致';
      return;
    }
    if (this.newPassword.length < 6) {
      this.message = '新密码长度不能少于6位';
      return;
    }
    try {
      await AuthService.changePassword(this.oldPassword, this.newPassword, this.confirmPassword);
      this.oldPassword = '';
      this.newPassword = '';
      this.confirmPassword = '';
      this.message = '密码修改成功';
    } catch (e) {
      this.message = (e as Error).message || '密码修改失败';
    }
  }

  async sendEmailCode(): Promise<void> {
    if (!this.email.trim()) {
      this.message = '请输入邮箱';
      return;
    }
    if (!this.isEmailChanged()) {
      this.message = '邮箱未修改';
      return;
    }
    this.isSendingEmailCode = true;
    try {
      await AuthService.sendVerificationCode(this.email.trim(), 'UPDATE_EMAIL');
      this.message = '验证码已发送';
      this.startEmailCountdown();
    } catch (e) {
      this.message = (e as Error).message || '验证码发送失败';
    } finally {
      this.isSendingEmailCode = false;
    }
  }

  private startEmailCountdown(): void {
    this.emailCountdown = 60;
    if (this.emailTimer) {
      clearInterval(this.emailTimer);
    }
    this.emailTimer = setInterval(() => {
      this.emailCountdown -= 1;
      if (this.emailCountdown <= 0) {
        clearInterval(this.emailTimer);
        this.emailTimer = 0;
      }
    }, 1000);
  }

  private isEmailChanged(): boolean {
    const currentEmail = this.user?.email || '';
    return this.email.trim().toLowerCase() !== currentEmail.trim().toLowerCase();
  }
}
