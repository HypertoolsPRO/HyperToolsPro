# 发布新版本

应用内的「检查更新」与「更新日志 & 历史版本」读取本仓库的 **GitHub Releases**：

- 仓库必须是 **Public**，否则未登录的 App 无法读取 Releases API。
- 每个版本是一个已发布的 Release，tag 使用 `vX.Y.Z`（例如 `v3.0.2`）。
- Release 中必须上传 APK 资源；App 会优先取第一个 `.apk` 附件，没有附件时跳转 Release 页面。
- App 只把非 prerelease 的最新版本作为「检查更新」目标；所有 Release 都会出现在历史版本页。
- Release 正文使用 `docs/CHANGELOG.md` 对应版本的条目；建议同时写进 GitHub Release。

## 1. 修改版本号和更新日志

编辑 `android/gradle.properties`：

```properties
appVersionName=3.0.2
appVersionCode=2026122184
```

- `appVersionCode` 必须递增，用于 Android 覆盖安装。
- App 的更新检查比较 `appVersionName`，只增加 `appVersionCode` 不会被识别为可更新；每个需要让老用户收到更新的版本都要提高 `appVersionName`。
- 更新 `docs/CHANGELOG.md`，增加对应标题，例如：

```markdown
# V3.0.2(2026-12-23)
## 功能
- 本次更新内容

## 优化 & 修复
- 修复内容
```

## 2. 构建 APK

```bash
./android/gradlew -p android :app:assembleRelease
```

APK 输出位置：`build/app/outputs/apk/release/app-release.apk`。

不要为了上传版本而把 APK 提交进源码仓库；APK 应作为 GitHub Release 的附件。**签名必须始终一致。** 本地没有 `keystore.properties` 且未设置环境变量时，Gradle 会退回 debug 签名；用 debug 签名手动发布后，后续换成正式 key 签名的 APK 无法覆盖安装，必须卸载一次。长期发布建议配置固定正式 keystore，并让 CI 使用同一份 key。

## 3. GitHub Actions 自动创建 Release（推荐）

仓库已有 `.github/workflows/release.yml`。首次使用在 GitHub 仓库

`Settings → Secrets and variables → Actions` 添加：

| Secret | 用途 |
| --- | --- |
| `KEYSTORE_BASE64` | release keystore 的 base64 |
| `KEYSTORE_PASSWORD` | keystore 密码 |
| `KEY_ALIAS` | key alias |
| `KEY_PASSWORD` | key 密码 |

然后提交版本号与 CHANGELOG，推送 `main`，再推送 tag：

```bash
git tag v3.0.2
git push origin v3.0.2
```

工作流会构建 APK、重命名为 `HyperToolsPro-v3.0.2.apk`，并创建一个已发布 Release（tag 为 `v3.0.2`，正文取 CHANGELOG 对应段落）。

也可以在 Actions 页面手动运行 `Build & Release`，填写版本号；该方式会强制创建 Release（除非勾选 `build_only`）。

> 仓库内的 workflow 还包含可选的 Telegram 通知与 LSPosed 仓库同步 job；tag 触发时会执行。不需要这些渠道时，配置对应 secrets 前先删除/停用相应 job，或改成仅通过手动输入触发。App 的更新功能只依赖 GitHub Release 本身。

## 4. 手动上传 APK（不依赖 Actions）

适合本地已经构建好、并且希望继续使用同一签名包的场景：

1. 打开仓库的 **Releases → Draft a new release**。
2. Tag 填 `v3.0.2`，标题填 `HyperToolsPro v3.0.2`。
3. 正文粘贴 `docs/CHANGELOG.md` 中的对应段落。
4. 上传构建好的 `HyperToolsPro-v3.0.2.apk`。
5. 点击 **Publish release**（不要保存为草稿）。

这样 App 的「检查更新」会读取到这个版本，「更新日志 & 历史版本」会保留旧版本并显示新版本。

## 版本历史页

App 每次进入「更新日志 & 历史版本」会读取：

```text
https://api.github.com/repos/HypertoolsPRO/HyperToolsPro/releases?per_page=50
```

因此不需要每次发版都重新编译 App 来更新历史列表；旧版本已安装的 App 也能看到新 Release。
