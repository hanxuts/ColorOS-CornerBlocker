# ColorOS-CornerBlocker

屏蔽 ColorOS 全屏应用底部两角拖动进入/调整悬浮窗的 LSPosed 模块。

## 功能

- 拦截 `com.android.wm.shell.windowdecor.FullscreenTaskIndicatorManager` 的底角触摸处理
- 禁止 `FullScreenCornerGuideTipManager` 创建底角引导气泡（`COUIToolTips`）
- 禁止 `FullscreenTaskImageView` 绘制底角弧线指示器
- 只作用于 `com.android.systemui`

## 实现

- LSPosed Modern Xposed API 102（`io.github.libxposed:api:102.0.0`，已内置 `libs/lsposed-api-102.jar`）
- 入口类：`com.y700.cornerblock.CornerBlockModule`
- 模块清单：`resources/META-INF/xposed/`
- 目标系统：ColorOS 17（Android 17）

## CI 与发布

- `.github/workflows/build-release.yml` 会在 `main` 分支 push/PR 时自动编译并上传 APK artifact
- 推送 `V*` 或 `v*` 格式的标签时自动创建 GitHub Release 并附上 APK 与 SHA-256
- 当前版本：`V1.0.0`（`AndroidManifest.xml` 中 `versionName=1.0.0`）
- 发布签名使用仓库 Secrets：`SIGNING_KEYSTORE_BASE64`、`SIGNING_KEYSTORE_PASSWORD`、`SIGNING_KEY_ALIAS`、`SIGNING_KEY_PASSWORD`（未配置时 workflow 会回退到临时调试签名）
- 推送标签示例：`git tag V1.0.0 && git push origin V1.0.0`

## 构建

需要 Android SDK 36、JDK 17、Android build-tools 35.0.0；LSPosed API 102 的 `classes.jar` 已放在 `libs/lsposed-api-102.jar`。

使用 `aapt2` 编译并链接资源，使用 `javac` 编译（Java 8 字节码），使用 `d8` 生成 `classes.dex`，然后用 `apksigner` 签名后安装到设备，并在 LSPosed 中启用模块、勾选 `com.android.systemui` 作用域。
