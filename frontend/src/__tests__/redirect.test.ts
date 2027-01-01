import { describe, expect, it } from 'vitest'
import { safeRedirect } from '../utils/redirect'

describe('safeRedirect', () => {
  it('允许同源相对路径', () => {
    expect(safeRedirect('/home')).toBe('/home')
    expect(safeRedirect('/profile?tab=1')).toBe('/profile?tab=1')
  })

  it('拒绝协议相对与绝对地址', () => {
    expect(safeRedirect('//evil.com')).toBe('/')
    expect(safeRedirect('https://evil.com')).toBe('/')
    expect(safeRedirect('javascript:alert(1)')).toBe('/')
  })

  it('空值回退到 /', () => {
    expect(safeRedirect('')).toBe('/')
    expect(safeRedirect(null)).toBe('/')
    expect(safeRedirect(undefined)).toBe('/')
  })
})
