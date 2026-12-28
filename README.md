# Superbook

本地优先的 Android 笔记应用。启动器与应用内名称均为 Superbook。包名 `app.superbook.notes`，最低 Android 8.0（API 26）。

## 功能

- 时间线、笔记本、编辑器
- 富文本待办、首行缩进、撤销/重做、自动保存
- 图片、视频、录音、签名、自由裁剪、文字扫描
- 每条笔记可单独选择纸张颜色，也可叠上相册背景图
- 编辑器内预览图片、视频和录音
- 搜索标题、正文和笔记本名称
- 置顶、回收站（30 天）
- 笔记提醒（日期时间、提前量、重复）、每日写作提醒、开机重排
- 倒数日与桌面小部件（点开对应的笔记或倒数日）
- 应用锁、加密笔记本
- 加密本地备份与冲突恢复（保存到你选择的位置）
- 局域网加密迁移（实时扫码，粘贴/手动连接为备用）

数据只保存在本机。本版本没有账号和云同步。

## 构建

```bash
./gradlew assembleDebug testDebugUnitTest
```

调试 APK：`app/build/outputs/apk/debug/app-debug.apk`

## 应用内更新

设置 → **软件更新** 会从 [GitHub Releases](https://github.com/zc3307511755/NOTbook/releases/latest) 检查新版本。发布时请：

1. 将 `versionCode` / `versionName` 提高到高于商店中的版本；
2. 在 Release 中附带 `.apk` 资源（建议文件名包含 `superbook`）；
3. 可选：在 Release 正文中写明 `versionCode: N`，便于与语义化版本并用。

未发布任何 Release 时，应用会提示暂无更新。Release 里没有 APK 时，会说明这个版本没有可安装包，不会把它当成已是最新。下载会跟随 GitHub 安装包跳转，并在失败时给出可读原因。下载完成后会检查安装包是否完整，再交给系统安装。安装未知应用需要系统授权。
