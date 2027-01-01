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

/**
 * 用户名规则（见 docs/architecture.md 4.1 / docs/register/architecture-addendum.md §4.1）：
 * 3–32 字符，[A-Za-z0-9_.-]，区分大小写，前后端按原样传递。
 * 返回 null 表示通过，否则返回错误提示。
 */
export function validateUsername(username: string): string | null {
  const value = username.trim()
  if (!value) return '请输入用户名'
  if (value.length < 3 || value.length > 32) return '用户名长度需为 3–32 个字符'
  if (!/^[A-Za-z0-9_.-]+$/.test(value)) return '用户名只能包含字母、数字、下划线、点和连字符'
  return null
}

/**
 * 确认密码一致性校验：为空或与密码不一致时返回错误提示。
 * 服务端同样校验 confirmPassword.equals(password)（见 register 增量 §4.1）。
 */
export function validateConfirmPassword(password: string, confirmPassword: string): string | null {
  if (!confirmPassword) return '请再次输入密码'
  if (password !== confirmPassword) return '两次输入的密码不一致'
  return null
}
