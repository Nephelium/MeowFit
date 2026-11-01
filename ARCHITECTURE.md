# MeowFit 架构说明

## 分层

- `ui/screens` 组合页面与输入；`ui/components` 提供像素组件、动态猫、循环进度条等复用组件。底部主导航使用 Material 圆角线性图标，只属于五个顶级页面，编辑/详情页保持全屏。
- `ui/theme/CalendarDisplayPreference` 保存本机日历指标可见性；界面按当前可见文字的实测宽度决定显示中文还是 emoji，不按机型硬编码。
- `ui/*ViewModel` 管理页面状态和协程，将批量记录以单次用例交给 Repository。
- `domain/CalendarDisplayPolicy` 是不依赖 Android UI 的日历显示规则，负责过滤偏好、禁止空选择和判断文字是否会溢出。
- `domain/nutrition` 是不依赖 Android UI 的营养换算规则，统一处理任意基准份量与 kJ/kcal。
- `data/Repository` 是记录写入边界，在 Room 事务中创建日记录、批量写入条目并重算汇总。
- `data/backup` 负责备份版本、ZIP 资源映射、输入限额、旧字段默认和事务恢复。
- `data/ai` 负责 OpenAI-compatible 协议和回应解析；聊天图片由 `AppImageStore` 限尺寸解码与持久化。

## 数据兼容

Room 当前版本为 18。17→18 添加 user_profile.medicationIds 与 daily_records.medicationSnapshot，使用现存药单固化旧打卡位置；后续按 ID 映射并保留每日快照。公开版旧库通过连续的 `MIGRATION_15_16`、`MIGRATION_16_17` 升级；后一段只对 `calorie_items` 添加可空营养标签快照，并新建 `food_templates`，不重建或删除旧表。

备份当前版本为 v7。输入按文件内容识别旧 JSON 或 ZIP；压缩包与解压总量上限均为 100 MiB，JSON 10 MiB，单张图片 20 MiB，导出采用相同限制。恢复采用“校验后合并”：同 ID 条目更新，其他本机记录保留；旧备份未包含的新用户字段优先保留当前设备值。API Key 不进入手动备份，`ai_prefs.xml` 也被排除在 Android 系统备份外。

## 分享图保护边界

首页长图与日历分享图仍由各自独立的 Bitmap 生成器渲染，不依赖屏幕 Compose 树。本次只收紧 FileProvider 到 `cache/camera` 和 `cache/images`；两类分享图仍使用 `cache/images` 与临时读权限。

## 验证

- 纯逻辑：`NutritionCalculatorTest`、`CalendarDisplayPolicyTest`。
- 数据库：`Migration16To17Test`，覆盖公开版 15→17 与 16→17，验证旧条目、旧对话、营养列和模板表。
- 手测重点：覆盖安装、v5 及更旧备份导入、营养换算、AI 图片对话、首页长图和日历分享；另检查窄屏/大字体日历指标、指标隐藏和底部导航五个入口。

## 2.1.0 状态和写入边界

- MedicationPolicy 负责 ID 重用和打卡映射；MedicationPresentation 统一首页、日历与分享中的每日药单。
- AiViewModel 使用请求代次、请求取消与消息互斥锁。清空历史后旧结果不得写入消息或待保存卡片；仅消费本次成功保存的卡片 ID。
- AiService 监听 SharedPreferences 变化；OkHttp awaitResponse 将协程取消传递到 HTTP Call。图片编码与检索在后台执行。
- AddEntryScreen 使用 SaveableStateHolder 隔离三个录入页；仅用户主动切换食物/运动时重置类型字段。提交使用冻结的输入快照；短暂数据库提交完成后再返回结果，避免页面退出时删除已提交的图片。
- BackupManager 对导出、恢复与清空操作加互斥锁；导出读取一致的数据库快照。恢复先完整校验，再暂存图片；文件提交与数据库事务失败时回滚，提交阶段不会被页面取消打断。
- LauncherIconManager 保持固定 alias/ID，先启用新入口再禁用其他入口；失败回退。资源原始 PNG 保持透明，XML 控制安全边距和主题色。

大型页面进一步拆分、周报流程整体迁移至独立 ViewModel 属于后续结构工作，本次只修改与已确认问题直接相关的路径。

## 2.1.1 趋势与提交规则

- `TrendChartPolicy` 将显示窗口与数据截止日期分开；季视图为截止日期向前推三个月，月与年保持完整日历坐标。
- `BodyWeightPolicy` 统一体重有限值及 20–400 kg 范围。Repository 拒绝无效输入，只有明确传入 null 才清空体重。
- `ChartSmoothingPolicy` 按 N 个日历日取平均，偶数窗口前侧多一天，边缘使用已有样本，保留插值标记。
- `WeeklyAnalysisPolicy` 以饮食与运动日期的并集判断两天门槛。
- `ProfileSetupScreen` 等待提交结果，失败保留表单；`MainViewModel.saveProfile` 在短暂非取消提交中返回结果。
- `WeeklyChatDelivery` 管理加载、草稿、请求和保存重试，由活动级 `AiViewModel` 按周持有。回复保存失败只重试该回复的持久化，Repository 按周、时间戳、角色与内容进行事务内幂等写入。重新分析先关闭旧周对话任务，阻止迟到回复重新写回；页面重入在无待保存内容时同步最新历史。未保存回复会保留在当前应用进程的内存中，强制结束进程前仍需完成保存。

## 2.1.2 备份与图片导入

- `BitmapUtils` 的仅读尺寸解码按 `outWidth/outHeight` 判断成功，不再把系统按设计返回的 null 当作失败；URI 图片导入恢复。
- `AutoBackupPolicy` 决定自动备份是否写入：没有用户数据一律跳过；`clearAllDataAndCache` 写入 `backup_prefs.auto_backup_suspended`，恢复成功或用户主动备份后解除。该偏好不参与系统备份。下载目录轮换保留 `MeowFit_AutoBackup_previous.zip`，并清理本应用遗留的 staging 项。重装后原文件名属于旧安装，MediaStore 会把新文件命名为 `MeowFit_AutoBackup (n).zip`；这些本次安装拥有的改名副本同样视为最新一份参与轮换，多余副本删除，旧安装的文件不受影响。
- 恢复先把输入写入 `files/backups` 临时文件，再逐条目流式解压到同分区暂存目录；合并后删除未被任何记录引用的恢复图片，以及同 ID 条目替换下来的本机旧图。备份未带图片时保留本机仍存在的条目图片。只含条目的日期以 IGNORE 补建日记录，不覆盖已有体重、饮水和睡眠。
- 对话判重在同一范围（全局或某一周）内按时间、角色和原文比较；恢复时跳过空白对话，校验不再因空白内容拒绝整份备份。`WeeklyChatDelivery` 与 `AiService.sendPlainChat` 拒绝空白回复。
- `DailyTotals` 是每日汇总的唯一计算口径，Repository 与恢复共用；净热量由未取整的摄入和消耗相减后取整。
- `WeeklyAnalysisPolicy.automaticRange` 限定分析页自动补生成为上一个完整周；范围生成仍由用户手动触发。
- `MedicationPolicy.overdue` 用同一份药单的时间与打卡状态计算服药提醒。
