# 飞书 8.6.9：同设备与考勤多账号检查的静态分析

分析日期：2026-11-12。分析涉及官网样本、用户本次上传的 base(3).apk、公开官方接口定义与本仓库源码；没有登录账号、调用业务端点、触发打卡或修改模块。

## 结论

找到明确的“同设备信息上报”调用链，也找到独立的考勤风险上报链。但当前证据不能把前者认定为考勤“同设备多账号”检测，更不能声称已获得服务端的比较键、人数阈值或时间窗口。

官方考勤配置中的 `check_buddy_punch` 对应疑似他人代打卡；`check_change_device_punch` 对应更换设备打卡，`allow_change_device_num` 是同一考勤人员可绑定设备数量上限。这是不同的规则维度，不能将“一人多设备”参数当作“一设备多账号”阈值。

## 样本核对

官网 `/api/package_info?platform=2` 的展示元数据仍写 Android@V8.5.4，但其下载跳转实际返回了 8.6.9 包。以下版本结论以 APK 的 AndroidManifest 为准。

| 项目 | 结果 |
| --- | --- |
| 包名 | com.ss.android.lark |
| 版本 | 8.6.9 / 8060950 |
| APK 大小 | 389454890 字节 |
| APK SHA-256 | 7298c30b3461403345b92599068d8bf5179c9f91914d558badcd853bc49c7fc7 |
| 签名证书 SHA-256 | d3f0e06b185518663e2afea2fcd528f5b0b8ca6c3b47e57b22893715043572ec |
| 签名验证 | 通过；工具另报告部分 META-INF 资源未受 JAR 条目签名保护的警告 |
| DEX | 63 个 |

用户随后上传的 `base(3).apk` 同为 8.6.9 / 8060950，签名验证通过且证书相同。上传包整体 SHA-256 为 `8984aa577decd9010a4edce9ca5e656dc8c230aaccae7078296e0ddf679eca89`；它与官网包整体摘要不同，但逐个解压比对的 **63 个 DEX 的 SHA-256 全部相同**。因此下面已核对的 Java/DEX 调用链直接适用于这次上传包，不需把旧版结果套用到新包。未据此假定两包其他条目也完全一致。

## 链一：同设备信息上报，位于通知模块

`classes45.dex` 的 `com.ss.android.lark.notification.task.InitLarkReportSameDeviceJudgeTask` 继承 AsyncLaunchTask。

| 顺序 | 方法／对象 | 已确认行为 |
| --- | --- | --- |
| 1 | g(Context) | 启动任务入口，经过功能配置后调用 E(Context) |
| 2 | E(Context) | 检查本地上报记录；从 IPassportApi 取得 UID 和原始宿主 DID |
| 3 | c(AppId,String,String,long) | 校验 UID/DID 可解析为整数，组装 SameDeviceJudgeItem |
| 4 | B() → e() | 根据系统 Build 信息生成设备指纹 |
| 5 | PutSameDeviceJudgeInfoRequest.Builder.item(...) | 封装上报对象 |
| 6 | SdkSender.sendPassThroughRequest | 使用 PUT_SAME_DEVICE_JUDGE_INFO 发送；响应含状态码和消息 |

该对象同时携带 `app_id`、`uid`、`did`、`device_fingerprint`、`peer_app_id`、`report_time_ms`。UID/DID 来自当前登录态及宿主接口，指纹是另一项独立输入。

指纹方法读取以下 11 项：MANUFACTURER、BRAND、MODEL、DEVICE、PRODUCT、BOARD、HARDWARE、BOOTLOADER、FINGERPRINT、SDK_INT、radio version。它把带标签的字段以竖线连接，对 UTF-8 字节做 SHA-256，然后做无填充、无换行的 URL-safe Base64 编码。该方法中没有读取 Android ID；不能据此推论整个 App 的其他安全功能也不读取 Android ID。

这些主要是型号和构建参数，单独的摘要不能证明物理设备唯一性。此处也不是小程序的 64 位十六进制 ID。

关键归属证据：源码路径标签为 `modules/biz/core/notification/`，还检测 `com.larus.nova` 并填写豆包对应的 peer_app_id。任务有上报节流与本地 KV 记录；节流时间不是考勤多账号判定窗口。没有在本链发现考勤检查调用或向考勤风险结果的直接引用。

因此，可以确认“存在带账号、DID、指纹的同设备信息上报”，不能确认“这就是考勤代打卡检测依据”。

## 链二：原生极速打卡风险上报

| 顺序 | 方法／对象 | 已确认行为 |
| --- | --- | --- |
| 1 | SpeedClockInManager.t(...) | 发起极速打卡请求协程 |
| 2 | requestSpeedClockIn$1.invokeSuspend | 经 f(...) 转入 w(...) |
| 3 | SpeedClockInManager.w(...) | 调用 SpeedClockInModel.d(...) |
| 4 | SpeedClockInModel.d(...) | 组装位置、网络和设备相关请求；按 needRiskInfo 加入 risk_info |
| 5 | SpeedClockInModel.a(List) | 构造 TopSpeedClockInRisk |
| 6 | network.a.c() | 拼接动态 ems_oa 域名与 /attendance/v2/clock_in/top_speed_clock_in |
| 7 | SendHttpRequest / SEND_HTTP | 发送请求；回调解析 BaseResp<SpeedClockInData> |

风险对象包含 isCracked、isEmulator、isDebug、cheatAppList、deviceId、deviceOs、deviceModel、isNewVersion；顶层请求另外写入 device_id。风险对象的组装受 needRiskInfo 控制，不能称所有请求始终携带全部字段。

当前设备 ID 来源已直接追到：`classes42.dex` 的 `AppStrategyModuleProvider$AppStrategyModuleDependency.getDeviceId()` 调用 `IPassportApi.getDeviceId()`，再调用 `classes51.dex` 的 `com.ss.android.lark.utils.x.a(String)`。新样本的摘要函数已复核，对普通 ASCII DID 等价于对 littleapp 前缀和两份 DID 的拼接执行 SHA-256，输出小写十六进制。

在已追踪的方法中看到的是客户端收集与上报，以及服务端响应解析，没有看到遍历多账号并在本地比较设备归属的判定函数。服务端是否仅用 device_id，是否组合其他信号，以及跨账号、跨租户与时间窗口等条件仍未确定。

这条是原生极速打卡路径。仓库现有小程序响应替换功能位于另一条返回链，不能用其累计计数证明原生极速请求采用了相同目标值，也不能把原生路径认定为旧日志那一次手动小程序操作的实际路径。

## 链三：小程序可用的安全信息采集接口

`classes48.dex` 中的 `GetSecurityInfoPlugin.handleSecureInfoCollect(...)` 调用 `buildResponse(...)`，使用调用方传入的 blackAppList 进行设备端检查，返回 existBlackAppList、isCracked、isDebug、isEmulator、timestamp。

该采集方法内没有账号列表或同设备多账号比较。包中另有 `GetCheatingAppListConfig`，声明到动态 pano 域名下 `/attendance/punch/GetCheatAppList` 的请求。这些证明存在客户端安全信息采集能力，不证明某个指定小程序操作一定调用了它。

## 当前尚不能确认的判断依据

1. 考勤风险服务是否消费通知模块的同设备上报。
2. check_buddy_punch 实际使用的设备关联键、用户范围、租户范围、次数和时间窗口。
3. 手动小程序请求是否经过上述原生接口，是否使用自己的缓存和业务调用链。
4. 旧日志 fail_reason=4 的枚举定义。不能据此映射为“同设备多账号”。

后续可用隔离测试账号做单变量对照，并关联同轮客户端请求字段、服务端判定类型和租户考勤规则；若要确认比较算法，仍需要对应服务端规则说明或获授权的服务端代码。没有依据把未知环节补成已确认调用。

## 证据与复核范围

扫描了 63 个 DEX 的字符串表，对相关类的方法体、模型字段、调用点与网络配置做了定点反汇编；native 库仅做相关关键字搜索，不是完整 native 反编译。未进行 ART 运行、运行时调用跟踪或账号操作。方法与字节偏移、样本摘要等见 `FEISHU-8.6.9-DEVICE-ACCOUNT-EVIDENCE.json`。不提交原始 APK 或完整第三方反汇编代码。

官方接口配置来源：[larksuite/lark-openapi-mcp 的 attendance_v1.ts](https://github.com/larksuite/lark-openapi-mcp/blob/main/src/mcp-tool/tools/zh/gen-tools/zod/attendance_v1.ts)。相关配置可说明规则类别与处理方式，不能替代服务端算法证据。
