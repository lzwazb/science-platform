# 科普知识共创与创意传播平台

> 本科毕业设计 · 基于 Spring Boot + Vue 的科普知识共创与创意传播平台的设计与实现

当前进度：**0–10 阶段、开题对齐（H1–H4）、Sprint 1–4、Wave 1、全站视觉与定制配图、第一轮性能安全优化及第二轮「共创显性化与创意传播强化」均已完成**，18 个测试类 175 个自动化用例全部通过。见 [开发日志](docs/development-log.md) 与 [验收报告](docs/验收报告.md)。

## 项目结构

```
毕业设计/
├── science-platform-server/     # Spring Boot 3.5 + Java 21 后端
├── science-platform-web/        # Vue 3 + Vite 前端
├── database/                    # schema.sql 与 seed.sql
├── docs/                        # 环境记录、接口文档、数据库设计、需求分析、开发日志
├── maven-settings.xml           # 项目专用 Maven 配置（阿里云镜像 + 项目内本地仓库）
└── .gitignore                   # 忽略构建产物、依赖、本地配置与真实密码
```

## 开发前提

版本要求与已核验的本机环境见 [docs/environment.md](docs/environment.md)。

| 组件 | 本机版本 |
| --- | --- |
| JDK | 21.0.6（Oracle） |
| Maven | 3.9.9 |
| Node.js | v22.19.0 |
| npm | 11.6.4 |
| MySQL | 8.0.42 |

## 本地开发

### 1. 初始化数据库

```powershell
cd database
mysql -u root -p --default-character-set=utf8mb4 -e "source schema.sql"
mysql -u root -p --default-character-set=utf8mb4 -e "source seed.sql"
```

演示账号与数据说明见 [database/README.md](database/README.md)。所有演示账号密码均为 `123456`。

### 2. 配置数据库密码与 JWT 密钥

复制 `science-platform-server/src/main/resources/application-local-example.yml` 为 `application-local.yml`，填入本机数据库密码与 JWT 密钥。
该文件已被 `.gitignore` 忽略，**不要把真实密码或密钥提交到 Git**。

JWT 密钥至少 32 字节，可用下面的命令生成：

```powershell
$b = New-Object byte[] 48
[System.Security.Cryptography.RandomNumberGenerator]::Create().GetBytes($b)
[Convert]::ToBase64String($b)
```

也可以用环境变量覆盖：`DB_USERNAME`、`DB_PASSWORD`、`APP_JWT_SECRET`。

> 密钥未配置时后端会**拒绝启动**并给出明确提示，这是有意设计，避免弱密钥上线。

### 3. 启动后端

```powershell
cd science-platform-server
mvn -s ..\maven-settings.xml spring-boot:run
```

后端启动在 `http://localhost:8080`，健康检查：

```powershell
curl http://localhost:8080/api/v1/health
```

预期返回（含数据库状态与已发布文章数）：

```json
{
  "code": 200,
  "message": "success",
  "data": {
    "status": "UP",
    "db": { "status": "UP", "database": "science_platform", "publishedArticleCount": 8 }
  },
  "timestamp": "2026-10-30 13:21:12"
}
```

### 4. 启动前端

```powershell
cd science-platform-web
npm install
npm run dev
```

前端启动在 `http://localhost:5173`。开发期所有 `/api` 请求由 Vite 代理转发到 `http://localhost:8080`，前端代码中不硬编码后端地址。

首页会真实调用健康检查接口，展示后端连接状态、数据库连接状态与已发布文章数。

右上角可登录。登录页内置了五个演示账号的一键填充（密码均为 `123456`）：

| 账号 | 角色 | 能做什么 |
| --- | --- | --- |
| `user01` | 普通用户 | 浏览、提交知识贡献、评论点赞收藏 |
| `creator01` / `creator02` | 创作者 | 认证创作者标识（创作与投稿对所有登录用户开放） |
| `reviewer01` | 评审员 | 审核知识贡献与作品、评审活动投稿 |
| `admin01` | 管理员 | 管理分类、文章、作品、活动、反馈 |
| `superadmin` | 超级管理员 | 额外可管理账号与角色 |

登录后右上角显示昵称与角色，可进入「个人中心」修改昵称、头像、邮箱与简介。

## 主要页面

| 路径 | 说明 | 访问要求 |
| --- | --- | --- |
| `/` | 首页：平台信息、五项数据概览、最新 5 篇封面轮播、知识共建流程、知识共创贡献榜、最新文章/作品/活动 | 所有人 |
| `/knowledge` | 知识库：学科分类筛选、全文关键词搜索、最新发布/热门传播排序、分页 | 所有人 |
| `/knowledge/:id` | 文章详情：安全 Markdown 排版、共同修订者徽章、所属专题、阅读与分享计数、一键生成科普分享卡片、历史版本与按行 Diff、管理员一键版本回滚、同学科作品、内容反馈 | 所有人 |
| `/topics` | 专题列表，显示每个专题的文章数 | 所有人 |
| `/topics/:id` | 专题详情，按推荐顺序列出文章 | 所有人 |
| `/works` | 创意作品广场：作品形态与学科筛选、搜索、最新发布/热门传播排序、分页 | 所有人 |
| `/works/:id` | 作品详情：安全 Markdown 排版、同学科科普文章、创作者信息、内容反馈 | 所有人 |
| `/creator/works` | 创作者中心：我的作品（分页）、新建/编辑、本地图片上传、提交审核 | 登录用户 |
| `/workbench/reviews/contributions` | 知识贡献审核台（左列表 + 右详情双栏，原文与建议 Diff、采纳更新文章） | 评审员及以上 |
| `/workbench/reviews/works` | 作品审核台（左列表 + 右详情双栏，支持全部状态/待审筛选、通过/驳回/下架/重新上架） | 评审员及以上 |
| `/workbench/reviews/events` | 活动投稿评审台（左列表 + 右详情双栏，星级打分与评语） | 评审员及以上 |
| `/review/*` | 兼容旧路由，自动重定向至 `/workbench/reviews/*` | 评审员及以上 |
| `/contributions/mine` | 我的知识贡献：状态跟踪、审核意见、撤回 | 登录用户 |
| `/favorites` | 我的收藏：文章与作品混排，标记已下架内容 | 登录用户 |
| `/events` | 主题活动列表，显示时间状态与投稿数 | 所有人 |
| `/events/:id` | 活动详情：参与规则、投稿与撤回入口、参赛作品、优秀作品展示 | 所有人 |
| `/notifications` | 站内消息：审核结果、评论回复、活动通知、反馈处理结果 | 登录用户 |
| `/profile` | 个人中心：概况、我的作品/贡献/收藏/投稿/反馈、编辑资料、修改密码 | 登录用户 |
| `/login`、`/register` | 登录、注册 | 未登录 |
| `/admin/dashboard` | 后台仪表盘：核心指标卡片 + 学科分布/审核状态/近 14 日趋势 SVG 可视化图表 | 管理员及以上 |
| `/admin/articles` | 后台文章管理：新建、编辑、本地图片上传、发布、下架、删除 | 管理员及以上 |
| `/admin/categories` | 后台分类管理 | 管理员及以上 |
| `/admin/topics` | 后台专题管理与文章编排 | 管理员及以上 |
| `/admin/events` | 后台活动管理：发布、结束、确认优秀作品 | 管理员及以上 |
| `/admin/feedback` | 内容反馈处理（处理结果自动发送站内通知） | 管理员及以上 |
| `/admin/comments` | 评论管理：跨内容/按评论者检索、单条与批量隐藏/恢复显示/逻辑删除（自动通知作者） | 管理员及以上 |
| `/admin/works` | 作品管理：跨状态查看、下架违规内容与重新上架 | 管理员及以上 |
| `/admin/logs` | 操作审计日志：按模块、动作、关键词分页检索后台与审核关键操作 | 管理员及以上 |
| `/admin/users` | 用户与角色管理（SQL `EXISTS` 角色筛选、角色分配、启停用、重置密码） | 超级管理员 |
| `/admin/settings` | 系统设置：平台信息与系统公告 | 超级管理员 |

### 5. 构建与测试

```powershell
# 后端打包
cd science-platform-server
mvn -s ..\maven-settings.xml clean package

# 后端测试（需要数据库已初始化）
mvn -s ..\maven-settings.xml test

# 前端构建
cd science-platform-web
npm run build
```

> 后端测试使用真实 MySQL 连接（`@SpringBootTest`），运行前请确认 `science_platform` 库已按 schema.sql + seed.sql 初始化。

## 阶段进度

| 阶段 | 内容 | 状态 |
| --- | --- | --- |
| 0 | 环境核验 | ✅ 已完成 |
| 1 | 项目骨架与前后端连通 | ✅ 已完成 |
| 2 | 数据库与基础规范 | ✅ 已完成 |
| 3 | 登录和角色权限 | ✅ 已完成 |
| 4 | 科普知识库 | ✅ 已完成 |
| 5 | 作品管理 | ✅ 已完成 |
| 6 | 知识共建核心（贡献/审核/版本） | ✅ 已完成 |
| 7 | 社区互动 | ✅ 已完成 |
| 8 | 主题活动 | ✅ 已完成 |
| 9 | 个人中心与消息 | ✅ 已完成 |
| 10 | 测试与收尾 | ✅ 已完成 |
| R2 | 第二轮优化（系统设置 / 作品管理 / 并发与通知） | ✅ 已完成 |
| H1–H4 / S1–S4 / W1 | 开题对齐、Sprint 1–4 深度重构与 Wave 1 安全/功能补全 | ✅ 已完成 |

## 验收结论

对照开发档案 12.1「功能验收清单」的 **20 条全部通过**，并已完成开题对齐（H1–H4）、Sprint 1–4 与 Wave 1 增量验收，详见 [验收报告](docs/验收报告.md)。

自动化测试共 **18 个测试类、170 个用例**，覆盖档案 12.2 的 T01–T12 及全部新增场景：

```
Tests run: 170, Failures: 0, Errors: 0
BUILD SUCCESS
```

| 测试类 | 用例数 | 覆盖内容 |
| --- | --- | --- |
| `AuthAndSecurityTest` | 11 | T01 登录、T02 错误密码、连续 5 次失败 429 限流、T03 越权、令牌伪造、防枚举 |
| `ArticlePaginationTest` | 5 | 数据库连通、分页生效、逻辑删除过滤 |
| `KnowledgeApiTest` | 14 | T04 搜索分页（含正文搜索）、草稿不可见、后台权限 |
| `WorkApiTest` | 24 | T05 作品归属、审核状态流转、`status=ALL`、已下架重新上架、活动引用保护、学科关联 |
| `ContributionApiTest` | 15 | T06 提交校验、T07 驳回、T08 通过并生成版本、管理员历史版本一键回滚与审计日志 |
| `ContributionTransactionTest` | 2 | **T09 事务回滚**（mock 写快照失败验证整体回滚） |
| `ContributionConcurrencyTest` | 2 | 并发审核不产生重复版本（行锁 + 唯一索引） |
| `InteractionApiTest` | 14 | **T10 重复点赞**、评论权限、反馈目标存在性校验与处理通知 |
| `AdminCommentApiTest` | 6 | 后台评论按内容/评论者检索、单条与批量隐藏/恢复/删除全生命周期、作者通知、评审员越权拦截 |
| `CommentReplyNotificationTest` | 4 | 评论与回复站内通知、不给自己发通知、通知跳转路径 |
| `EventApiTest` | 28 | **T11 活动时间校验**、评审 upsert、未评审不得获奖、获奖/活动通知 |
| `EventStatusConsistencyTest` | 3 | 四个入口时间状态一致 |
| `NotificationApiTest` | 14 | **T12 消息隔离**、防锁死规则、禁用后令牌失效、SQL 角色筛选 |
| `SystemSettingsApiTest` | 12 | 系统设置权限边界、公告全生命周期 |
| `ViewCountTest` | 3 | 文章阅读量计数与并发一致性 |
| `FileUploadApiTest` | 4 | 本地图片上传魔数/大小/类型校验、未登录拦截、静态资源访问 |
| `AdminAnalyticsAndLogApiTest` | 3 | 后台仪表盘可视化聚合统计、操作审计日志筛选分页与权限控制 |
| `Wave1SecurityAndFlowApiTest` | 6 | 修改密码、超管重置密码、`@SafeImageUrl` 校验、作品审核并发 CAS 409、活动投稿撤回、反馈拒绝 `WRONG_CONTENT` |

## 本轮新增特性摘要（H1–H4 · Sprint 1–4 · Wave 1 · 视觉与治理升级）

| 批次 | 核心交付 |
| --- | --- |
| 开题对齐（H1–H4） | 内容反馈弹窗接入文章/作品/评论三端；补齐作品审核、反馈处理、活动发布/获奖全场景站内通知；角色策略对齐「低门槛全民共创 + 严审核把关」；作品与知识通过所属学科双向关联与联动推荐 |
| Sprint 1–4 深度重构 | 历史版本正文查看与按行 Diff；安全本地图片上传（魔数校验 + UUID 白名单）与无 `v-html` 的安全 Markdown 图文排版；后台仪表盘原生 SVG 可视化图表（学科分布/审核状态/近 14 日趋势）；操作审计日志页（`/admin/logs`）；三大审核台重构为左列表 + 右详情双栏无弹窗（`.rw-body`），`/workbench` 纳入 `DefaultLayout` 统一顶栏 |
| Wave 1 安全与质量补全 | 个人修改密码与超管重置密码；头像/封面 `@SafeImageUrl` 协议与路径穿越校验；作品审核条件更新并发 CAS（冲突返回 409）；活动待评审投稿支持本人撤回（`WITHDRAWN`）；用户管理角色筛选改为 SQL `EXISTS` 真实分页；消除 3 处列表 N+1 查询；前端全局破图兜底 |
| 视觉重做与运营治理补全 | 全站升级为「暖纸墨韵 · 高密度科学门户」视觉系统（全宽自适应顶栏、0 `v-html`）；新增银河悬停登录页与首页最新 5 篇封面轮播；8 文章 + 3 专题 + 4 作品 + 2 活动全量换装 16:9 定制配图并清空旧 SVG；补齐已下架作品重新上架、评论管理隐藏/恢复显示，并移除内容反馈 `WRONG_CONTENT` |
| 性能与安全闭环优化 | 18 张配图压缩 **12.57 MB → 2.58 MB（-79.5%）**；Element Plus 改为按需引入（JS -40.1%、CSS -44.0%、构建 0 警告）；新增文章历史版本一键回滚（追加快照 + 行锁 + 审计日志）；评论管理新增作者筛选、批量隐藏/删除与作者通知；登录新增 15 分钟 5 次失败滑动窗口 429 限流 |

## 第二轮优化

在已完成的七大模块基础上做增量优化，未重构、未删除任何现有功能：

| 项 | 内容 |
| --- | --- |
| 系统基础设置 | 平台名称/简介/横幅维护 + 系统公告发布下架，仅超级管理员 |
| 后台作品管理 | 跨状态查看全部作品、下架违规内容并通知作者 |
| 贡献并发校验 | 文章行锁 + 唯一索引兜底，避免基于旧版本重复更新 |
| 活动时间状态 | 核验四个入口一致，补一致性测试 |
| 评论回复通知 | 回复时通知被回复者，自己回复自己不通知 |

新增 2 张表（`sys_config`、`sys_announcement`），未修改任何现有表；
新增 2 个页面（`/admin/settings`、`/admin/works`）与 11 个接口，
全部接入真实后端。

## 交付物清单

| 类别 | 内容 |
| --- | --- |
| 源码 | 后端 130+ Java 文件、前端 40+ Vue/JS 文件 |
| 数据库 | `database/schema.sql`（21 张表）、`database/seed.sql`（演示数据） |
| 测试 | 18 个测试类、170 个用例 |
| 文档 | 环境记录、接口约定、数据库设计、数据字典、需求分析、认证设计、验收报告、答辩演示脚本、截图清单、开发日志 |

## 安全提示

- 不要提交本地数据库密码、令牌密钥或真实用户数据。`application.yml` 中的敏感项请用环境变量注入；本地覆盖配置命名为 `application-local.yml`，已被 `.gitignore` 忽略。
- 默认演示账号仅用于本地开发；首次使用后应修改密码。
- 科普示例文章必须经过人工核对并注明来源，不得把虚构来源当作可信引用。

## 已知限制

论文「不足与展望」可用的素材：

| 类别 | 限制 |
| --- | --- |
| 检索 | `LIKE '%关键词%'` 无法命中前缀索引，未引入全文检索引擎（如 Elasticsearch） |
| 令牌 | 无刷新令牌机制，未引入 Redis 分布式令牌黑名单与集群限流（当前登录限流为单机内存滑动窗口） |
| 活动 | 到期后管理状态不自动变 CLOSED（只体现在实时计算的 `timeStatus`） |
| 前端 | 静态配图以压缩后 JPG 直出（已压缩 79.5%），后续可扩展 WebP/CDN 自适应 |

## 文档索引

| 文档 | 用途 |
| --- | --- |
| [环境核验记录](docs/environment.md) | 本机版本、端口、依赖源可达性与处理方式 |
| [接口约定](docs/api-contract.md) | 全部 121 个 REST 接口与静态上传资源的请求/响应、错误结构、业务规则实测 |
| [数据库设计](docs/数据库设计/README.md) | ER 图、关键关系、设计决策取舍（论文材料） |
| [数据字典](docs/数据库设计/数据字典.md) | 21 张表逐字段说明（论文材料） |
| [需求分析](docs/thesis/需求分析.md) | 背景、可行性、角色权限、功能需求、用例（论文材料） |
| [认证与权限设计](docs/认证与权限设计.md) | JWT 方案选型、认证流程、授权规则、安全措施（论文材料） |
| [验收报告](docs/验收报告.md) | 对照 12.1 清单逐条核对，含实测证据 |
| [答辩演示脚本](docs/答辩演示脚本.md) | 七幕演示流程 + 常见追问的回答要点 |
| [截图清单](docs/screenshots/README.md) | 需要采集的 28 张图与每张应体现的内容 |
| [开发日志](docs/development-log.md) | 逐阶段的实现记录、验证结果、踩坑与处理 |
