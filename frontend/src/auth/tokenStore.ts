/**
 * accessToken 仅保存在内存中（模块变量），不落 localStorage/sessionStorage，
 * 符合 docs/architecture.md 第 3 节「accessToken 仅存前端内存」的要求。
 */
let accessToken: string | null = null

export function setAccessToken(token: string | null): void {
  accessToken = token
}

export function getAccessToken(): string | null {
  return accessToken
}

export function clearAccessToken(): void {
  accessToken = null
}
