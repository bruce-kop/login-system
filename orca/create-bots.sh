#!/usr/bin/env bash
# 在 Orca 某个 Bot 的聊天终端中执行，逐条弹出 6 张角色 Bot 创建卡片。
# 卡片出现后在 Orca UI 中点击 Create bot；随后把 orca/roles/*.md 全文发给对应 Bot。
# 仅打印命令：bash orca/create-bots.sh --dry-run
set -euo pipefail
ORCA="${ORCA:-orca}"

if ! command -v "$ORCA" >/dev/null 2>&1; then
  echo "找不到 orca 命令：先在 Settings → General → Orca CLI 注册，或执行 ORCA=~/.local/bin/orca bash $0" >&2
  exit 1
fi

ROOT="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"

if [[ "${1:-}" == "--dry-run" ]]; then
  cat "$ROOT/orca/bot-create-commands.txt" | grep '^orca bot create'
  exit 0
fi

failed=0
while IFS= read -r line; do
  [[ -z "$line" || "$line" == \#* ]] && continue
  echo ">>> $line"
  if ! eval "$line"; then
    echo "失败：该命令需在 Orca 的某个 Bot 聊天终端内运行。" >&2
    echo "请打开任一 Bot 聊天，把 orca/bot-create-commands.txt 中的命令逐条粘贴执行。" >&2
    failed=1
    break
  fi
done < "$ROOT/orca/bot-create-commands.txt"

echo "角色提示词位于 $ROOT/orca/roles/，创建完成后请分别发给对应 Bot（或写入其 SOUL.md）。"
exit "$failed"
