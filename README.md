# Superbook

本地优先的 Android 笔记应用。启动器与应用内名称均为 Superbook。包名 `app.superbook.notes`，最低 Android 8.0（API 26）。

## 功能

- 时间线、笔记本、编辑器
- 富文本待办、首行缩进、撤销/重做、自动保存
- 图片、视频、录音、签名、自由裁剪、文字扫描
- 编辑器内预览图片、视频和录音
- 搜索标题、正文和笔记本名称
- 置顶、回收站（30 天）
- 笔记提醒（日期时间、提前量、重复）、每日写作提醒、开机重排
- 倒数日与桌面小部件
- 应用锁、加密笔记本
- 加密本地备份与冲突恢复
- 局域网加密迁移（实时扫码，粘贴/手动连接为备用）

数据只保存在本机。本版本没有账号和云同步。

## 构建

```bash
./gradlew assembleDebug testDebugUnitTest
```

调试 APK：`app/build/outputs/apk/debug/app-debug.apk`
