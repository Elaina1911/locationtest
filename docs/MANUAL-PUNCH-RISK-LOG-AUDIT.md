# 手动打卡风险日志与服务端交互核对

更新日期：2026-11-13。本文时间均为北京时间（UTC+8）。

> 阶段说明：本文保留取得小程序代码包之前的日志分析。取得新附件后，已在 [7.20.0 调用链补充](MANUAL-PUNCH-7.20.0-CALL-CHAIN.md) 中定位枚举、接口相对路径、风险令牌后续使用和日志写入代码。该包定义 `check_result=2` 为 `NEED_FACE`、`fail_reason=4` 为 `MULTIUSE_DEVICE_CLOCK`。尤其需要修正：上下文中的 `serverApiCode=20006` 可以由客户端 `RiskPunch` 异常写入，不能当作已确认的服务端原始错误码。以下“尚未确认”的结论代表当时的证据范围，涉及上述问题以补充文档为准；新包与旧测试构建是否一致仍需确认。

## 结论与证据范围

第一份附件中，两次 `clockIn` 回包保存了 `risk_check_result`。用户与同事确认，这两次就是本次测试关注的异常日志样本。该确认用于识别测试场景，不等于已经取得服务端枚举定义或多账号检测算法。

第一段风险回包之后出现服务端打卡阶段失败；第二段风险回包之后又出现一次成功回包及打卡成功事件。因此，应分别统计“风险回包已记录”和“最终打卡失败”。只统计 `punch_fail` 会漏掉第二种场景。

用户记忆中有三次异常操作，附件中只能确认两次风险回包。第三次可能位于其他设备，是用户提出的可能解释，当前资料不能验证。两次异常已落盘，也不能单凭现有事件名证明是新增代码写入：还需要新增代码的固定日志标记或写入调用点。

本文仅整理附件内容与仓库现有观测代码，不修改打卡规则、请求、风险结果或业务行为。原始压缩包、照片、完整请求、定位、账号/设备标识、签名密钥及风险令牌均未纳入仓库。

## 附件清单

| 附件 | 可解析日志 | 内容范围 |
| --- | --- | --- |
| `com.ss.android.lark(4).zip` | 60 个 txt，465 条 JSON，解析错误 0 | 页面状态、任务缓存、打卡尝试、风险回包与最终事件 |
| `com.ss.android.lark_test.zip` | 1 个 txt，14 条 JSON，解析错误 0 | 11 月 13 日 08:56:21.995—08:56:24.929 的页面加载与环境检查 |

日志记录以 `_%line%_` 分隔；包含 `event`、`data`、`timestamp`、`logId`、`sessionId`、`sdkVersion` 等字段。会话和日志标识不在本文公开。

## 两次风险回包

### 共同结构

两次 `request_success` 的 `data.apiName` 均为 `clockIn`，业务回包同时包含 `user_task`、`risk_check_token`、`risk_check_result`。去除令牌和用户任务后，风险结果如下：

```json
{
  "check_result": 2,
  "fail_reason": 4,
  "need_device_swap_info": {
    "device_id": "",
    "device_name": "",
    "mode_version": ""
  },
  "device_bind_user_name": "",
  "max_device_num": 0
}
```

| 字段 | 已确认事实 | 尚不能据此推断 |
| --- | --- | --- |
| `check_result` | 两次都是 2 | 缺少枚举定义，不能给 2 指定正式语义 |
| `fail_reason` | 两次都是 4；同事确认对应目标异常样本 | 不能仅凭数值证明其正式名称是“同设备多账号” |
| `need_device_swap_info` | 三个子字段均为空字符串 | 无法确定关联设备或证明发生了换设备操作 |
| `device_bind_user_name` | 空字符串 | 无法确定被关联的其他账号 |
| `max_device_num` | 返回 0 | 不能解释为实际允许设备数为零，可能是未填充值，需定义确认 |
| `risk_check_token` | 业务回包中存在 | 后续用途、有效期及是否参与重试/确认尚未知 |

`request_success` 是日志事件名，说明收到了接口回包；它不代表业务打卡成功。业务结果需结合风险字段与后续 `punch_success` / `punch_fail` 判断。

### 第一段：风险回包后记录失败

文件：`20261112_1794473976227.txt`。

| 时间 | 事件 | 关键字段 |
| --- | --- | --- |
| 17:00:18.249 | `punch_start` | 开始一次打卡尝试 |
| 17:00:18.282 | `abnormal_check_node_run` | `ctx.nodeKey=field_check` |
| 17:00:19.601 | `native_success` | `apiName=native.getSecurityInfo` |
| 17:00:19.611 | `request_sign_body_end` | 记录签名步骤结束，签名内容不公开 |
| 17:00:20.133 | `request_success` | `apiName=clockIn`，含上述风险结果 |
| 17:00:28.018 | `punch_fail` | `nodeKey=server_clock_in`，`serverApiCode=20006` |

这是一段同一日志会话内的时间顺序。`serverApiCode=20006` 与 `fail_reason=4` 位于不同层次，尚不能证明二者是一对一映射。`abnormal_check_node_run` 本身也不是多设备命中的专用标记。

### 第二段：风险回包后又记录成功

文件：`20261112_1794474248235.txt`。

| 时间 | 事件 | 关键字段 |
| --- | --- | --- |
| 17:04:09.739 | `punch_start` | 开始一次打卡尝试 |
| 17:04:09.750 | `abnormal_check_node_run` | `ctx.nodeKey=field_check` |
| 17:04:10.528 | `native_success` | `apiName=native.getSecurityInfo` |
| 17:04:10.550 | `request_sign_body_end` | 签名步骤结束 |
| 17:04:10.994 | `request_success` | `apiName=clockIn`，含上述风险结果 |
| 17:04:25.811 | `request_sign_body_end` | 又出现一次签名步骤结束 |
| 17:04:26.351 | `request_success` | `apiName=clockIn`，含 `common_card`、`flow_id`，无上述风险结构 |
| 17:04:26.374 | `punch_success` | 打卡成功事件 |

此段没有对应的 `server_clock_in` 失败事件。日志保留了之前的风险回包，但后续为什么成功仍未知，不能认定是某个确认按钮、风险绕过或令牌放行。事件顺序不能替代明确的请求关联 ID 或源码调用关系。

## 第一份附件的其他异常事件

共 11 条 `punch_start`、8 条 `punch_fail`、3 条 `punch_success`、4 条 `abnormal_check_node_run`。

| `punch_fail` 节点 | 数量 |
| --- | --- |
| `field_check` | 5 |
| `punch_status_check` | 2 |
| `server_clock_in` | 1 |

这些是不同节点的失败事件，不能全部计为多设备风险。成功事件的上下文也可能保留 `nodeKey=field_check`，不能仅按最终上下文中的节点名称判断实际最终执行位置。

## 客户端与服务端如何交换信息

### 直接观察到的事实

1. `getUserTask` / `getUserTaskList` 返回任务与 `attend_rule.risk_config`，其中包含 `is_open`、`need_location_check`、`need_face_recognition` 等开关。
2. `native.getSecurityInfo` 返回 `isCracked`、`isDebug`、`isEmulator`、`existBlackAppList` 等本机检查信息。第一份附件有 3 条该接口成功事件。
3. 成功打卡事件的 `result.anti_cheating.data` 中可见设备标识、系统/机型、定位/精度及安全检查字段；这是日志中的结果上下文，不能直接等同于完整的线上请求体。
4. 风险回包前出现 `request_sign_body_end`，随后 `clockIn` 业务回包包含风险结果。
5. 客户端随后记录失败或成功等处理事件。

这些证据支持“客户端收集信息、请求流程包含签名步骤、风险结果由服务端回包返回”的数据流。当前没有完整证明每个字段的拼装来源、签名覆盖范围、实际 URL、请求头和后续令牌使用方式。

`request_start` 在此日志中没有 `apiName`。不能仅凭相邻时间把任意请求体与某个响应确认为一对，也不能从 `clockIn` 这个 API 别名推导 URL。

### 环境检查是另一个步骤

`checkEnvironment` 请求中可见 GPS 或 Wi-Fi 信息，响应提供 `is_in_env` 等字段，参与页面范围状态计算。它与 `clockIn` 回包中的风险结果不同，目前没有证据表明它直接完成多账号比对。

### 多账号规则尚未定位

第一份附件的规则设置事件与请求体中出现 `is_check_clock_of_others=true`，包括 `tap_rule_setting.data.ruleSettings.risk_settings` 等位置。不能写成“已在 getUserInfo 或 getRuleSummary 回包确认该字段”。

该字段与“代他人打卡检查”的语义相关，但它与公开管理接口中的 `check_buddy_punch` 是否对应、如何转换，仍需小程序或服务端源码验证。服务端是否按设备 ID 查询历史账号或打卡记录，也尚无直接证据。

## 本地缓存与诊断日志的区别

第一份附件有 15 条 `cache_process_task_use_cache`，其 `todayTask` 为当天任务、卡片与规则。对对象排序后作完整 JSON 比较，13 条与同一用户目录上下文内某条 `getUserTask.data.user_task` 完全一致。该比较覆盖附件内所有回包，不限定回包发生在缓存事件之前，不能据此证明具体写入时间或来源。

这证明缓存事件记录了任务对象，尚不能证明其读取 `.txt` 诊断日志进行多账号判断。附件的 3 个 `journal` 是 `libcore.io.DiskLruCache` 格式，没有发现 SQLite 文件头。附件包含不同用户沙箱上下文，也不能据此证明同一物理设备上发生了多个账号打卡。

## 第二份附件：仅覆盖准备阶段

日志文件：`20261113_1794531384930.txt`，14 条事件。

| 时间 | 观察 |
| --- | --- |
| 08:56:21.995—08:56:22.184 | 两次 `getUserInfo` 回包 |
| 08:56:24.140 | Wi-Fi 对应的 `checkEnvironment` 回包 `is_in_env=false` |
| 08:56:24.149 | 页面状态 `preparing` |
| 08:56:24.481—08:56:24.489 | GPS 环境回包 `is_in_env=true`，出现 `gps_within_range`，页面变为 `in_range` |
| 08:56:24.929 | `getUserTaskList` 返回 11 月 13—16 日共 4 天任务，卡片文字均为“未打卡” |

该包没有 `punch_start`、`clockIn` 回包、`risk_check_result`、`punch_fail`、`punch_success` 或 `abnormal_check_node_run`。任务规则的风险开关开启不等于已执行一次风险检查；该包不能验证异常提交后的日志写入。

## 现有测试模块的覆盖范围

仓库 `AttendanceTraceObserver.java` 与 `AttendanceTracePolicy.java` 只观察原生极速打卡配置及提交链路：

- `/attendance/v2/clock_in/get_top_speed_clock_in_config`
- `/attendance/v2/clock_in/top_speed_clock_in`

本次附件来自手动小程序流程，不能宣称上述原生观测器已覆盖其 `clockIn` 请求。本文不增加阻断开关，也不宣称已找到多设备判断函数。

## 待同事提供的资料与下一步

优先取得与测试时间对应的小程序源码或构建包，并记录 App ID、版本与构建号。继续定位：

1. `clockIn` 别名映射的真实接口与请求体组装代码。
2. `anti_cheating`、`server_clock_in` 节点的调用和结果处理。
3. `risk_check_result` 的枚举定义，以及 `fail_reason=4`、`serverApiCode=20006` 的正式解释。
4. `risk_check_token` 的保存、读取及后续发送位置。
5. `is_check_clock_of_others` 与 `check_buddy_punch` 的转换关系。
6. 新增日志代码的固定事件名/标记及写入点，用来区分原有机制与新增功能。

后续复现时记录准确时间、测试设备代号和操作顺序，分别核对“收到风险回包”“最终成功/失败”“对应日志落盘”。服务端若承担跨账号比对，仍需要对应测试接口、规则实现或服务端追踪资料才能完成判断依据分析。
