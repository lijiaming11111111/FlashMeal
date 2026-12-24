# CLAUDE.md

This file provides guidance to Claude Code (claude.ai/code) when working with code in this repository.

## 项目概览

FlashMeal（闪电餐）是一个基于 Spring Boot 4.0.8 / Java 17 的点餐系统后端，入口为 `com.school.flashmeal.FlashMealApplication`。

主要技术栈：

- MyBatis-Plus 3.5.17 starter（当前仅用于枚举映射，未使用 `BaseMapper`/`IService`；SQL 全部写在 Mapper 接口注解中，没有 XML）
- PageHelper 2.1.0 分页
- MySQL、Redis（缓存 / token / 分布式锁）、Redisson
- JJWT 0.12.6 + `spring-security-crypto`（只用 BCrypt，没有 Spring Security 过滤链）
- Knife4j（Spring Boot 4 专用 boot4 starter，内部是 springdoc 3.x）
- Spring AI 2.0.0：OpenAI 兼容接口（当前指向 DeepSeek）+ 本地 Transformers embedding 模型（`resources/all-MiniLM-L6-v2` 的 ONNX/tokenizer）

代码位于 `src/main/java/com/school/flashmeal`，配置在 `src/main/resources/application.yml`（不再是 `.properties`）。

## 常用命令

在仓库根目录、Git Bash 下执行（Windows CMD/PowerShell 用 `mvnw.cmd`）：

```bash
./mvnw compile                 # 编译
./mvnw clean package           # 打包
./mvnw -DskipTests package     # 跳过测试打包
./mvnw spring-boot:run         # 启动应用（默认 8080 端口）
./mvnw test                    # 运行全部测试
./mvnw test -Dtest=FlashMealApplicationTests#contextLoads   # 运行单个测试
```

- 启动前需要本地 MySQL 数据库 `flash_meal`（连接信息见 `application.yml`）和 Redis（`localhost:6379`，database 1）。
- 仓库中没有建表 SQL 或迁移脚本（如 Flyway/Liquibase），表结构需本地自行维护。
- 启动后可访问 Knife4j 文档：`http://localhost:8080/doc.html`。
- 项目没有配置独立的 lint/格式化工具，编译通过即视为基本校验。

## 分层结构与约定

```
controller → service(接口) / service.impl → mapper(@Mapper 注解 SQL) → MySQL
```

- 请求参数用 `dto/` 下的 DTO，响应结果用 `vo/` 下的 VO，数据库实体在 `entity/`；对象转换常用 `BeanUtils.copyProperties`。
- Controller 统一返回 `common.Result<T>`；成功用 `Result.success(...)`，业务失败由 Service 抛 `BusinessException`（鉴权抛 `UnauthorizedException`），`GlobalExceptionHandler` 统一转换成 `Result`。
- 注意：异常也会以 HTTP 200 返回，错误信息体现在响应体的 `code`（400/401/500）里，不要以为 HTTP 状态码会变。
- 分页统一写法：`PageHelper.startPage(pageNum, pageSize)` 后查询，再包成 `new PageInfo<>(list)` 返回；分页参数默认 `pageNum=1`、`pageSize=10`。
- 参数校验使用 jakarta validation 注解 + Controller 上的 `@Valid`，校验失败由全局异常处理器拼接字段错误信息。
- Controller 使用 Knife4j 的 `@Tag`/`@Operation`/`@Parameter` 注解；代码注释、异常消息、接口描述均为中文。

## 鉴权与当前用户

- `POST /users/login` 校验用户名密码（BCrypt）后签发 JWT（claims 含 `id`、`username`，有效期 24 小时），同时把 token 写入 Redis，key 为 `login:token:userId:<id>`，TTL 与 JWT 一致。
- `Interceptor/JwtInterceptor` 拦截 `/**`，只排除 `/users/login`、`/uploads/**` 和 Knife4j/Swagger 路径。token 从请求头 **`token`** 读取（不是 `Authorization: Bearer`），解析后必须与 Redis 中缓存的一致，否则视为登录失效。
- 校验通过后把 userId 放进 `BaseContext`（`ThreadLocal<Integer>`），Controller/Service 通过 `BaseContext.getCurrentUserId()` 获取当前用户。
- 新增公开接口时必须在 `WebConfig.addInterceptors` 里补充排除路径，否则会被 token 拦截。
- `JwtInterceptor.afterCompletion` 会清理 `BaseContext`，避免线程池复用时 ThreadLocal 串到下一个请求。

## Redis 的用途

1. **登录 token**：`RedisKeyConstants.LOGIN_TOKEN_USERID + userId`，由 `RedisTemplate<String,Object>` 读写，value 使用带默认类型的 JSON 序列化。
2. **缓存**：主类开启 `@EnableCaching`，`RedisConfig` 配置的 TTL 为 30 分钟 + 0~5 分钟随机值（防雪崩），不缓存 null。用户模块用 `@Cacheable("user")`/`@CacheEvict("user")`。
3. **分布式锁**：`util/RedisLockUtil` 封装 Redisson，用 `ThreadLocal<RLock>` 保存当前线程的锁。下单 `DishServiceImpl.orderDish` 使用 `dish:lock:<dishId>` 防止超卖，库存扣减靠 `UPDATE ... SET stock = stock - 1 WHERE id = ? AND stock > 0`；取消订单会回补库存。
4. **AI 会话记忆**：`ai:conv:messages:<conversationId>` 存 JSON 消息数组，`ai:conv:owner:<conversationId>` 存会话归属 userId，TTL 均为 `flashmeal.ai.conversation-ttl-days`（默认 7 天），由 `agent/memory/RedisChatMemoryRepository` 与 `ConversationOwnerStore` 读写。

## 业务枚举

`DishStatus`（1 上架 / 2 下架）和 `OrderStatus`（0 未支付 / 1 已支付 / 2 已取消）同时使用：

- MyBatis-Plus 的 `@EnumValue` 把 `code` 存进数据库（`application.yml` 配置了 `MybatisEnumTypeHandler`）
- Jackson 的 `@JsonValue` 让接口 JSON 输出 `code`

Mapper 注解 SQL 中显式写 `#{status.code}` 入库。

## AI 对话模块（agent/chat）

- `POST /ai/chat`：请求体 `{id?, message}`。`id` 为空时生成 UUID 作为会话 ID，响应返回该 `id` 和 AI 的 `answer`；带上同一 `id` 即继续同一轮对话。
- `ChatServiceImpl` → `agent/handlers/ChatHandler` → `ChatClient`；`ChatConfig` 手动构建 `ChatClient` Bean 与 `ChatMemory`（`MessageWindowChatMemory`，窗口大小取 `flashmeal.ai.max-memory-messages`），并挂上 `MessageChatMemoryAdvisor`。
- 记忆存储：`agent/memory/RedisChatMemoryRepository` 实现 Spring AI 的 `ChatMemoryRepository`，消息以 JSON 数组存 Redis；`agent/memory/ConversationOwnerStore` 记录/校验 `会话ID -> userId`，续聊时非本人直接拒绝。
- `ChatHandler` 通过 advisor 参数传 `ChatMemory.CONVERSATION_ID`，系统提示词由 `agent/prompt/PromptManager` 从 `resources/prompts/ordering-system.st` 渲染。
- 模型配置在 `application.yml` 的 `spring.ai.openai.*`（OpenAI 兼容的 DeepSeek 地址与 key，key 直接写在配置文件中）；embedding 使用 classpath 下本地 ONNX 模型。项目也引入了 MCP client starter，但目前没有 MCP 服务端配置。

## 文件上传

- `POST /file/upload` 保存文件到硬编码目录 `D:\浏览器下载`，文件名用 UUID + 原扩展名，返回 `/uploads/<文件名>` 访问地址。
- 同一个目录还硬编码在 `WebConfig.addResourceHandlers` 中；修改上传目录时必须两处同步。
- 上传限制：单文件 5MB、单次请求 10MB（`application.yml`）。

## 数据库表

Mapper SQL 中出现的表：`user`、`dish`、`order`。`user` / `order` 是 MySQL 关键字/保留字，修改 SQL 时建议统一加反引号。

## 已知不一致（改动相关代码时留意）

- `DishMapper.insertDish/updateDish` 使用 `#{status.code}`，但 `Dish` 实体字段名是 `dishStatus`，两边不一致，运行时会取不到属性。
- `OrderMapper` 中 `SELECT * FROM order` 等语句未给 `order` 加反引号。
- `GetDishByIdVO.image` 的类型是 `MultipartFile`，而数据库 `image` 列是字符串，VO 映射存在类型不匹配。
- `README.md` 的“项目进度”停留在用户模块 CRUD，实际已包含菜品、订单、文件上传和 AI 对话模块。
