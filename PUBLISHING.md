# 发布 yomudict 和 KOReader 插件

Android 应用和 Ydict 插件放在同一个仓库。手机端和插件可以一起更新，用户可以分别下载安装。

- Android 源码在 [app](app/)。
- KOReader 插件在 [integrations/koreader/ydict.koplugin](integrations/koreader/ydict.koplugin/)。
- 插件安装步骤见 [KOReader 插件说明](integrations/koreader/README.md)。
- 上游源码及版权声明见 [渲染与制卡说明](RENDERER.md)。

## 推送源码

在仓库根目录运行，并确认 'git remote -v' 的 origin 是你控制的仓库。当前工作区使用 'https://github.com/Nymousis/yomudict-android'。

```powershell
git status --short
git remote -v
git add -- app/build.gradle.kts app/src integrations/koreader tools/test_renderer.py README.md RENDERER.md PUBLISHING.md
git diff --cached --stat
git commit -m "Update yomudict Android and add KOReader Ydict plugin"
git push -u origin main
```

若远端已有本地未包含的提交，先拉取并合并，再推送。词典 ZIP、构建目录、ADB 截图和签名密钥不需要提交。

## 发布下载文件

先构建 APK。然后在仓库根目录运行以下 PowerShell 命令，将整个 'ydict.koplugin' 文件夹作为 ZIP 的顶层目录打包。

```powershell
Compress-Archive -Path integrations/koreader/ydict.koplugin -DestinationPath app/build/ydict-koreader.zip -Force
```

在同一仓库的 **Releases** 创建版本，把 APK 和 'ydict-koreader.zip' 作为两个附件上传。Debug APK 可更新此前用同一 Debug 签名安装的版本。正式发布 APK 应保留发布签名，以便后续升级。
