# BiliAudioFinder 重建版 + HTTP Range / ETag 校验

注意：旧 V9 压缩包没有保存在当前执行环境，故本项目是根据对话中已知代码重建的可编辑 Android Studio 工程，**不是原 V9 的完整恢复**。包含公开 BV 元数据查询、HTTPS 直链下载、SQLite 任务记录、暂停/恢复/取消、Range/ETag 响应校验。旧版 DASH 合并、MP3 LAME JNI 等功能未在此重建版中恢复，不能声称已经完整合并 V9 所有功能。

新增 `HttpRangeValidator.java`，`ResumableDownloads.java` 调用其 `decide()`，在写入前判定 HTTP 200/206/416 和资源标识。测试文件 `HttpRangeValidatorTest.java` 可使用普通 JDK 编译测试。

此项目尚未经过 Android SDK/Gradle 编译、安装或真机测试。当前下载引擎仍需强化：重定向安全、206 响应的完整字节计数、416 的安全恢复、线程和数据库生命周期、目标音频格式与哈希校验。只下载有权保存的资源。

## 本轮恢复的 DASH 功能
- BV 公开元数据（含 CID）查询；公开播放接口音轨列表（可能因服务端权限返回空）。
- 可点击公开音轨候选 URL 提交到已有 Range/ETag 下载引擎。签名 URL 过期、鉴权限制或防盗链可能导致失败。
- Android MediaExtractor/MediaMuxer 将本地未加密、设备支持的音轨转封装为 M4A（不是 MP3）。
- `FragmentedMp4` 将本地 `init.mp4` 和 `seg_001.m4s`、`seg_002.m4s` 等顺序拼接成 MP4。仅支持同一 representation、完整且正确排序的未加密 fMP4 片段；不解析 MPD 时间线或 CENC 深层结构。
- `tests/samples` 含 FFmpeg 生成的 3 秒 AAC/fMP4 格式测试素材，不是 B站真实网络样本。

## 仍未完成
- 未进行 Android 编译或真机测试；无法保证公开接口稳定或兼容实际 B站 DASH 资源。
- 下载器保存的扩展名为 `.audio`，因此“最近 MP4/M4S 转封装”按钮不会自动选中该类下载文件，需后续增加媒体识别与重命名功能。
- DASH 候选按钮目前放在任务列表中，会在任务刷新时消失，需要后续将候选列表独立出来。
- MP3/LAME 原生库未集成；不提供付费、会员或 DRM 绕过。

## V12 增补（源码开发版）
- `AudioFileTypes` 根据 URL 扩展名选择文件后缀，读取文件头识别 MP4/fMP4、MP3、WAV、FLAC、OGG 等；下载后 M4A 转封装入口改为按文件头选择，不再只依赖后缀。
- DASH 候选音轨使用独立 `candidates` 容器，下载任务刷新不再删除候选按钮。
- `MpdTimeline` 支持**静态 MPD 的 SegmentTemplate + SegmentTimeline 子集**：`$RepresentationID$`、`$Number$`、`$Time$`、S 元素 t/d/r 非负重复。XML 外部实体禁用。尚未接入 MPD 网络下载/分片下载队列，也不支持完整 MPEG-DASH 标准：动态 MPD、SegmentBase、SegmentList、r=-1、Period 跨越、音视频自适应选择、带格式化宽度的模板变量均未实现。
- `Mp3Encoder.java` + `mp3_jni.c` + `CMakeLists.txt`：增加 ARM64 LAME JNI 编码接口源码及可选构建配置；**没有实际 LAME ARM64 静态库，也没有 Android PCM 解码至 MP3 的完整调用流程**。手机端 MP3 转码仍不可用。
- 测试：普通 Java MPD 时间线与 XXE 拒绝测试通过；原有 fMP4 本地拼接样本通过。Android SDK/NDK、Gradle 及真机不可用，未编译 APK。

## V13 新增与限制
- `MpdBatchDownloader` 已连接 `MpdTimeline`：下载静态 MPD 的初始化段及有序媒体段，每段最多重试3次，按段数/累计字节回报进度，然后调用 `FragmentedMp4.assemble`。
- 目前按顺序串行下载，未实现跨应用重启的持久化分段任务、分片 HTTP Range 续传、可靠的片段哈希校验或 MPD 全规格兼容。重复运行时可能重新下载到新目录。服务器响应 200、完整内容长度才保存。
- `Mp3Transcoder` 已接入 `MediaExtractor -> MediaCodec PCM16 -> Mp3Encoder JNI -> MP3`，仅支持输出 8-48kHz、1/2 声道、PCM16，不支持重采样。手机端入口仅在原生库可用时执行。
- `native/build-lame-android.sh` 提供 Android ARM64 交叉编译命令，但当前环境缺少 NDK/LAME 源码，**没有实际编译 libmp3lame.a、JNI so 或 APK**。JNI/转码仍未真机验证。
- 只对有权保存的、未加密资源使用。不得绕过会员、付费或 DRM。
