import '@testing-library/jest-dom/vitest'
import { afterEach } from 'vitest'
import { cleanup } from '@testing-library/react'

// 未开启 vitest globals 时，Testing Library 不会自动注册 cleanup，
// 这里显式在每条用例后清理 DOM，避免用例间残留导致查询命中多个元素。
afterEach(() => {
  cleanup()
})
