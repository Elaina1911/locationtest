# 当前签名用法（2026-12-13）

所有者要求将原签名文件以明文保存于signing/local-debug.keystore。build.sh默认使用该文件；别名locationlab、密钥库与私钥密码android。可通过SIGNING_KEYSTORE指定其他原文件。此变更取代以下历史文档中“仓库仅有加密备份”的说法。以下恢复步骤仍适用于历史加密备份。

# 构建与签名恢复

当前源码位于 `codex/miniapp-device-id-response` 分支；最新原签名安装包为 `releases/0.12.8-alpha/K70-LocationLab-0.12.8-alpha.apk`，此前 0.12.6 归档继续保留。构建与验证信息见 VALIDATION.json。源代码、测试、设备公开参数预设、构建脚本和版本验证记录均在仓库中。

## 恢复原签名密钥

仓库保存 `signing/local-debug.keystore.enc`、原签名公开证书和校验清单。解密口令文件单独交付，不在仓库中；该文件首行为随机解密口令，后面为说明。不要把它提交到 Git。

```bash
bash scripts/restore-signing-key.sh /绝对路径/locationtest-signing-recovery-0.12.6.txt
export SIGNING_KEYSTORE="$PWD/private-data/local-debug.keystore"
export SIGNING_ALIAS=locationlab
```

也可不传文件参数，按 OpenSSL 提示输入首行口令。恢复脚本校验原密钥 SHA-256，拒绝覆盖已有文件。输出目录由 `.gitignore` 排除。密钥库与私钥密码沿用原设置，见单独交付的恢复文件。

## 构建依赖

Android SDK Platform 36、Build Tools 36.0.0、Xposed API 82 JAR（只用于编译）、Java、Python 3、zip、OpenSSL。SDK 和第三方依赖不提交到 Git。可使用现有 ECJ 3.40.0 包装器，或带 jdk.compiler 的 JDK javac；本次使用 OpenJDK 21.0.13 生成 Java 8 字节码。

```bash
export ANDROID_SDK_ROOT=/绝对路径/android-sdk
export XPOSED_API_JAR=/绝对路径/xposed-api-82.jar
export JAVAC=/绝对路径/javac或ecj包装器
read -r -s -p '原密钥库密码: ' LAB_KS_PASS
echo
export LAB_KS_PASS
bash test.sh
bash build.sh
```

如果已安装的 Java 带 `jdk.compiler` 模块但没有独立 javac 命令，可将 JAVAC 设置为 `$PWD/scripts/javac-module.sh`。

缺少原密钥时 build.sh 失败，不生成新密钥。签名后的包在 dist/。具体 APK 摘要、原证书摘要及验证范围见 VALIDATION.json；备份文件摘要见 signing/BACKUP-MANIFEST.json。

设备原始报告和采集 App 的 Android ID 不提交；仓库中的预设只含已选公开参数。Android SDK、构建缓存及已交付旧 APK 不作重复存档。

