# 外部调用对接文档

本文档说明如何通过 `Intent` 或 `WebSocket` 调用 App 的外部控制能力。

## 1. 前置条件

1. 在 App 的「外部调用」页面开启对应入口：
   - `Intent 开关`
   - `WebSocket 开关`
2. 在同页面生成并保存 token（未设置 token 时所有外部命令会被拒绝）。

## 2. 鉴权规则

- 所有命令都需要 token。
- token 不存在时返回：`token_not_configured`
- token 错误时返回：`unauthorized`

## 3. 命令列表

| 命令 | 说明 | 参数 |
| --- | --- | --- |
| `get_connection_status` / `get_status` | 查看当前连接与输出状态 | 无 |
| `get_strength` | 获取当前 A/B 强度与全局最大值 | 无 |
| `get_waveform` | 获取当前波形 preset id | 无 |
| `set_strength` | 设置 A/B 目标强度（绝对值） | `a?: Int`, `b?: Int` |
| `set_waveform` | 切换波形 | `presetId: String`（或 `waveform`） |
| `start_output` / `enable_output` | 开启输出 | 无 |
| `stop_output` / `end_output` / `disable_output` | 结束输出 | 无 |

说明：

- `set_strength` 至少要传 `a` 或 `b`。
- 强度会被全局最大值限制（A/B 分别限制）。

## 4. Intent 接口

### 4.1 请求

- Action: `com.dglab.coyotev3.action.EXTERNAL_COMMAND`
- Extras:
  - `extra_external_request_id` (String, 可选)
  - `extra_external_token` (String, 必填)
  - `extra_external_command` (String, 必填)
  - `extra_external_params_json` (String, 可选，JSON 对象字符串)

### 4.2 响应

- 广播 Action: `com.dglab.coyotev3.action.EXTERNAL_RESULT`
- Extras:
  - `extra_external_request_id` (String, 回传)
  - `extra_external_response_json` (String, JSON 响应体)

### 4.3 adb 示例

```bash
adb shell am start \
  -a com.dglab.coyotev3.action.EXTERNAL_COMMAND \
  --es extra_external_request_id req-1 \
  --es extra_external_token <YOUR_TOKEN> \
  --es extra_external_command set_strength \
  --es extra_external_params_json '{"a":80,"b":60}'
```

## 5. WebSocket 接口

### 5.1 地址

- `ws://<device-ip>:17327`

### 5.2 请求 JSON

```json
{
  "requestId": "req-1",
  "token": "<YOUR_TOKEN>",
  "command": "set_strength",
  "params": {
    "a": 80,
    "b": 60
  }
}
```

### 5.3 响应 JSON

成功：

```json
{
  "ok": true,
  "data": {
    "queued": true
  },
  "requestId": "req-1"
}
```

失败：

```json
{
  "ok": false,
  "error": "unauthorized",
  "message": "token 无效",
  "requestId": "req-1"
}
```

## 6. 参数下发与安全限制

在「外部调用」页面可配置：

- A/B 全局最大值（默认 120）
- A/B 频率平衡（默认 160）
- A/B 强度平衡（默认 0）

行为规则：

1. 新连接成功后会自动通过 `BF` 下发上述参数。
2. 参数变更时，若设备已连接，会立即重发 `BF`。
3. 发送 `B0` 时会对 A/B 强度做硬限制，不会以任何形式超过全局最大值。

## 7. 常见错误码

- `token_not_configured`：应用内未生成 token
- `unauthorized`：token 无效
- `not_connected`：当前没有已连接设备
- `invalid_params`：参数不完整或格式不正确
- `unsupported_command`：命令不支持
- `invalid_json`：WebSocket 请求不是合法 JSON
