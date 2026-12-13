# 原签名文件

按仓库所有者2026-12-13明确要求，`local-debug.keystore` 以明文加入本私有仓库，来自本次上传原文件，SHA-256与BACKUP-MANIFEST.json中的原密钥一致。build.sh默认使用该文件，也可用SIGNING_KEYSTORE覆盖。

别名locationlab；密钥库和私钥密码均为android。证书SHA-256：1e8fe7079828e1d0538b4e9a61e30adb9e4cc94ca692f475dab5d3fecda97277。没有生成替代签名。

原有local-debug.keystore.enc保留为历史加密备份；它的恢复脚本和独立随机口令不影响当前明文文件的使用。公开证书不含私钥。
