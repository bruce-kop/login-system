# 总体技术架构设计 — 登录页面系统

> 依据 `docs/prd.md` 撰写；技术栈锁定 Spring Boot + MySQL + Redis + React + Docker。

## 1. 架构总览与部署拓扑
## 2. 技术选型与版本
| 层 | 技术 | 说明 |
| --- | --- | --- |
| 后端 | Spring Boot 3.x / Java 17+ / Spring Security / JWT | |
| 数据存储 | MySQL 8 | 用户与审计数据 |
| 缓存 | Redis | 验证码、登录失败计数、令牌黑名单/会话 |
| 前端 | React 18 + TypeScript + Vite | |
| 部署 | Docker + Docker Compose + Nginx | |
## 3. 数据模型（DDL 草案）
## 4. API 契约（前后端共同遵守）
## 5. 认证与授权时序
## 6. 安全设计（限流、加密、CORS、密钥管理）
## 7. 任务拆分与文件作用域
| 任务 | 负责角色 | 目录/文件作用域 |
| --- | --- | --- |
| T4 后端 | 后端开发 | `backend/` |
| T5 前端 | 前端开发 | `frontend/` |
| T6 运维 | 运维工程师 | `Dockerfile*`, `docker-compose.yml`, `nginx/`, `.env.example` |
