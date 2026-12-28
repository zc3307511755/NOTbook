# 超级本 Superbook

本地优先的 Android 笔记应用。包名 `app.superbook.notes`，最低 Android 8.0（API 26）。

## 功能

- 时间线、笔记本、编辑器
- 富文本待办、首行缩进、撤销/重做、自动保存
- 图片、视频、录音、签名、裁剪、文字扫描
- 搜索标题、正文和笔记本名称
- 置顶、回收站（30 天）
- 笔记提醒、每日写作提醒、开机重排
- 倒数日与桌面小部件
- 应用锁、加密笔记本
- 加密本地备份与冲突恢复
- 局域网加密迁移

数据只保存在本机。本版本没有账号和云同步。

## 构建

```bash
./gradlew assembleDebug testDebugUnitTest
```

调试 APK：`app/build/outputs/apk/debug/app-debug.apk`
