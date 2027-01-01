/**
 * 回跳目标安全校验（见 docs/architecture.md 5.4）：
 * 仅允许以 "/" 开头且不以 "//" 开头的同源相对路径，否则回 "/"。
 */
export function safeRedirect(target: string | null | undefined): string {
  if (typeof target === 'string' && target.startsWith('/') && !target.startsWith('//')) {
    return target
  }
  return '/'
}
