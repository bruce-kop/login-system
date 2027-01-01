#!/usr/bin/env bash
# 在 Orca Terminal（register 分支 worktree）内执行，创建用户注册增量编排 Run + 7 Task + 依赖 DAG + 决策门。
# 必须在 Orca 终端中才有 ORCA_TERMINAL_HANDLE；否则脚本会给出明确提示并退出。
set -euo pipefail
ORCA="${ORCA:-orca}"
ROOT="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"

if ! command -v "$ORCA" >/dev/null 2>&1; then
  echo "找不到 orca 命令：在 Settings → General → Orca CLI 注册，或执行 ORCA=~/.local/bin/orca bash $0" >&2
  exit 1
fi
if [[ -z "${ORCA_TERMINAL_HANDLE:-}" ]]; then
  echo "请在 Orca 打开本项目（register 分支）后的终端中执行本脚本（需要 ORCA_TERMINAL_HANDLE）。" >&2
  exit 1
fi

extract_id() {
  local prefix="${1:-}"
  python3 -c '
import json,sys
obj=json.loads(sys.stdin.read())
if not obj.get("ok"):
    sys.stderr.write("Orca 命令失败: "+json.dumps(obj,ensure_ascii=False)+"\n"); sys.exit(1)
def find(o,prefix):
    if isinstance(o,dict):
        for k,v in o.items():
            if isinstance(v,str) and (not prefix or v.startswith(prefix)): return v
            r=find(v,prefix)
            if r: return r
    elif isinstance(o,list):
        for v in o:
            r=find(v,prefix)
            if r: return r
    return None
rid=find(obj,sys.argv[1]) or find(obj,"run_") or find(obj,"task_") or find(obj,"gate_")
if not rid:
    sys.stderr.write("未能从返回值解析 ID: "+json.dumps(obj,ensure_ascii=False)+"\n"); sys.exit(1)
print(rid)
' "$prefix"
}

echo "==> 创建增量 Run"
RUN_ID="$("$ORCA" orchestration run-create \
  --objective "用户注册功能增量（register 分支）：用户故事 → PRD 补充 → 架构增量与 API 契约 → 前后端并行开发 → 联调回归测试 → PR 合并 main" \
  --json | extract_id)"
echo "RUN_ID=$RUN_ID"

make_task() {
  local key="$1" title="$2" deps="$3"
  local args=(orchestration task-create --run "$RUN_ID" --task-title "$title" --display-name "$title" --spec-file "$ROOT/orca/tasks/$key.md" --json)
  if [[ -n "$deps" ]]; then args+=(--deps "$deps"); fi
  local tid
  tid="$("$ORCA" "${args[@]}" | extract_id)"
  echo "$key=$tid" >&2
  echo "$tid"
}

R1="$(make_task R1-register-story    "R1 注册功能用户故事（产品经理）"        "")"
R2="$(make_task R2-prd-addendum      "R2 注册 PRD 补充与验收标准"            "[\"$R1\"]")"
R3="$(make_task R3-arch-addendum     "R3 架构增量与 API 契约"                "[\"$R2\"]")"
R4="$(make_task R4-backend-register  "R4 后端注册接口（codex）"               "[\"$R3\"]")"
R5="$(make_task R5-frontend-register "R5 前端注册页（claude）"                "[\"$R3\"]")"
R6="$(make_task R6-qa-regression    "R6 联调与回归测试"                     "[\"$R4\",\"$R5\"]")"
R7="$(make_task R7-pr                "R7 推分支并开 PR"                      "[\"$R6\"]")"

echo "==> 创建决策门"
GATE1="$("$ORCA" orchestration gate-create --task "$R3" \
  --question "注册功能架构增量是否通过评审并允许并行派发 R4/R5？" \
  --options '["通过","需修改"]' --json | extract_id gate_)"
GATE2="$("$ORCA" orchestration gate-create --task "$R6" \
  --question "回归测试门禁是否通过并允许开 PR 合并 main？" \
  --options '["允许合并","阻断修复"]' --json | extract_id gate_)"
echo "GATE_ARCH=$GATE1"
echo "GATE_QA=$GATE2"

cat > "$ROOT/orca/.run-env.register" <<EOF
ORCA_RUN_ID=$RUN_ID
ORCA_TASK_R1=$R1
ORCA_TASK_R2=$R2
ORCA_TASK_R3=$R3
ORCA_TASK_R4=$R4
ORCA_TASK_R5=$R5
ORCA_TASK_R6=$R6
ORCA_TASK_R7=$R7
ORCA_GATE_ARCH=$GATE1
ORCA_GATE_QA=$GATE2
EOF

echo "==> 初始化完成，ID 已写入 orca/.run-env.register（首版 orca/.run-env 不受影响）"
echo "派发示例（按阶段顺序执行，完成后处理收件箱并解门禁）："
echo "  $ORCA orchestration worker-start --task $R1 --worktree new-child --base-branch register --name register-story --agent claude --setup run --json"
echo "  $ORCA orchestration check --run $RUN_ID"
echo "  $ORCA orchestration gate-resolve --id $GATE1 --resolution 通过 --json"
