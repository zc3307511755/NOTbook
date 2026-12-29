# Superbook

本地优先的 Android 笔记应用。启动器与应用内名称均为 Superbook。包名 `app.superbook.notes`，最低 Android 8.0（API 26）。

## 功能

- 时间线、笔记本、编辑器
- 富文本待办、首行缩进、撤销/重做、自动保存
- 图片、视频、录音、签名、自由裁剪、文字扫描
- 每条笔记可单独选择纸张颜色，也可叠上相册背景图
- 设置里可把相册照片设为整个应用的背景，也可恢复默认背景
- 编辑器内预览图片、视频和录音
- 搜索标题、正文和笔记本名称
- 置顶、回收站（30 天）
- 笔记提醒（日期时间、提前量、重复）、每日写作提醒、开机重排
- 倒数日与桌面小部件（点开对应的笔记或倒数日）
- 应用锁、加密笔记本
- 加密本地备份与冲突恢复（保存到你选择的位置）
- 局域网加密迁移（实时扫码，粘贴/手动连接为备用）
- 设置中检查 GitHub Releases 并安装更新
- 启动时显示约 2 秒的黑白标志动画，轻点可跳过
- 可选的邮箱账号登录、注册、退出，以及本机保存的登录状态

笔记仍只保存在本机。本版本可以登录账号，但还没有云同步，也不会上传笔记正文或附件。不登录也可以继续使用全部本地功能。界面为简体中文，浅色与深色都使用克制的系统风格间距和大标题。

账号后端使用独立的 Superbook Supabase 项目。应用内只包含项目 URL 和 publishable key。注册后即可登录；当前项目未配置自定义 SMTP，因此注册时会直接确认邮箱，避免首次登录被确认邮件卡住。

## 构建

```bash
./gradlew assembleDebug testDebugUnitTest
```

调试 APK：`app/build/outputs/apk/debug/app-debug.apk`

## 签名与覆盖安装

覆盖安装要求新旧 APK 使用同一签名证书。1.30.0 至 1.33.0 的已发布安装包各自使用了不同的 Android Debug 证书，因此无法互相覆盖，也不能被后续稳定签名包覆盖。从这些版本升级到 1.34.0 或之后的版本时，需要先备份笔记，卸载旧应用，再安装新包。

从 1.34.0 起，调试包和正式包都使用同一把稳定签名密钥。证书 SHA-256：

`70:34:2D:28:B9:B3:8B:A1:6C:19:C6:CF:72:0E:EA:0E:34:19:94:10:37:D7:42:22:4E:47:10:ED:5F:06:FB:41`

密钥库和密码不放在本仓库。后续构建必须复用同一把密钥，不能再使用每次新建的 debug keystore。构建时设置：

- `SUPERBOOK_KEYSTORE`
- `SUPERBOOK_KEYSTORE_PASSWORD`
- `SUPERBOOK_KEY_ALIAS`（默认 `superbook`）
- `SUPERBOOK_KEY_PASSWORD`

或设置 `SUPERBOOK_SIGNING_PROPERTIES` 指向包含 `storeFile`、`storePassword`、`keyAlias`、`keyPassword` 的私有属性文件。缺少稳定密钥时，打包会失败，避免再产出无法覆盖安装的 APK。

## 应用内更新

设置 → **软件更新** 会从 [GitHub Releases](https://github.com/zc3307511755/NOTbook/releases/latest) 检查新版本。发布时请：

1. 将 `versionCode` / `versionName` 提高到高于商店中的版本；
2. 在 Release 中附带 `.apk` 资源（建议文件名包含 `superbook`）；
3. 可选：在 Release 正文中写明 `versionCode: N`，便于与语义化版本并用。

未发布任何 Release 时，应用会提示暂无更新。Release 里没有 APK 时，会说明这个版本没有可安装包，不会把它当成已是最新。下载会跟随 GitHub 安装包跳转，并在失败时给出可读原因。下载完成后会检查安装包是否完整、版本是否更新、签名是否与当前应用一致，再交给系统安装。签名不一致时会提示先备份并卸载，不会假装可以覆盖安装。安装未知应用需要系统授权。
