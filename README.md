# Coyote V3 Android Controller

基于 `DG-LAB-OPENSOURCE` 的 V3 蓝牙协议实现的安卓控制端（Kotlin + Compose）。

## 已实现能力

- BLE 设备扫描与连接（名称前缀 `47`）
- 绑定 `0x150B` 通知、读取与监听 `0x1500` 电量
- 协议编码/解码：`BF`、`B0`、`B1`
- 100ms 周期发送 `B0` 波形
- 强度输入 ACK 门控（等待同序列号 `B1` 回包再继续）
- 基础控制界面：连接、发送、A/B 强度调节、紧急停止、波形切换、软上限
- 外部调用页面：Intent / WebSocket 独立开关、token 鉴权、参数配置
- 外部命令：查看连接状态、获取强度/波形、设置强度/波形、开启/结束输出
- 全局 A/B 最大值硬限制（发送数据包时不会超限）

## 环境要求

- Android Studio Ladybug 或更高
- JDK 17
- Android SDK（已安装 `platforms;android-35`、`build-tools;34.0.0`）

## 构建

```bash
./gradlew :app:assembleDebug
```

## 使用步骤

1. 打开手机蓝牙并授权应用蓝牙权限（Android 12+ 为 Nearby devices）
2. 点击 `开始扫描`，选择目标 `47...` 设备
3. 连接成功后点击 `开始发送`
4. 通过 `A+/A-/B+/B-` 调整强度
5. 如需立即回落强度，点击 `紧急停止`

## 外部调用

- 文档见 `docs/external-control.md`
- 支持两种入口：`Intent` 与 `WebSocket`
- 两种入口均可在应用「外部调用」页面单独启停
- 启用 token 后，外部调用必须携带正确 token

## 权限说明

- Android 12+：请求 `BLUETOOTH_SCAN` + `BLUETOOTH_CONNECT`，并对扫描权限使用 `neverForLocation`
- Android 10/11：请求 `ACCESS_FINE_LOCATION` + `ACCESS_BACKGROUND_LOCATION`（后台扫描）
- Android 9 及以下：请求 `ACCESS_FINE_LOCATION`

## 安全与行为说明

- 每次连接成功与参数更新后会自动下发 `BF`（全局最大值 + 频率平衡 + 强度平衡）
- 后台运行时不会因 `ON_STOP` 被应用层主动停止发送
- 若出现 `status=133`，请断开后重连

## 已知限制

- 当前 UI 只提供软上限快捷档位（80/120/160）
- 目前 A/B 通道使用相同波形预设
- 暂未加入自动重连策略
