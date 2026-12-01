# CLAUDE.md —— 课程作业 2：编程访问 NoSQL 数据库

> 本文件是**稳定事实主文档**：课程要求原文要点、项目定位、场景设计、环境约定、协作约束。
> 工程进度、任务拆解、已知问题放到同目录 `STATUS.md`（动工后建立）。
> 工作区：项目根目录（独立 Maven 项目，**不是** `DB/db` 的子目录）。
> 最近更新：2026-12-01（**分布式锁改为手搓 ZSET 排队锁**，不用 Redisson / SET NX PX；
> 后端代码已落地并通过编译、打包、启动自检，前端待做；部署方式仍待定；
> 一致性仍为「写后删 + TTL 兜底」，不做延迟双删，允许用户短暂读到脏数据）。

## 一、课程任务要求（PDF 原文要点）

来源：课程项目 PDF 第 8–17 页。

### 1. 课程作业 2 —— 编程访问 NOSQL 数据库（40 分）

- 要求能够**说明具体 NoSQL 数据库使用场景**，能够清晰表达 NoSQL 数据库应用需求。
- **任选 1 款 NoSQL 数据库**，部署好环境，然后用自己熟悉的语言编写一个**简单的客户端**去与之交互。
- **开发环境和前面要求一致**（B/S 架构；服务端在 Linux 环境部署；演示链路见下方「单机交付」）。
- 操作包括：**数据插入、修改、删除**等，以及**和该数据库相关的特色操作**。
- 代码行数不做要求，程序可以**运行**、完成**基本功能**、有 **NoSQL 数据库特色**即可。
- **不得使用开源代码，属于抄袭**（框架本身可用，脚手架/成品项目不可用）。
- NoSQL 部署方式二选一：1）与传统通用数据库**结合配合，加速其访问性能**；2）单独部署。

### 2. 可选 NoSQL 类型（三选一，键值对亦可）

- 图数据库（推荐 Neo4j）：CURD + 图特色操作（路径查询、关系遍历等）
- 文档数据库（推荐 MongoDB）：文档 CURD + 索引等特色操作
- **键值对数据库（Redis / Memcached）** ← 本项目选 **Redis**

PDF 对 Redis 的描述：开源、基于内存的键值对数据库，常被用作**缓存、消息代理和持久化存储**，
**丰富的数据结构**，**支持持久化**。

### 3. 提交与答辩

- 第 17 周：**每小组答辩**，提供源代码与文档（40 分）。
- 不跨班分组，**每组至少 3 人、不多于 5 人**；小组互评，等级考核：1A、1C、其他为 B。
- NOSQL 项目报告：**小组共同提交一份**（与作业 1 每人一份不同）。
- 答辩流程：准备 PPT → 演示代码 → 回答问题 → 小组自评。
- 评分导向：**应用场景契合度 > 功能数量**，能清晰说明"用 NoSQL 的好处"。

## 二、本项目定位与已定稿决策

**主题延续作业 1 的电商自营平台**，按 PDF 推荐的「与传统数据库结合配合，加速访问性能」方式，
做成 **MySQL + Redis 组合架构**：MySQL 存业务数据，Redis 承担会话、并发控制与热点缓存。

一句话答辩开场：

> MySQL 负责可靠存储业务数据，Redis 负责它不擅长的三件事——**会话状态（跨实例共享）**、
> **并发互斥（跨进程锁）**、**热点读加速（缓存）**。

**2026-11-29 已定稿决策**：

| 决策点 | 结论 |
|---|---|
| MySQL 表数 | **3 张**：`user`、`product`、`inventory`；**不加** `orders` 表，秒杀直接扣库存 |
| 一致性策略 | Cache-Aside 基础版：**先更新 MySQL，成功后 DEL 缓存 + TTL 兜底**；**不做延迟双删**、不做 Pub/Sub 广播；**允许用户短暂读到脏数据**（最终一致） |
| 部署方式 | **待定**（docker-compose 编排 vs 复用现有 `mysql-course` 容器 + 新建 Redis 容器），见第八节 |
| 小组协作 | 暂按**独立开发**推进，不拆分小组分工；答辩分工后议 |
| 代码交付方式 | 2026-12-01 本人改为「直接落地写整个项目」：助手可创建/修改代码文件 |
| 分布式锁实现 | 2026-12-01 本人指定**手搓 ZSET 排队锁**（member = lockId，score = 入队时间 + TTL），**不用 Redisson，也不再使用 SET NX PX** |

## 三、三个 Redis 应用场景（设计定稿）

| # | 场景 | Redis 角色 | 特色操作 |
|---|---|---|---|
| 1 | **登录认证 Token 分布式存储 + 退出登录即时失效** | 分布式会话中心 | TTL 过期、滑动续期、DEL 即时失效、多实例共享 |
| 2 | **分布式锁** | 并发控制 | ZSET 排队抢锁、Lua 原子加锁/释放、唯一 member 防误删 |
| 3 | **Redis 与 MySQL 增删改查一致性** | 热点缓存（Cache-Aside） | 缓存命中/回源、写后删缓存、TTL 兜底、空值缓存 |

### 场景 1：Token 分布式存储 + 退出即时失效

| 项 | 设计 |
|---|---|
| Key | `auth:token:{token}` → Hash `{userId, phone, loginAt}`，TTL 30 分钟（每次访问 `EXPIRE` 重置 = 滑动续期）；`auth:user:{userId}` → 当前 token，用于"顶号/在线列表" |
| 登录 | `POST /auth/login` → 查 MySQL `user` 表校验密码 → 生成 UUID token → 写 Redis → 返回 token |
| 校验 | `AuthInterceptor` 拦截所有非白名单接口，取 `Authorization: Bearer xxx` 查 Redis，查不到直接 401，**不碰 MySQL** |
| 退出 | `POST /auth/logout` → `DEL` 两个 Key → 同一 token 再访问立即 401（"让 token 无效"的演示点） |
| 分布式证明 | 8081 登录拿到 token，带它访问 **8082 实例**依然有效 → 会话不在本地 JVM，在 Redis 中共享 |
| 特色操作 | TTL、`EXPIRE`、Hash、`DEL`；现场 `redis-cli TTL` 看倒计时 |

### 场景 2：分布式锁（秒杀扣库存）

| 项 | 设计 |
|---|---|
| Key | `lock:stock:{productId}` 为 **ZSET**：member = 每次请求唯一的 lockId（UUID），score = 入队时间 + 锁 TTL（默认 30 秒） |
| 抢锁 | Lua 原子执行：`ZREMRANGEBYSCORE` 清过期成员 → `ZADD NX` 入队 → `ZRANGE key 0 0` 取第一名，**只有 rank 0 算拿到锁** |
| 释放 | Lua 只 `ZREM` 自己的 member；锁过期被别人拿到时自己早已不在队列，ZREM 返回 0，**不会误删别人的锁**（答辩必讲） |
| 业务 | 锁内顺序：查库存 → `UPDATE inventory SET stock_qty = stock_qty - ? WHERE product_id = ? AND stock_qty >= ?` → 删除该商品缓存 → 释放锁 |
| 失败策略 | 加锁失败短轮询重试（默认 1000 次 × 5ms，最长约 5 秒），仍失败返回 409「手慢了」 |
| 演示 | 预置库存 100，150 个并发请求各买 1：**有锁** → 恰好卖 100、库存归 0；**无锁开关** → 丢失更新/超卖。`tools/seckill_test.py`（线程池）跑出对比表 |
| 红线 | **不用 Redisson**，`StringRedisTemplate` + Lua 手写 |

### 场景 3：Redis 与 MySQL 一致性（Cache-Aside，允许读脏）

| 项 | 设计 |
|---|---|
| 缓存对象 | `cache:product:{id}` → 商品 + 库存联查结果的 JSON，TTL 10 分钟 ± 随机 60 秒（随机量用于防雪崩） |
| 读 | 先查 Redis，命中直接返回（响应标 `source=redis`）→ 未命中查 MySQL 双表并回填 → 返回 `source=mysql`；查不到缓存空值 60 秒（防穿透） |
| 写 | 商品增删改**先更新 MySQL，成功后 `DEL` 缓存**；新增不预写缓存，首次读时回填 |
| 一致性论证 | 先更库再删缓存有短暂窗口，**不做延迟双删**；残留旧值最多存活到 TTL 到期（10 分钟），即**最终一致**；明确接受「用户可能短暂读到旧数据」 |
| 为什么不做延迟双删 | 业务时效性要求低，延迟双删引入 sleep/二次删除的复杂度，收益不抵成本；TTL 已兜底 |
| 演示 | 连续两次 GET 看 `source` 从 mysql → redis；改价后首次 GET 立即回源；绕过后端直接改库 → 等 TTL 或手动 `DEL` 后回源 |
| 统计 | `INCR cache:hit` / `cache:miss`，`GET /cache/stats` 返回命中率，写进报告 |

## 四、技术栈与端口

| 项 | 定稿 |
|---|---|
| 后端 | Spring Boot **4.1.1** + MyBatis starter **4.1.0** + `spring-boot-starter-data-redis`（Lettuce）+ Lombok，Java 17 |
| 前端 | 原生 HTML/CSS/JS，2 个页面（登录页 + 商品/秒杀页），复用作业 1 的 `app.css` / `common.js` 风格 |
| MySQL | 容器 `mysql-course`（宿主 **3307**，账号 `root`，密码见本地 `application.yml`），**新库 `db-nosql`**；只做查询，建表只改 `schema.sql` 由本人执行 |
| Redis | 容器 `redis-course`（宿主 **6379**，被占用则 6380），`redis:7-alpine`，**开启 AOF**（`--appendonly yes`）便于演示持久化 |
| 应用端口 | **8081**（8082 起第二实例演示 token 共享） |

**版本规则不变**：MyBatis starter 主版本号必须与 Spring Boot 主版本号一致（4.1.0 ↔ 4.1.x）。
Redis starter 版本由 Spring Boot BOM 管理，不手写版本号。

**禁止**：Redisson 等开源锁框架（课程红线，按抄袭处理）。

## 五、表设计（3 张，定稿）

```sql
-- 库名: `db-nosql`（带横线，SQL 中必须加反引号）
`user`     (user_id PK, phone UNIQUE, password /*SHA-256 加盐*/, nickname, status, created_at)
product    (product_id PK, product_name, price DECIMAL(10,2), status, created_at)
inventory  (product_id PK/FK→product, stock_qty INT, CHECK stock_qty >= 0)
```

- `user` 表在作业 1 基础上**精简并补 `password`**（作业 1 无密码列），用于登录场景；
  密码用 `MessageDigest` 做 SHA-256 加盐，不引额外依赖。
- `inventory` 与 `product` 1-1，外键 `ON DELETE CASCADE`；场景 2 直接扣 `stock_qty`。
- 数据量：`product` / `inventory` 各约 2,000 条（本作业不要求 10 万条）。
- 初始化与造数：`schema.sql` + `tools/DataGenerator.java`（JDBC 灌数，固定种子）。

## 六、从作业 1（`DB/db`）迁移的清单

**迁移**：`Product` / `Inventory` 实体与 Mapper+XML（精简字段）、`FmtCheckUtil`、
`Result` / `BusinessException` / `GlobalExceptionHandler`、`app.css` / `common.js`、`index.html` 骨架。
**不迁移**：订单 / 支付 / 物流 / 促销 / 地址 / 类目 / 用户档案。

`user` 实体需加 `password` 字段，登录接口为新增代码，作业 1 没有。

## 七、目录结构约定

```
DB/nosql/
├── CLAUDE.md                 # 本文件
├── STATUS.md                 # 动工后建立：进度 / 拆解 / 已知问题
├── schema.sql                # 3 张表 DDL，交付物
├── docker-compose.yml        # 若选 compose 方案再建：redis + mysql
├── pom.xml                   # 本人维护
├── tools/                    # 造数、压测、演示脚本（非交付物）
└── src/main/
    ├── java/com/example/nosql/
    │   ├── NosqlApplication.java
    │   ├── config/           # RedisConfig（序列化）、WebConfig（拦截器注册）
    │   ├── interceptor/      # AuthInterceptor（token 校验）
    │   ├── controller/       # Auth / Product / Seckill / CacheAdmin
    │   ├── service/          # Auth / Product / Stock(锁) / Cache
    │   ├── mapper/           # User / Product / Inventory（@Mapper）
    │   ├── pojo/entity/      # 实体 + Result
    │   ├── common/           # BusinessException / GlobalExceptionHandler / Lua 工具
    │   └── util/             # Token、密码哈希
    └── resources/
        ├── application.yml
        ├── mapper/*.xml
        ├── lua/unlock.lua
        └── static/           # login.html、index.html、app.css、js/common.js
```

包名用 `com.example.nosql`，与作业 1 的 `com.example.demo` 区分，便于两份作业各自独立提交。

## 八、待确认事项（只剩部署方式）

**部署方式二选一，待本人拍板：**

- **方案 A：`docker-compose.yml` 编排 MySQL + Redis**。小组复现与 Linux 交付更规范，
  但本机需另起一个 MySQL 容器（端口如 3308），与作业 1 的 `mysql-course` 数据不共享。
- **方案 B：复用现有 `mysql-course` 容器 + 新建 `redis-course` 容器**。环境现成、省资源，
  开发快；但交付到别的机器时要额外说明两个容器的手工启动命令。

其余事项已定，无待确认项。

## 九、实施顺序（方案定稿后执行）

| 阶段 | 内容 | 预估 |
|---|---|---|
| P0 | Redis 容器（AOF）+ `db-nosql` 建表 + 项目骨架跑通 | 0.5–1 天 |
| P1 | 场景 1：登录 / 拦截器 / 退出 | 0.5–1 天 |
| P2 | 场景 3：缓存读写与命中率（锁要删缓存，先做） | 1 天 |
| P3 | 场景 2：分布式锁 + 并发对比脚本 | 1 天 |
| P4 | 前端两页 + 联调 | 0.5–1 天 |
| P5 | 双实例演示、Linux/Docker 证据、答辩演示脚本 | 0.5 天 |
| P6 | 报告 + PPT | 2–3 天 |

## 十、协作硬约束（沿用 `DB/db/CLAUDE.md`，先看）

| 约束 | 内容 |
|---|---|
| 代码由本人手打 | 默认**不要**直接创建/修改项目代码。代码以聊天文本给出，由本人敲进 IDEA（答辩要逐行讲得出）。只有明确说「你来改」时才动文件。 |
| 数据库只读 | 对 MySQL 只做查询，不做写操作；建表改表只改 `schema.sql`，由本人执行。Redis 演示操作同样先说明再执行。 |
| pom.xml 由本人改 | 依赖一律本人添加。 |
| 不引开源脚手架 | 课程红线：不得使用开源代码。只用框架本身（Spring Boot / MyBatis / Spring Data Redis）。 |
| 中文不进终端命令 | Windows 终端按 GBK 传参会乱码；中文只写进 `.sql` / `.java` / `.yml` / `.md`。 |
| 命令写成一整行 | PowerShell / CMD 不认 `\` 续行。 |
| 单机交付 | 沿用 2026-10-28 决定：只有一台电脑，演示走本机回环链路，不再提独立 IP / 双机。 |
| Docker 先启动 | 否则 `docker exec` 报 npipe 连接失败。 |

## 十一、交付物与评分对照（自查表）

| PDF 要求 | 本项目对应 | 状态 |
|---|---|---|
| 说明 NoSQL 使用场景 / 需求 | 报告第 1 章：电商场景下 Redis 三大用途论证 | 待写 |
| 任选 1 款 NoSQL 并部署 | Redis 7 Docker 容器 + AOF | 待做 |
| 简单客户端交互 | 浏览器登录页 + 商品/秒杀页（B/S） | 待做 |
| 插入 / 修改 / 删除 | 商品 CRUD + 登录/退出 + 库存扣减 | 待做 |
| NoSQL 特色操作 | TTL、Lua、SET NX PX、Cache-Aside、AOF 持久化、SCAN | 待做 |
| 开发环境一致（Linux） | Docker 容器（Linux）作为环境证据；本机回环演示 | 待做 |
| 不得使用开源代码 | 仅框架，无 Redisson / 脚手架 | 遵守 |
| 小组报告 + 源码 + PPT | 报告 1 份（小组共同）、源码、答辩 PPT | 待做 |
