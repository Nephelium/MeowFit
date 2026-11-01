# 2.1.1 的 19 条 Lint 警告核查

## 范围与处理方案

按原始报告逐条核查，先固定分享图与五款启动图标的回归样例，再修改。修改包含局部资源、冗余代码、原始类型状态、可兼容的项目依赖，以及回归中复现的图片导入问题。不切换 Kotlin/Compose/AGP 工具链，不提高目标 SDK，不覆盖已发布的 2.1.1 安装包。

| 原始警告 | 数量 | 判断与处理 |
| --- | ---: | --- |
| 未使用资源 | 9 | 7 个模板颜色、1 个模板字符串及 1 张旧图标。移除无引用的 XML 定义，旧图标移到 images 保留原文件内容，不再打包。 |
| 可升级依赖 | 5 | 核对官方发布说明及 AAR 要求。Activity 1.9.3 支持 compileSdk 34；Gson 2.15.0 为 Java 依赖。两者升级后执行回归。Core 1.17 要求 Kotlin 2.0，Coroutines 1.10 使用 Kotlin 2.1，Coil 2.7 使用 Kotlin 2.0 和更新的 Compose，保留现有版本并记录后续升级范围。 |
| 冗余版本判断及资源目录 | 2 | 最低 Android 版本为 API 26，可直接使用 API 23 的 StaticLayout.Builder。基础 adaptive-icon XML 移至 mipmap-anydpi，资源名称保持原样。 |
| 目标 Android 版本较旧 | 1 | 当前 targetSdk 34，运行于更新系统时采用兼容行为。升到 35/36 会改变边到边布局等行为，应作为新系统适配单独验证，本次保留。 |
| 主题图标声明 | 1 | 已有 v33 单色图层。基础声明补充相同图层，避免默认入口的静态检查缺项；旧系统的 AdaptiveIconDrawable 忽略未知子标签。 |
| 位图资源目录 | 1 | 无引用旧图标移到 images 后一并解决。 |

报告另有 2 条信息提示：Float、Long 状态装箱，可改用原始类型状态实现。

## 来源

- [Activity 1.9.3](https://developer.android.com/jetpack/androidx/releases/activity#1.9.3)：修复返回回调禁用后仍触发的问题；本机 AAR 元数据 minCompileSdk=34。
- [Gson 发布记录](https://github.com/google/gson/releases/tag/gson-parent-2.15.0)：核对 JSON 行为变化，应用备份及 AI 解析以回归结果为准。
- [Core 1.17](https://developer.android.com/jetpack/androidx/releases/core#1.17.0)、[Coroutines 1.10](https://github.com/Kotlin/kotlinx.coroutines/releases/tag/1.10.0)、[Coil 2.7 构建版本](https://github.com/coil-kt/coil/blob/2.7.0/gradle/libs.versions.toml)。
- [Android 15 的目标版本行为变化](https://developer.android.com/about/versions/15/behavior-changes-15)。
- [自适应图标定义](https://developer.android.com/develop/ui/compose/system/icon_design_adaptive)、[Android 8 图标解析源码](https://github.com/aosp-mirror/platform_frameworks_base/blob/android-8.0.0_r1/graphics/java/android/graphics/drawable/AdaptiveIconDrawable.java#L426-L433)。

## 原始 19 条的逐项记录

| 序号 | 对象 | 使用影响与本次处理 |
| ---: | --- | --- |
| 1 | targetSdk 34 | 更新系统采用兼容行为。保留，后续单独完成 35/36 的系统行为适配。 |
| 2 | Core KTX 1.12.0 | 新版本提示。未提升到要求 Kotlin 2 的主线，Activity 升级后实际依赖解析为 1.13.0。 |
| 3 | Activity Compose 1.8.1 | 相关新版本有返回处理修复；已升至兼容 compileSdk 34 的 1.9.3。最新 1.13 仍有升级提示。 |
| 4 | Coroutines Android 1.7.3 | 新版本提示。1.10 主线使用 Kotlin 2.1，留待工具链联合升级。 |
| 5 | Gson 2.10.1 | 已升至 2.15.0，备份及 AI JSON 兼容性以回归结果核对。 |
| 6 | Coil Compose 2.5.0 | 新版本提示。2.7 使用 Kotlin 2 和 Compose 1.6.8，留待联合升级。 |
| 7 | StaticLayout 的 API 23 条件分支 | minSdk 已为 26，旧分支不可达；已移除。 |
| 8 | mipmap-anydpi-v26 目录 | 5 个基础 XML 已移入 mipmap-anydpi，空目录移到本次构建归档，不丢弃文件。 |
| 9 | 旧 app_icon.png 未引用 | 原件移至 images/legacy-app-icon.png，438,481 字节，SHA-256 保持 3F417625C27582337BF8B46C468111FDD656463B65F0FD1212F6F0F4E7497D8C。 |
| 10 | purple_200 | 无代码或 XML 引用，移除模板定义。 |
| 11 | purple_500 | 无代码或 XML 引用，移除模板定义。 |
| 12 | purple_700 | 无代码或 XML 引用，移除模板定义。 |
| 13 | teal_200 | 无代码或 XML 引用，移除模板定义。 |
| 14 | teal_700 | 无代码或 XML 引用，移除模板定义。 |
| 15 | black | 项目颜色定义无引用，移除；不影响 android:color/black。 |
| 16 | white | 项目颜色定义无引用，移除；不影响 android:color/white。 |
| 17 | action_settings | 模板字符串无引用，移除。 |
| 18 | 默认启动图标缺 monochrome | 原 v33 已有主题图层。本次基础定义补齐同一图层，五款图标一并统一；渲染对比检查实际外观。 |
| 19 | 旧 PNG 放在 drawable | 与第 9 项合并处理，不再作为资源参与 APK 打包。 |

## 联网检查补充发现

原始报告使用已缓存的可升级版本信息。联网重新检查后，新增列出 Lifecycle、Room 四项依赖、Navigation、ExifInterface 的升级提示，共 7 条；这是检查信息更新，并非本次代码新增 7 个运行故障。

其中 ExifInterface 的确复现了显示问题：在带合法 0xFF 填充标记的 JPEG 中，1.3.7 未读出 90° 旋转，BitmapUtils 从文件解码得到 80×40，而正确结果应为 40×80。[1.4.2 发布说明](https://developer.android.com/jetpack/androidx/releases/exifinterface#1.4.2) 明确修复该格式解析，故一并升级，并增加文件路径、URI、普通旋转及镜像回归。

Room 2.7 起要求 Kotlin 2，[官方说明](https://developer.android.com/jetpack/androidx/releases/room#2.7.0) 已核对。其 runtime、ktx、compiler、testing 四条应成组升级，不能把它们视作四个独立故障。Lifecycle 与 Navigation 将与该组 Kotlin/Compose 工具链统一评估。

图片回归另外发现 `BitmapUtils` 的 URI 解码逻辑存在提前返回：`inJustDecodeBounds=true` 时，系统按设计返回 null，但仍填充图片尺寸。旧代码在这个正常返回上使用 Elvis 提前退出，导致调用该入口的自定义图标、记录图片等导入失败。本次改为检查输入流及 `outWidth/outHeight`，随后继续采样解码，保留无效图片返回 null 的行为。依据为 [BitmapFactory.Options 官方说明](https://developer.android.com/reference/android/graphics/BitmapFactory.Options#inJustDecodeBounds)。新增回归同时覆盖文件路径、file URI、FileProvider content URI，以及普通图片、90° 旋转、水平镜像与合法 JPEG 填充标记。

## 当前保留的升级提示

| 对象 | 当前声明版本 | 联网报告建议版本 | 数量 |
| --- | --- | --- | ---: |
| Core KTX | 1.12.0，实际解析 1.13.0 | 1.19.1 | 1 |
| Lifecycle Runtime KTX | 2.6.2 | 2.11.0 | 1 |
| Activity Compose | 1.9.3 | 1.13.0 | 1 |
| Room runtime、ktx、compiler、testing | 2.6.1 | 2.8.5 | 4 |
| Navigation Compose | 2.7.5 | 2.10.2 | 1 |
| Coroutines Android | 1.7.3 | 1.10.2 | 1 |
| Coil Compose | 2.5.0 | 2.7.0 | 1 |
| targetSdk | 34 | 更新系统目标版本 | 1 |

上述 10 条依赖提示表示有更新版本，不能单凭该提示认定存在漏洞或使用故障。跨到新的 Kotlin/Compose/AGP 和 Android 目标版本，需联合进行兼容适配；本次未添加 suppress 或 Lint baseline 来隐藏提示。[Navigation 的工具链要求](https://developer.android.com/jetpack/androidx/releases/navigation) 亦纳入后续升级评估。

## 验证结果

使用现有 Gradle 8.10.2 和 Android Studio JBR，在本次单独启动的 Android 36.1 只读模拟器 `emulator-5586` 上验证。未操作其他模拟器或真机，未调用真实 AI 服务。

| 检查 | 结果 |
| --- | --- |
| `exportDebugTestRuntime`、`assembleDebug`、`assembleDebugAndroidTest`、`lintDebug` | 构建通过，Lint 为 0 错误、11 警告、0 信息提示 |
| `scripts/Test-Local.ps1` | 61 项通过 |
| `scripts/Test-Device.ps1 -Serial emulator-5586` | 32 项通过，包含既有迁移、备份、趋势窗口及五项修复回归 |
| 最终测试 APK 的图片及严格像素回归 | 4 项通过：2 项图片路径/URI/方向测试，以及 2 项日历/图标测试 |
| 逐像素对照 | 4 份日历导出加 5 款图标，共 9 份 PNG，与修改前的 SHA-256 完全相同 |
| 最终测试 APK 的深色模式图标/设置测试 | 3 项通过；已查看浅深色截图 |
| 最终 APK 安装及冷启动 | 安装成功，已安装 `base.apk` 与交付测试包 SHA-256 一致，`LaunchState: COLD`、`Status: ok` |
| APK 签名及 zipalign | v2/v3 验签通过，沿用已有 Debug 证书；对齐检查通过 |
| `git diff --check` | 通过 |

原报告中的 13 条资源、冗余代码及图标声明警告已全部处理，另有 2 条状态装箱信息已处理。Activity、Gson、ExifInterface 分别升级至 1.9.3、2.15.0、1.4.2；原报告与联网新报告的版本提示范围不同，最终数量以保留表为准。

### 本地交付测试包

- 文件：项目上级目录 `MeowFit-v2.1.1-lint-review.apk`，22,980,003 字节。仅作为本次修复测试包，仍为 versionName 2.1.1 / versionCode 19。
- SHA-256：`745D1AEDE3AA5ECE44ABEFC1C8A415286D01534FBF0B57F7DF1B21CEBAEED37A`。
- 证书 SHA-256：`2d49cff6ca6560e844e443ab93b3c2e2764876d80e95a6e06287fbacdc3d0863`。
- 构建产物先通过 zipalign 重新布局，消除增量打包留下的 ZIP 空隙，再用既有 Debug 证书签名。已逐项核对 128 个非 META-INF 条目的 SHA-256，应用逻辑及资源内容与回归使用的构建产物一致。
- 已发布的 `MeowFit-v2.1.1.apk` 原文件未替换，SHA-256 仍为 `B565CD9886CC23446EC7C4D6FDCFF9FF2DE92AEC0FF70D6C35E40D6C1437FB1C`。本次源码修复尚未提交或上传 GitHub。
- Room 18、备份 v7、targetSdk 34 保持原版本。未执行厂商真机、长期运行或实际远程 AI 调用验证。

### 可复查证据

- 原始及最终 Lint：`app/build/verification/lint-before-20261025.txt/.xml`、`lint-after-20261025.txt/.xml`。
- 构建与 JVM：`app/build/lint-maintenance-final-build.log`、`app/build/verification/lint-final-junit.log`。
- Android 完整回归：`app/build/instrumentation-results.log`。
- 最终 APK 图片/像素回归：`app/build/lint-maintenance-pixel-results.log`。
- 原版 EXIF 缺陷复现：`app/build/lint-exif-before-results.log`，预期 40×80、实际 80×40；该日志记录修改前的失败样例，修复结果以上述最终回归为准。
- 深色回归与冷启动：`app/build/lint-dark-ui-results.log`、`app/build/lint-review-cold-start.log`。
- APK 条目核对：`app/build/verification/lint-apk-content-verification.log`。
- 修改前后 PNG、尺寸及哈希：`app/build/verification/lint-pixels/`，本机已再次核对 9 对 PNG 的 SHA-256。
- 浅深色截图：`app/build/verification/lint-icon-picker-{light,dark}.png`、`lint-settings-{light,dark}.png`。

构建日志、截图与安装包均为本地交付证据，不纳入源码版本控制。
