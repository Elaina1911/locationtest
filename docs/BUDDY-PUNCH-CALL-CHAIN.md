# check_buddy_punch：客户端调用链与只读验证

分析与模块版本：2026-11-13，0.12.7-alpha。静态样本仍为已核对的飞书 8.6.9（8060950）；上传包与官网包的 63 个 DEX SHA-256 相同。

## 当前结论

已补齐原生极速打卡从获取配置、解析 need_risk_info、读取该值、构造请求，到消费成功状态及失败分类的客户端链。尚未取得服务端把 check_buddy_punch 转换为执行规则的实现；不能将 need_risk_info 视为该开关的别名。

官方管理接口中的已确认入口是 `attendance.v1.group.create`，向 `POST /open-apis/attendance/v1/groups` 传入 `group.anti_cheat_punch_config.check_buddy_punch`。它配置疑似他人代打卡检查，不给出服务端比较算法。当前团队实际考勤组的配置和权限未被访问。

对本次上传 APK 的 23,309 个文件条目、共 899,255,113 字节解压内容进行明文检索，未发现 check_buddy_punch、checkBuddyPunch、buddy_punch、BuddyPunch、anti_cheat_punch_config 或 risk_check_result。检索包含 DEX、native 库及资源，结果不排除混淆、动态加载的小程序、运行时生成字段或服务端实现。通用 fail_reason 在多个无关模块出现，不据此映射旧日志的数值。

## 原生客户端的确切连接点

| 阶段 | 类／方法 | 已核对行为 |
| --- | --- | --- |
| 发起配置请求 | SpeedClockInManager.r(...) → requestConfig$1.invokeSuspend | 调用 SpeedClockInModel.c(String,Continuation) |
| 配置地址 | clockin.network.a.d() | 动态 ems_oa 域名加 /attendance/v2/clock_in/get_top_speed_clock_in_config |
| 发送 | SendHttpRequest.Builder → SdkSender.asynSendRequestNonWrap | 原生 HTTP 请求交给 SDK |
| 解析配置 | SpeedClockInModel$requestConfig$$inlined$sendHttpRequest$1.onSuccess(String) | Gson 解析 BaseResp<SpeedClockInConfigData> |
| 使用配置 | requestConfig$1.invokeSuspend | 读取 isNewVersion、isNeedSpeedClockIn、environmentTypeList、needRiskInfo、cheatAppList |
| 参数传递 | getNeedRiskInfo() → Manager.g(...) → x(...) → u(...) → t(...) | needRiskInfo 参数继续传递至请求协程；这些中间方法名按当前样本记录 |
| 构造打卡 | requestSpeedClockIn$1 → Manager.f(...) → w(...) → SpeedClockInModel.d(...) | 完成环境检查后，按 needRiskInfo 决定是否调用 a(List) 构造 risk_info；顶层仍单独写 device_id |
| 打卡地址 | clockin.network.a.c() | /attendance/v2/clock_in/top_speed_clock_in |
| 解析结果 | requestSpeedClockIn$$inlined$sendHttpRequest$1.onSuccess(String) | Gson 解析 BaseResp<SpeedClockInData> |
| 消费结果 | SpeedClockInModel.d(...) | 读取 isInEnv、isClockInSucceed、topSpeedRetryTimeDuration、clockInFailCodeName，保存状态 |

Gson 的 SerializedName 注解已核对：needRiskInfo 对应 need_risk_info；isClockInSucceed 对应 is_clock_in_succeed；clockInFailCodeName 对应 clock_in_fail_code_name。不能仅凭 Java 字段名猜 JSON 键。

另有服务端推送入口 Manager.o(...)：解码 PushAttendanceRequest；其中一个分支直接发起打卡，另一个分支重新请求配置。因此，不是每次打卡前都会紧邻一次配置响应。

```mermaid
flowchart TD
  A["管理配置 check_buddy_punch"] --> B["服务端配置入口"]
  B -. "转换关系未取得" .-> C["极速配置回包 need_risk_info"]
  C --> D["客户端读取 getNeedRiskInfo"]
  D --> E{"needRiskInfo"}
  E -->|true| F["加入 risk_info"]
  E -->|false| G["不加入该风险对象"]
  F --> H["发送极速打卡请求"]
  G --> H
  H --> I["服务端响应"]
  I --> J["读取成功状态和失败分类"]
```

图中虚线是尚未取得证据的连接。risk_info 的存在或缺失不能证明服务端 buddy 检查已开启或关闭；服务端还可取得请求中的设备标识和登录态。上图也不证明手动小程序请求使用了原生极速链。

## 0.12.7 只读观察器

观察器限定飞书进程、上述两个路径和当前已核对的类／方法结构，不按飞书版本号门控。它观察交给 SDK 的请求、原始回调入口及结束、getNeedRiskInfo() 返回；不调用业务端点，不修改请求参数、原结果或异常。原有定位和 ID 测试功能继续分别控制。

导出最多保留每个进程最近 24 条记录；仅在内存中存储筛选后的字段。不会保存原始 JSON、完整 URL、认证头、会话、用户 ID、设备 ID 或坐标。

| 字段 | 含义 |
| --- | --- |
| req | 本进程生成的关联号，不是服务端 trace ID；0 表示未与发送记录关联，配置 getter 也单独记为 0 |
| phase | REQUEST、RESPONSE、CONFIG_READ、DELIVERED、ERROR 等观察点 |
| route | CONFIG 或 PUNCH，分别对应上述两条固定路径 |
| buddy | 仅在实际 JSON 出现 check_buddy_punch 或 checkBuddyPunch 时记录布尔值；未出现为 MISSING，不转成 false |
| needRisk | 记录实际 JSON 字段或 getter 观察值，独立于 buddy |
| succeed / fail | 服务端成功布尔值与格式受限的 clock_in_fail_code_name；没有确定规则枚举时不擅自解释 |
| device / risk | 顶层 device_id、risk_info 是否有值，不记录内容 |
| matchAtSend | 仅在发送时存在有效的已启用目标配置时，比较实际 device_id 是否等于目标；只输出布尔结果，不改写请求 |

字段类型错误为 INVALID；同一份 JSON 中别名冲突为 CONFLICT；超出扫描深度或节点预算为 LIMIT，不能当作未出现。原回调抛错记 CALLBACK_THROW 并保留原异常；请求发送抛错记 SEND_THROW。DELIVERED 仅说明原回调正常返回，不代表业务成功。

## 测试机操作

1. 覆盖安装 0.12.7，重启使 Vector 加载新版模块，然后重新打开飞书。
2. 在隔离测试账号／考勤组中复现目标操作；为建立基线，可先用“一键停止全部模拟”停用替换项，只读观察仍工作。
3. 回到设备页，使用现有的“复制诊断内容”或“导出连接诊断”，无需手工抓包。
4. 检查跟踪版本、接口数与 REQUEST → RESPONSE → DELIVERED 是否具有关联号；同时核对 CONFIG_READ。发送与回包可以按 req 关联，getter 的 0 不强行归属某一请求。

如果接口已匹配但没有该操作的记录，不能认定防作弊没执行：当前观察器只覆盖原生极速两条固定路径。手动小程序、WebView 或其他网络路径需要对应小程序逻辑或该路径的只读网络证据，不能用当前记录冒充覆盖。

## 如何补齐服务端缺口

在内部服务端代码中查 `check_buddy_punch`、`CheckBuddyPunch`、`checkBuddyPunch`，找真正读取配置并分派检查的调用点，区别于 DTO／序列化声明；沿打卡服务进入该分支的调用关系追到设备关联查询与返回原因。用隔离测试组的配置记录、测试时间和内部请求 trace 对齐，核对规则实际命中。

若采用配置开关对照，保持账号、设备、考勤组、其他规则和操作入口一致，由有权限人员在隔离组中控制该项并确认配置生效；不能据一次成功／失败推断比较算法。原生 needRiskInfo 的变化也不能单独证明 buddy 规则映射关系。

仍需服务端证据确认：设备关联键、账号与租户范围、历史记录的使用方式、时间窗口，以及旧日志 fail_reason=4 的含义。客户端 APK 不包含远端服务的实现。

## 检查范围

19 组 323 项纯 JVM 检查和 1 组 36 项自编 host API fixtures 集成检查均通过，共 359 项。覆盖请求和回调原样交付、原异常透传、请求关联、字段冲突、类型与大小限制、日志截断和敏感值排除；这些不是 ART 或 Vector 实机验收。集成检查需要独立 org.json JVM JAR，运行方式：`JSON_JAR=/path/json.jar JAVAC=/path/javac bash tests/attendance-trace-integration.sh`。本次使用 Maven Central 的 org.json:json:20240303；测试 fixtures 不进入 APK，其中的失败分类示例不是已确认的飞书服务端枚举。

SDK 36 / Xposed API 82 编译通过，80 个应用 class 为 Java 8 字节码；原签名证书匹配、APK 签名和对齐校验通过。DEX 定义均属于本模块包名，未打包测试 stub 或 Xposed API 实现。实机调用与服务端规则结果仍待用户运行诊断确认。
