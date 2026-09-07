# MeowFit 2.1.0 验证记录

## 交付内容

- 版本 2.1.0，versionCode 18，Room 18，备份 v7。
- 安装包 MeowFit-v2.1.0.apk，23,467,908 字节；沿用项目现有 Android Debug 签名，APK Signature Scheme v2 验证通过。
- SHA-256：`EB67122A5626B6D600CE5577E2F3ACB1C5DB619FA0E1A3981E317A9760AE7962`。

## 已执行的检查

| 检查 | 结果 |
| --- | --- |
| assembleDebug / assembleDebugAndroidTest | 通过 |
| JUnit，scripts/Test-Local.ps1 | 35 项通过 |
| AndroidJUnitRunner，scripts/Test-Device.ps1 | 15 项通过 |
| 深色设置和图标截图检查 | 2 项通过，并人工查看浅色/深色截图 |
| lintDebug | 0 错误、20 警告；主要为依赖更新、未使用资源及资源限定符提示 |
| APK 安装 / 主界面启动 | Android 16 API 36.1 模拟器通过 |
| APK 签名、版本与哈希 | 通过 |
| git diff --check | 通过 |

设备回归覆盖：17→18 的完整 Room schema 校验；既有 15→17/16→17 迁移；药品删除和改时后的历史映射；睡眠目标不被资料保存覆盖；无效批次原子拒绝；旧 JSON 导入、ZIP 重复恢复、缺图拒绝、无效日期回滚；提示词恢复后热更新；AI 清空后迟到回复被拒绝；手动录入跨标签页和状态重建；五种图标逐一切换并保持唯一启动入口。

图片、设备输出与构建日志保留在 app/build/verification、app/build/instrumentation-results.log 等构建目录中，不进入 Git。

## 验证环境及限制

- Gradle 8.5、现有 Android Studio JBR、Android SDK；测试使用只读启动的模拟器，不改连接的真机，不调用真实收费 AI API。
- 本机中文项目路径使 Gradle testDebugUnitTest 的工作进程无法加载测试类。Test-Local.ps1 使用相同编译产物与运行依赖，改用相对项目路径直接执行 JUnit；没有跳过失败的业务测试。
- connectedDebugAndroidTest 的 UTP gRPC 监听器在本机无法启动；Test-Device.ps1 直接安装 APK 并调用 AndroidJUnitRunner，检查测试输出中的实际通过结果。
- 旧 Espresso 在 Android 16 上调用已移除的 InputManager.getInstance。测试依赖更新为 Espresso 3.7.0 / AndroidX JUnit 1.3.0；依据 [AndroidX Test 官方发布说明](https://developer.android.com/jetpack/androidx/releases/test#espresso-3.7.0)。
- 旧 JSON 本身不携带图片；跨设备图片恢复使用 ZIP。升级只能固化升级时仍可解释的旧药单关系，不能推断升级前已经删除或错配的历史药品。
- 未进行厂商桌面真机测试或真实远程 AI 服务调用；首页与日历分享继续使用原有渲染器，本次只接入统一药品快照读取。
