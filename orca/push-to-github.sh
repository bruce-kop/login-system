#!/usr/bin/env bash
# 用法：bash orca/push-to-github.sh <github-owner>/<repo> [main]
# 前提：本机已登录 GitHub（git 凭据 / SSH key / gh CLI，或在 Orca 中完成 GitHub 登录）。
# 推送前请确认 docs/test-report.md 门禁结论为通过。
set -euo pipefail
ROOT="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
cd "$ROOT"

REPO="${1:-}"
BRANCH="${2:-main}"
if [[ -z "$REPO" ]]; then
  echo "用法: bash orca/push-to-github.sh <github-owner>/<repo> [branch]" >&2
  exit 1
fi
case "$REPO" in
  https://github.com/*) URL="$REPO.git" ;;
  git@github.com:*) URL="$REPO" ;;
  */*)
    # 当本机已配置 ssh.github.com:443 走 SSH 时，优先用 SSH 远端（HTTPS 在此网络下不稳定）
    if [[ -f "$HOME/.ssh/config" ]] && grep -q "HostName ssh.github.com" "$HOME/.ssh/config"; then
      URL="git@github.com:$REPO.git"
    else
      URL="https://github.com/$REPO.git"
    fi
    ;;
  *) echo "仓库格式应为 owner/repo 或 GitHub URL" >&2; exit 1 ;;
esac

if [[ -f docs/test-report.md ]] && ! grep -q '\[x\] 允许提交 GitHub' docs/test-report.md; then
  echo "警告：docs/test-report.md 未勾选「允许提交 GitHub」，如测试尚未通过请勿推送。" >&2
  read -r -p "仍要继续? [y/N] " ans
  [[ "$ans" == "y" || "$ans" == "Y" ]] || exit 1
fi

if GIT_TERMINAL_PROMPT=0 git ls-remote "$URL" >/dev/null 2>&1; then
  echo "==> 远端仓库可访问：$URL"
else
  echo "==> 无法访问 $URL（仓库不存在或本机 GitHub 凭据未生效）" >&2
  exit 1
fi

if git remote get-url origin >/dev/null 2>&1; then
  git remote set-url origin "$URL"
else
  git remote add origin "$URL"
fi

if [[ -n "$(git status --porcelain)" ]]; then
  echo "==> 工作区有未提交内容，先提交："
  git add -A
  git commit -m "chore: configure Orca multi-role workflow for login system"
fi

git branch -M "$BRANCH"
if ! GIT_TERMINAL_PROMPT=0 git push --dry-run -u origin "$BRANCH" >/dev/null 2>&1; then
  echo "==> shell 缺少 GitHub 推送凭据：请在 Orca 中使用 Commit & Push（走应用内 GitHub 登录），" >&2
  echo "    或在终端执行 gh auth login / 配置 SSH key / git credential-osxkeychain 后重试。" >&2
  exit 1
fi
echo "==> 推送 origin/$BRANCH"
git push -u origin "$BRANCH"
echo "完成：$URL"
