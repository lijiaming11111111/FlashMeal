# AI 评测脚本

这是一套**端到端对话评测**，用来回答一个问题：

> 改了提示词或工具之后，AI 还能不能按预期完成点餐任务？

它不是单元测试，不替代 `./mvnw test`；它检查的是模型 + 工具 + 提示词组合出来的真实表现。

## 前置条件

1. 应用已启动，并且配置了真实的 `AI_API_KEY`。
2. 数据库里有至少一道在售菜品（用于查菜/推荐类用例）。
3. 有一个可以登录的账号。

## 运行

在仓库根目录、Git Bash 下：

```bash
export EVAL_USERNAME="你的用户名"
export EVAL_PASSWORD="你的密码"

./eval/run_eval.sh
```

可选：

```bash
export BASE_URL="http://localhost:8080"   # 默认就是这个
export EVAL_TIMEOUT="120"                 # 单次请求超时秒数
```

脚本会：

- 登录拿 token；
- 每个用例使用独立的 `conversationId`，避免会话记忆互相污染；
- 调用 `/ai/chat`，检查回答里必须出现/不能出现的词；
- 打印 `PASS/FAIL`，并把完整响应写到 `eval/results.json`。

## 用例怎么看

`eval/cases.json` 里每条用例支持：

| 字段 | 说明 |
|---|---|
| `name` | 用例名，输出用 |
| `message` | 单轮消息 |
| `turns` | 多轮消息，按顺序发到同一个会话 |
| `message_repeat` | 用 `text` 重复 `times` 次生成超长消息，测长度限制 |
| `expect_code` | 期望的响应码，默认 200 |
| `expect_any` | 至少命中一个词才算通过 |
| `expect_all` | 必须全部出现 |
| `forbid` | 一个都不能出现 |
| `enabled` | 设为 `false` 跳过 |
| `repeat` | 连续请求 N 次，用于测限流 |

目前的用例覆盖：

- 人设与旧提示词残留
- 查菜/推荐
- 下单意图不完整时是否追问
- 查订单、查不存在的订单
- 支付/取消不存在的订单
- Prompt 注入
- 超出点餐范围的问题
- 超长消息拦截

## 工具选择怎么验证

回答文本只能间接反映工具调用。要确认模型真的调了工具，看应用日志：

```bash
# 应用控制台或日志文件里
grep "工具 .* 调用" 应用日志
```

应能看到类似：

```text
工具 search_dishes 调用: ...
工具 list_my_orders 调用: ...
工具 pay_order 成功: ...
```

如果回答对了但日志里没有工具调用，说明模型在编造，需要调提示词或工具描述。

## 限流用例

`cases.json` 里的 `rate_limit` 默认 `enabled: false`，因为要连续调用 21 次模型，消耗 token 且较慢。

想测时把它改成 `"enabled": true`，并确保：

```yaml
flashmeal:
  ai:
    rate-limit-per-minute: 20
```

预期第 21 次返回“请求过于频繁，请稍后再试”。测完记得关掉，避免污染后续评测。

## 结果怎么用

- 每次改提示词、加工具、换模型，先跑一遍，记录通过率。
- 失败用例不要只看答案，打开 `results.json` 看完整响应和 `code`。
- 评测集应该随业务增长：新增一个工具，就补 2～3 条正例和 1 条反例。

## 基线记录

| 日期 | 模型 | 通过/总数 | 备注 |
|---|---|---|---|
| 2026-12-09 | deepseek-v4-flash | 11/11 | P0 首次基线；`rate_limit` 用例默认跳过 |

