import { ElMessageBox } from 'element-plus'

type ConfirmAction = () => void | Promise<void>

interface ConfirmOptions {
  title?: string
  confirmButtonText?: string
  danger?: boolean
}

async function runConfirm(message: string, action: ConfirmAction, options: ConfirmOptions = {}) {
  const danger = options.danger ?? true
  try {
    await ElMessageBox.confirm(message, options.title ?? (danger ? '删除确认' : '操作确认'), {
      confirmButtonText: options.confirmButtonText ?? (danger ? '确认删除' : '确认'),
      cancelButtonText: '取消',
      type: danger ? 'warning' : 'info',
      customClass: `smart-confirm-dialog ${danger ? 'is-danger' : 'is-primary'}`,
      confirmButtonClass: danger ? 'smart-confirm-danger' : 'smart-confirm-primary',
      cancelButtonClass: 'smart-confirm-cancel',
      closeOnClickModal: false,
      closeOnPressEscape: true,
      distinguishCancelAndClose: true,
      autofocus: false,
      draggable: false,
    })
    await action()
    return true
  } catch {
    return false
  }
}

export function confirmDanger(message: string, action: ConfirmAction, title = '删除确认') {
  return runConfirm(message, action, { title, danger: true })
}

export function confirmPrimary(
  message: string,
  action: ConfirmAction,
  confirmButtonText = '确认',
  title = '操作确认',
) {
  return runConfirm(message, action, {
    title,
    confirmButtonText,
    danger: false,
  })
}
