import { beforeEach, describe, expect, it, vi } from 'vitest'
import { ElMessageBox } from 'element-plus'
import { confirmDanger, confirmPrimary } from '../src/utils/confirm'

vi.mock('element-plus', () => ({
  ElMessageBox: {
    confirm: vi.fn(),
  },
}))

describe('confirm utilities', () => {
  beforeEach(() => {
    vi.clearAllMocks()
  })

  it('runs the action after danger confirmation', async () => {
    const action = vi.fn().mockResolvedValue(undefined)
    vi.mocked(ElMessageBox.confirm).mockResolvedValueOnce('confirm')

    await expect(confirmDanger('Delete it?', action, 'Delete')).resolves.toBe(true)

    expect(ElMessageBox.confirm).toHaveBeenCalledWith('Delete it?', 'Delete', expect.objectContaining({
      type: 'warning',
      customClass: expect.stringContaining('is-danger'),
      confirmButtonClass: 'smart-confirm-danger',
    }))
    expect(action).toHaveBeenCalledOnce()
  })

  it('uses primary confirmation options and supports sync actions', async () => {
    const action = vi.fn()
    vi.mocked(ElMessageBox.confirm).mockResolvedValueOnce('confirm')

    await expect(confirmPrimary('Archive it?', action, 'Archive', 'Archive')).resolves.toBe(true)

    expect(ElMessageBox.confirm).toHaveBeenCalledWith('Archive it?', 'Archive', expect.objectContaining({
      confirmButtonText: 'Archive',
      type: 'info',
      customClass: expect.stringContaining('is-primary'),
      confirmButtonClass: 'smart-confirm-primary',
    }))
    expect(action).toHaveBeenCalledOnce()
  })

  it('uses default labels when no optional text is provided', async () => {
    vi.mocked(ElMessageBox.confirm).mockResolvedValue('confirm')

    await expect(confirmDanger('Delete it?', vi.fn())).resolves.toBe(true)
    expect(ElMessageBox.confirm).toHaveBeenLastCalledWith(
      'Delete it?',
      expect.any(String),
      expect.objectContaining({
        confirmButtonText: expect.any(String),
        type: 'warning',
      }),
    )

    await expect(confirmPrimary('Archive it?', vi.fn())).resolves.toBe(true)
    expect(ElMessageBox.confirm).toHaveBeenLastCalledWith(
      'Archive it?',
      expect.any(String),
      expect.objectContaining({
        confirmButtonText: expect.any(String),
        type: 'info',
      }),
    )
  })

  it('returns false and skips the action when the dialog is cancelled', async () => {
    const action = vi.fn()
    vi.mocked(ElMessageBox.confirm).mockRejectedValueOnce(new Error('cancelled'))

    await expect(confirmDanger('Delete it?', action)).resolves.toBe(false)

    expect(action).not.toHaveBeenCalled()
  })

  it('[boundary] falls back to danger defaults when nullable title is passed', async () => {
    const action = vi.fn()
    vi.mocked(ElMessageBox.confirm).mockResolvedValueOnce('confirm')

    await expect(confirmDanger('Delete it?', action, null as unknown as string)).resolves.toBe(true)

    expect(ElMessageBox.confirm).toHaveBeenCalledWith(
      'Delete it?',
      expect.any(String),
      expect.objectContaining({
        confirmButtonText: expect.any(String),
        type: 'warning',
        customClass: expect.stringContaining('is-danger'),
      }),
    )
  })

  it('[boundary] falls back to primary defaults when nullable title and button text are passed', async () => {
    const action = vi.fn()
    vi.mocked(ElMessageBox.confirm).mockResolvedValueOnce('confirm')

    await expect(confirmPrimary('Archive it?', action, null as unknown as string, null as unknown as string)).resolves.toBe(true)

    expect(ElMessageBox.confirm).toHaveBeenCalledWith(
      'Archive it?',
      expect.any(String),
      expect.objectContaining({
        confirmButtonText: expect.any(String),
        type: 'info',
        customClass: expect.stringContaining('is-primary'),
      }),
    )
  })
})
