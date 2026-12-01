# STATUS.md —— 工程进度 / 任务拆解 / 已知问题

> 配套 `CLAUDE.md`：CLAUDE.md 是**稳定事实主文档**（课程要求、场景设计、环境约定、协作约束），
> 本文件只记录**动态进度**，不重复设计细节。
> 最后更新：2026-12-01

## 一、当前状态

- **后端代码已完成**：3 个场景的接口、Mapper、Lua 脚本、拦截器、全局异常处理全部落地。
- **编译 / 打包 / 启动自检已通过**：
  - `mvn -DskipTests compile` → `BUILD SUCCESS`
  - `mvn -DskipTests package` → `BUILD SUCCESS`
  - `java -jar target/nosql-0.0.1-SNAPSHOT.jar --server.port=18081` → `Started NosqlApplication`
  - Jackson 3 对 `LocalDateTime` / `BigDecimal` 的序列化与反序列化已验证通过。
- **基础设施未启动**：Docker Desktop 未运行，`redis-course` 容器未建，`db-nosql` 库未建，
  因此**端到端接口联调尚未进行**。
- **前端未开始**：按本人要求「先写后端，前端先放着」。
- **部署方式**：仍待本人拍板（方案 A / 方案 B）。
- **协作模式**：2026-12-01 起本人授权助手直接落地代码文件。

## 二、阶段进度（对应 CLAUDE.md 第九节）

| 阶段 | 内容 | 状态 | 备注 |
|---|---|---|---|
| P0 | Redis 容器（AOF）+ `db-nosql` 建表 + 项目骨架跑通 | **部分完成** | 骨架、pom、schema.sql 已完成并可启动；容器与建库未做 |
| P1 | 场景 1：登录 / 拦截器 / 退出 | **后端完成** | 前端登录页待做 |
| P2 | 场景 3：缓存读写与命中率 | **后端完成** | 命中率接口、缓存失效、空值缓存已实现 |
| P3 | 场景 2：ZSET 分布式锁 + 并发对比脚本 | **后端完成** | 锁、开关、重置库存、`tools/seckill_test.py` 已写；脚本未实跑 |
| P4 | 前端两页 + 联调 | 未开始 | |
| P5 | 双实例演示、Linux/Docker 证据、演示脚本 | 未开始 | |
| P6 | 报告 + PPT | 未开始 | |

## 三、三个场景实现状态

| # | 场景 | 状态 | 核心文件 |
|---|---|---|---|
| 1 | Token 分布式存储 + 退出即时失效 | 后端完成 | `AuthService`、`AuthInterceptor`、`AuthController` |
| 2 | ZSET 分布式锁（秒杀扣库存） | 后端完成 | `StockLockService`、`StockService`、`lua/zset_lock_*.lua` |
| 3 | Cache-Aside 一致性（允许读脏） | 后端完成 | `CacheService`、`ProductService`、`ProductController` |

## 四、已实现接口清单

### 场景 1：登录 / 退出

| 方法 | 路径 | 说明 |
|---|---|---|
| POST | `/auth/login` | 手机号 + 密码登录，写 Redis token（白名单） |
| POST | `/auth/logout` | DEL token，立即失效 |
| GET | `/auth/me` | 返回当前登录 userId / phone |

### 场景 2：秒杀 / 锁

| 方法 | 路径 | 说明 |
|---|---|---|
| POST | `/seckill/{productId}?qty=1` | 秒杀扣库存，返回 mode=locked/unlocked |
| GET | `/admin/lock-switch` | 查看锁开关 |
| POST | `/admin/lock-switch?enabled=false` | 切换有锁 / 无锁对照 |
| POST | `/admin/reset-stock/{productId}?stock=100` | 演示前重置库存并删缓存 |

### 场景 3：商品 CRUD / 缓存

| 方法 | 路径 | 说明 |
|---|---|---|
| GET | `/products?page=1&size=10` | 商品分页（直接读库） |
| GET | `/products/{id}` | 详情，响应 `source=mysql/redis` |
| POST | `/products` | 新增商品 + 初始化库存 |
| PUT | `/products/{id}` | 修改商品 / 库存，成功后删缓存 |
| DELETE | `/products/{id}` | 删除商品（库存级联删除） |
| GET | `/cache/stats` | 命中数 / 未命中数 / 命中率 |
| POST | `/cache/stats/reset` | 清零命中率统计 |
| DELETE | `/cache/product/{id}` | 手动删商品缓存 |

> 除 `/auth/login`、静态资源外，所有接口都要带 `Authorization: Bearer {token}`。
> 未登录返回 HTTP 200 + 业务码 401（与作业 1 的约定一致）。
>
> **白名单可配置**：`application.yml` 的 `auth.whitelist` 列出免 token 路径，
> 由 `AuthProperties` 绑定、`WebConfig` 注册到拦截器；新增免登录接口不用改代码。
> 默认放行：`/auth/login`、`/error`、`/`、`/*.html`、`/app.css`、`/css/**`、`/js/**`、`/images/**`、`/favicon.ico`。

## 五、演示辅助脚本

- `tools/seckill_test.py`：登录 → 有锁跑 150 并发 → 无锁跑 150 并发 → 打印成功数、最终库存、超卖数对比表。
  - 用法：`python tools/seckill_test.py`（默认库存 100 / 150 并发）
  - 只用标准库（本机 `requests` 与 Python 3.7 的 cryptography 不兼容，已避开）。

## 六、待确认事项

1. **部署方式**（唯一阻塞项）：
   - 方案 A：`docker-compose.yml` 编排 MySQL + Redis（端口如 3308），交付规范，但需另起 MySQL 容器。
   - 方案 B：复用现有 `mysql-course` 容器 + 新建 `redis-course` 容器，环境现成、省资源。

## 七、已知问题

| 问题 | 现状 | 处理 |
|---|---|---|
| Docker Desktop 未启动 | `docker ps` 报 npipe 连接失败 | 本人手动启动 Docker Desktop 后继续 |
| 端到端未联调 | MySQL `db-nosql`、Redis 容器都还没建 | P0 完成后跑登录 / 缓存 / 秒杀冒烟 |
| 本机 `requests` 不可用 | Python 3.7 + 旧 cryptography 报错 | 测试脚本统一改用 `urllib` |
| 无锁对照不会扣成负数 | `inventory` 有 `CHECK (stock_qty >= 0)`，数据库会直接拦截 | 演示口径改为「丢失更新 / 超卖件数」，异常由 Service 转 409 |

## 八、下一步动作

1. 拍板部署方式（A / B）。
2. 启动 Docker Desktop；按方案建 Redis 容器（`redis:7-alpine`，`--appendonly yes`）。
3. 本人执行 `schema.sql` 建 `db-nosql`（演示账号 13800000000 / 123456）。
4. 启动应用（8081），用 curl / 浏览器跑：
   - 登录 → 带 token 查商品 → 看 `source` 从 mysql 变 redis；
   - 改价 → 首次 GET 立即回源；
   - 秒杀有锁 / 无锁对比；
   - 退出后原 token 立即 401。
5. 做前端两页（登录页 + 商品/秒杀页）。
6. 双实例 token 共享演示、报告与 PPT。
