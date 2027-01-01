#!/usr/bin/env bash
# 在 Orca  Terminal（本项目 worktree）内执行，创建编排 Run + 8 个 Task + 依赖 DAG + 决策门。
# 必须在 Orca 终端中才有 ORCA_TERMINAL_HANDLE；否则脚本会给出明确提示并退出。
set -euo pipefail
ORCA="${ORCA:-orca}"
ROOT="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"

if ! command -v "$ORCA" >/dev/null 2>&1; then
  echo "找不到 orca 命令：在 Settings → General → Orca CLI 注册，或执行 ORCA=~/.local/bin/orca bash $0" >&2
  exit 1
fi
if [[ -z "${ORCA_TERMINAL_HANDLE:-}" ]]; then
  echo "请在 Orca 打开本项目后的终端中执行本脚本（需要 ORCA_TERMINAL_HANDLE）。" >&2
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

echo "==> 创建 Run"
RUN_ID="$("$ORCA" orchestration run-create \
  --objective "登录页面系统：用户故事 → PRD → 技术架构（Spring Boot/MySQL/Redis/React/Docker）→ 前后端与运维并行开发 → 联调测试 → GitHub 交付" \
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

T1="$(make_task T1-user-story "T1 用户故事（产品经理）" "")"
T2="$(make_task T2-prd "T2 PRD（产品经理）" "[\"$T1\"]")"
T3="$(make_task T3-architecture "T3 总体技术架构设计" "[\"$T2\"]")"
T4="$(make_task T4-backend "T4 后端开发（SpringBoot/MySQL/Redis）" "[\"$T3\"]")"
T5="$(make_task T5-frontend "T5 前端开发（React）" "[\"$T3\"]")"
T6="$(make_task T6-devops "T6 Docker 部署配置" "[\"$T3\"]")"
T7="$(make_task T7-qa "T7 联调与测试" "[\"$T4\",\"$T5\",\"$T6\"]")"
T8="$(make_task T8-delivery "T8 提交 GitHub 与交付" "[\"$T7\"]")"

echo "==> 创建决策门"
GATE1="$("$ORCA" orchestration gate-create --task "$T3" \
  --question "架构设计是否通过评审并允许并行派发 T4/T5/T6？" \
  --options '["通过","需修改"]' --json | extract_id gate_)"
GATE2="$("$ORCA" orchestration gate-create --task "$T7" \
  --question "测试报告门禁是否通过并允许推送 GitHub？" \
  --options '["允许推送","阻断修复"]' --json | extract_id gate_)"
echo "GATE_ARCH=$GATE1"
echo "GATE_QA=$GATE2"

cat > "$ROOT/orca/.run-env" <<EOF
ORCA_RUN_ID=$RUN_ID
ORCA_TASK_T1=$T1
ORCA_TASK_T2=$T2
ORCA_TASK_T3=$T3
ORCA_TASK_T4=$T4
ORCA_TASK_T5=$T5
ORCA_TASK_T6=$T6
ORCA_TASK_T7=$T7
ORCA_TASK_T8=$T8
ORCA_GATE_ARCH=$GATE1
ORCA_GATE_QA=$GATE2
EOF

echo "==> 初始化完成，ID 已写入 orca/.run-env"
echo "派发示例（按阶段顺序执行，完成后处理收件箱并解门禁）："
echo "  $ORCA orchestration worker-start --task $T1 --worktree new-child --name pm-user-story --agent claude --setup run --json"
echo "  $ORCA orchestration check --run $RUN_ID"
echo "  $ORCA orchestration gate-resolve --id $GATE1 --resolution 通过 --json"
