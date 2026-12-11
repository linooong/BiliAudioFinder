# 网页云端构建 APK（GitHub Actions）

1. 将 BiliAudioFinder 文件夹内部所有文件上传到你自己的 GitHub 仓库根目录（建议私有仓库）。
2. 进入 GitHub 仓库 Actions > Build BiliAudioFinder APK > Run workflow。
3. 查看 Build debug APK 日志。如果编译失败，按具体 Java/Gradle 错误修复后重新运行。
4. 成功后在该次 Actions 运行页 Artifacts 下载 BiliAudioFinder-debug-apk.zip，解压得到 app-debug.apk。

重要：此工作流只尝试构建 **debug APK**，默认 `enableLame=false`，因此不包含 ARM64 MP3 编码器。当前源码此前未在 Android SDK 环境编译，工作流可能暴露编译错误；不能保证一次成功。不能绕过会员、付费或 DRM。

不应将仓库访问令牌、签名密钥或账号密码上传到第三方在线 APK 转换网站。GitHub Actions 在你自己的仓库执行更便于查看日志和控制源码。
