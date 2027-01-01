/**
 * 新密码策略（见 docs/architecture.md 4.1）：
 * 8–64 字符，至少含一个字母与一个数字。
 * 返回 null 表示通过，否则返回错误提示。
 */
export function validatePassword(password: string): string | null {
  if (!password) return '请输入新密码'
  if (password.length < 8 || password.length > 64) return '密码长度需为 8–64 位'
  if (!/[A-Za-z]/.test(password)) return '密码需包含至少一个字母'
  if (!/\d/.test(password)) return '密码需包含至少一个数字'
  return null
}
