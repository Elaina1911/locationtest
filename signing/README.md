# 原签名备份

`local-debug.keystore.enc` 是原密钥的加密备份，不是新生成的签名密钥。`locationlab-certificate.der` 只有公开证书。校验值与加密参数见 `BACKUP-MANIFEST.json`。

恢复文件含单独保存的随机解密口令，不在 Git 中。恢复步骤见 [构建与恢复说明](../docs/BUILD-AND-RECOVERY.md)。
