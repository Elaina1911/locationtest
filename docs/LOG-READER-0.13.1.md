# 0.13.1：外部与私有 APM 日志查询

本版只改只读日志查询与呈现，不改定位、设备身份、安全检查或考勤请求。

## 读取范围

- Root：当前 Android 用户的外部 `Android/data/com.ss.android.lark` 与私有 `files/apm6`。用户0私有路径为 `/data/user/0/com.ss.android.lark/files/apm6`，同时接受 `/data/data/com.ss.android.lark/files/apm6` 别名，只选第一个存在的路径，避免重复读取；其他用户不回退到用户0。
- Vector：仅在控制端发起读取后，在飞书主进程读取外部目录和可读的私有 APM 目录。普通权限可能只能读取其中一路。
- 目录授权、文件导入：支持 TXT、LOG、ZIP；保留目录与来源，不扫描数据库、登录配置或聊天数据。
- 覆盖报告列出已读来源、不可读/不存在来源、时间范围、文件/事件数、重复、格式不符/截断数量。来源和事件名展示分别限100项、200类；原有64MiB总量、8MiB单文件、10000事件与32层目录限制继续适用。列表最多最近100条证据记录，省略数量在结构数据中记录。

## 格式与关联

`AttendanceLogDecoder` 支持旧 `_%line%_` JSON、APM `list[].data[]` 批次，以及 flush 二进制中的完整 timestamp/log_type JSON恢复。二进制恢复保留原字节偏移，仅声明恢复JSON，不声明已验证完整帧协议。坏UTF-8、越界、过深、截断候选和JSON尾部垃圾不视为成功记录；未知封装不会猜测解密。

旧格式按目录与 session 分组；APM按 app_id、tenant_id、user_id、biz_trace_id 分组。重复 debug UUID 或日志ID去重。查询卡片按账号作用域、考勤日、上下班类型、clock_in_no 区分；身份不足时保留为独立证据并标注，不跨账号猜测。独立证据条目数量不等于真实打卡次数。

明确区分：

| 证据 | 结果 |
|---|---|
| punch_success / 完整成功卡片 | 成功流程已记录 |
| server_clockin_success 与同 trace 流程 | 客户端服务端节点记录成功；不是完整业务回包 |
| getUserTask / getUserTaskList / getUserDetails / get_user_task_success 返回已打卡卡片 | 查询确认已打卡；操作过程缺失不会变成失败 |
| 仅 todayTask 缓存 | 缓存显示已打卡，仍待服务端查询确认 |
| 更新成功，没有更新后卡片 | 更新成功流程已记录，最终保存时间待查询；不拿更新前时间或事件时间充当保存时间 |
| request_success 含 risk_check_result | 风险回包；请求成功不等于打卡成功 |

查询与操作精确匹配时补充到同一条记录；旧快照、未知身份查询和更新历史可独立保留。开始/观测时间、查询时间、打卡时间文本分别展示；统一北京时间。不处理本包没有提供的秒数。

## 字段解释及边界

上传TPKG样本 SHA-256：`9411d853e6a5e3b5336e29ab692f000660c619613e2b0635e75e74e3bf62f58e`；common.js SHA-256：`b9e5f4f0993ee8b0ff72950fcfa8e501b645e2d81af11fc86df4de94f2546d10`。与仓库7.20.0证据一致，不证明当天运行的7.21.0代码与它相同。

卡片status枚举：0 INIT、1 NORMAL、2 NONEED、3 LATE、4 SERIOUS_LATE、5 EARLY、6 LACK、7 UNDER_APPROVAL、8 FIELD_NEED_APPROVAL、9 NEED_APPROVAL。NONEED标签采用punch_status.no_need，中性色；对应预检查返回Normal。status=2本身不证明“已打卡”，也不表示Root或环境风险；还须看卡片打卡时间与结果。未知状态保留数字、不判正常。迟到、早退、缺卡等作为考勤状态单独标记，不能当作提交失败或环境检测失败。对其他版本始终注明枚举仅依据7.20.0。

已知风险回包枚举继续沿用现有7.20.0静态证据，未知值不臆测。已有 is_cracked/is_emulator/is_debug 仅呈现为日志上报值，不是独立检测结论。网络或定位阶段失败保留事件名、API和代码，不能直接替代最终打卡结果。

缺失说明、身份不完整、更新后时间缺失、源目录未读到、格式不支持会显式显示。不会声称未知字段已经穷尽；系统/服务端没写入文件的内容不能从本地日志补造。用户清后台/关机导致缺失仍未证实。

## 验证

```bash
JSON_JAR=/absolute/path/json-20240303.jar bash test.sh
JSON_JAR=/absolute/path/json-20240303.jar bash tests/attendance-apm.sh \
 /absolute/path/attendance_minimal_logs.zip '/absolute/path/mjolnir_logs_cn(1).zip'
```

APM真实样本：4文件、1531事件、0解析错误，4条相关证据。13:31查询与流程合并；21:47为过程缺失的已打卡；22:31更新成功但不编造最终时间。旧样本：64文件、283事件、0解析错误；保留未知身份明细及历史证据，不按编号0混淆上下班。

27组508项JVM检查及42项含真实样本的APM回归通过。未执行真实手机的Root、SAF、Vector读取和UI验收。Android SDK36/Build Tools36.0.0/ECJ3.40.0构建到编译、DEX、对齐；已使用本次收到并核对的原密钥签名、验签及对齐通过。缺少原密钥时仍拒绝生成替代密钥。schema升到3，控制端拒绝旧Vector读取结果，要求重启加载新版。
