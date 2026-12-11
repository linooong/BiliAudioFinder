# BiliAudioFinder 云端 Android 构建准备

1. 把 `BiliAudioFinder` 文件夹**内部**所有文件上传到私有 GitHub 仓库根目录，包含隐藏的 `.github/workflows/build-apk.yml`。
2. Actions -> Build BiliAudioFinder APK -> Run workflow。
3. 无论成功失败，都从 Artifacts 下载 `BiliAudioFinder-build-log`。成功时额外下载 `BiliAudioFinder-debug-apk`。
4. 将 `build.log` 中首个 `error:`、`FAILURE: Build failed` 及上下文反馈，用于逐条修复。

预期构建：JDK17、Gradle8.9、Android SDK35、AGP8.7.3、WorkManager 2.12.0；关闭可选 LAME (`-PenableLame=false`)。

已完成本地检查：构建脚本存在，源码和 Manifest 存在，ZIP 完整性检查；未执行 Android 编译。当前容器缺少 Gradle/SDK，不能保证项目可一次编译通过。

注意：APK 是 debug 安装包；不包含 ARM64 LAME 原生编码器。云端构建不会自动完成真机安装验证。
