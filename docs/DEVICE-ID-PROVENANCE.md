# 飞书 8.5.4 小程序 deviceID 来源追踪

## 结论和适用范围

分析对象为本次上传的 base.apk：com.ss.android.lark，versionName 8.5.4，versionCode 8050450；SHA-256 为 3a78b000d0d8f710edf8fa60eed4482eaaebe332d10356cdbbea08d975121344。它与旧 README 中另一个同版本样本的文件摘要不同，因此本记录只针对本次上传样本。

客户端静态链条已追到：小程序最终字符串由宿主 DID 派生；宿主 DID 有 Passport 缓存和 AppLog 注册响应来源。尚不能把任务简化为“修改某一个系统字段，就能稳定得到指定的旧小程序 ID”。服务端如何根据注册输入分配、恢复或复用 DID，不在 APK 的客户端代码中得到证明。

本次只读取本地 APK 和既有日志，没有向注册端点发送请求，没有修改系统设置、设备绑定、账号数据或模块实现。原始 APK、日志和用户真实标识不提交仓库。

## 1. 最终哈希的确切输入

classes51.dex：
com.ss.android.lark.utils.x.a(String): String

该方法的指令顺序为：

| 代码单元偏移 | 动作 |
| --- | --- |
| 0x000e–0x0019 | 组装字符串：littleapp + 输入 DID |
| 0x001a–0x001f | 获取 SHA-256 MessageDigest |
| 0x0020–0x0024 | 对上述字符串执行 getBytes() 并调用 update(byte[]) |
| 0x0027–0x002b | 对原 DID 执行 getBytes()，传给 digest(byte[]) |
| 0x0034–0x0052 | 逐字节生成补零的小写十六进制结果 |

digest(byte[]) 会把传入字节继续加入已 update 的摘要输入。因此，对普通 ASCII DID，该结果等价于：

```text
hex_lower(SHA256(bytes("littleapp" + DID + DID)))
```

不是仅计算一次 littleapp + DID。原方法使用 String.getBytes() 默认字符集；这里没有额外的 appId、型号、Android ID 或时间戳参数。输入空时返回空字符串；摘要算法异常时可能返回 null。

已用虚构 DID 检查“分两次更新摘要”和“一次性拼接两份 DID”的数值结果一致。该检查验证摘要语义，不等于在 ART 上执行原 APK。

## 2. 两条小程序调用链

### 旧插件

classes28.dex 的 GetDeviceIdPlugin 调用 IPassportApi.getDeviceId(Context, IGetDataCallback)。

GetDeviceIdPlugin$1.onSuccess(DeviceId) 取 DeviceId.getDeviceId()，调用上述 x.a(String)，再写入其 LarkApiGetDeviceIdCtrlResponse.mDeviceId 并交付回调。

### OpenAPI / 跨进程入口

静态引用链已确认：

1. LarkApiGetDeviceIdCtrlPlugin.getDeviceID 调用 ExtensionWrapper.getDeviceId。
2. MiniAppImpl 对应实现 bh5.c.getDeviceId 调用 uj5.c.k，发送 lark_get_deviceId。
3. com.ss.android.lark.openplatform.openapi.api.hostbridge.async.c 处理这个消息，通过 iu6.g.e 获取宿主标识。
4. LittleAppDependencyImpl.e(iu6.g$f) 调用 IPassportApi.getDeviceId。
5. LittleAppDependencyImpl$2.onSuccess(DeviceId) 取宿主 DID，调用同一个 x.a(String)。
6. 结果经跨进程 device_id 字段返回，再写入 OpenAPI 响应的 mDeviceId。

此处证明代码中存在该调用链；尚未用运行轨迹确认目标考勤小程序当时选择的入口、是否读取缓存或其他接口。

## 3. 宿主 DID 的读取与缓存

PassportApiImpl.getDeviceId / getDeviceIdFromLocal 通过 q67.d 设备服务读取。DeviceIdServiceWrapper 构造时依据 useUniversalDIDService 选择服务；该标志来自 deviceid.b.d() 返回的 AtomicBoolean，而不是本次静态分析能确定的运行时常量。

| 分支 | 读取点 | 存储标识 | 已确认行为 |
| --- | --- | --- | --- |
| 旧设备服务 | DeviceIdService.C()、s()、v() | all_device_id_list | 加载单元到 DID 的映射；通过 getUserUnit() 选择当前单元 |
| 统一设备服务 | UniversalDeviceIdService.l() | key_universal_device_id | 先读内存字段 a；不可用时从 PassportKVStorage 读取 |
| 统一 IID | UniversalDeviceIdService.r(String) | key_universal_install_id | 与 DID 分开保存 |

两种服务都会向 AppLogProxy 注册设备 ID 监听器。统一服务的监听回调把新的 DID/IID 交给 n(String,String)，再由 q(String)、r(String) 更新内存和持久存储。旧服务还处理单元、域名和迁移映射。

这些是应用注册状态和缓存，不是 Android 系统设置项。仅修改系统参数时，既有 Passport 缓存可以继续返回原 DID。

## 4. AppLog 的注册响应

AppLogProxyImplToB 使用 AppLog.newInstance() 创建 vn.b。

读取链：

```text
AppLogProxyImplToB.getDid()
  → vn.b.getDid()
  → ko.i.p()
  → 内部 header 的 device_id
```

注册处理位于 classes47.dex 的 eo.i：

- l(JSONObject) 调用 m(JSONObject)，取得注册响应 JSON。
- l 在 0x0144–0x0163 分别从返回 JSON 读取 device_id、install_id、ssid、bd_did。
- 0x0172 将这些结果交给 ko.i.R(...)。
- ko.i.R 在验证和更新分支中把 device_id 写入 header，并交给 DeviceParamsProvider 保存；install_id 等字段另外保存。
- m(JSONObject) 通过注册请求地址及 qo.a.p(...) 执行请求，失败路径记录 Request to register server failed。

因此，已经确认客户端使用注册响应中的 device_id；没有从客户端静态代码确认“服务端只根据 Android ID 计算 DID”，也没有取得服务端分配算法。不能据此承诺复制某组系统字段会恢复同一个 DID。

## 5. 系统信息确实出现在哪里

DeviceRegisterParameterFactory 创建 com.bytedance.applog.util.f（DeviceParamsProvider）。

| 标识 | 已观察到的来源 | 与目标 64 位值的关系 |
| --- | --- | --- |
| openudid | getOpenUdid() 可经 util.k.e(Context) 读取 Android ID；有配置门控、静态缓存、持久化与随机回退分支 | 注册相关输入之一，不是最终小程序 ID |
| Android ID | util.k$a.load() 使用 android_id，最终可调用 Settings.Secure.getString | 系统层来源已确认；实际读取和配置分支仍需运行验证 |
| clientudid | util.f.b() 读取本地记录，缺失时 UUID.randomUUID()，并保存 | 应用生成并持久化，不是纯硬件属性 |
| 宿主 DID | 注册响应 device_id、SDK header、Passport 缓存 | 最终哈希使用的上游值 |
| 小程序 deviceID | x.a(DID) | 最终 64 位十六进制字符串 |

Android 官方文档另说明，Android 8.0 及以上 Android ID 按应用签名密钥、用户和设备的组合隔离。因此另一个采集 App 显示的 Android ID，不能直接当作飞书实际读到的值。

官方依据：
https://developer.android.com/reference/android/provider/Settings.Secure#ANDROID_ID
https://developer.android.com/about/versions/oreo/android-8.0-changes#privacy-all

本次没有逐项证明注册流程实际启用了哪些硬件/广告标识，也没有把“代码包含读取函数”当作“测试机此次注册已经读取”。

## 6. 与用户指定值的对应验证

上传日志包含目标小程序 device_id，但没有取得能与它完成上述公式匹配的原始 DID。本次仅对日志中已经出现的 581 个 10–20 位数字候选离线计算该公式，没有匹配；没有扩展枚举或请求网络。

这不能反证该公式不适用，也不能证明日志没有其他格式的 DID。当前准确状态是：代码中的生成路径已确认，但用户指定的那一个最终值与具体宿主 DID 尚未一一对应。

## 7. 下一步运行验收应观察什么

在隔离测试机上先观察同一次调用的：

- DeviceIdServiceWrapper 实际选择的服务分支；
- 当前用户单元（旧分支适用）与 getDeviceIdFromLocal() 结果；
- 原小程序成功回调的宿主 DID 和最终哈希，是否符合上述公式；
- 已有 DID 缓存时，只改变一项系统输入，宿主 DID 与最终结果是否保持；
- 使用可丢弃的独立测试安装进行首次注册时，同一项输入变化是否影响注册响应。

先做只读观察和单变量对照；不要清除现用账号数据或把缓存恢复与系统参数变化混成一次实验。具体设备操作尚未执行，也没有实现或宣称系统层身份替换。

若目的是系统层环境一致性测试，应记录注册输入与返回状态的关系；若目的是精确复现某个已存在的 64 位值，单靠该摘要不能反推出可写入的系统参数。
