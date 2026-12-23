<div align="center">

<img src="docs/images/ic_launcher.png" width="120" height="120" style="border-radius: 24px;" alt="HyperToolsPro Icon"/>

# HyperToolsPro

**为澎湃 OS 4 扩展超级岛通知、手势栏与状态栏的增强模块**

[![GitHub Release](https://img.shields.io/github/v/release/HypertoolsPRO/HyperToolsPro?style=flat-square&logo=github&color=black)](https://github.com/HypertoolsPRO/HyperToolsPro/releases)
![Downloads](https://img.shields.io/github/downloads/HypertoolsPRO/HyperToolsPro/total?style=flat-square)
[![License](https://img.shields.io/github/license/HypertoolsPRO/HyperToolsPro?style=flat-square&color=orange)](LICENSE)
[![Platform](https://img.shields.io/badge/Platform-Android-green?style=flat-square&logo=android)](https://android.com)
[![LSPosed](https://img.shields.io/badge/Framework-LSPosed-blueviolet?style=flat-square)](https://github.com/LSPosed/LSPosed)
[![HyperOS](https://img.shields.io/badge/ROM-澎湃OS3%2F4-orange?style=flat-square)](https://hyperos.mi.com)
[![Build](https://img.shields.io/badge/Build-Compose-7F52FF?style=flat-square&logo=kotlin)](https://developer.android.com/compose)


**[English](README_EN.md)** | **简体中文** | **[日本語](README_JA.md)** | **[Türkçe](README_TR.md)**

</div>

---

## ✨ 功能介绍

<table>
<tr>
<td width="50%">

### 🏝️ 超级岛与焦点通知
将标准通知、Toast、下载与录屏转为超级岛和焦点通知，保留原始操作按钮，支持模板与展开行为。

</td>
<td width="50%">

### 📊 状态栏与手势栏
自定义状态图标引擎与手势栏：胶囊、月弧、iOS 26 样式，网络/电池/时间布局，自动隐藏与沉浸行为。

</td>
</tr>
<tr>
<td width="50%">

### 🧊 外观与材质
高斯模糊、高光玻璃、柔光玻璃和液态玻璃，支持高亮色、背景、轮廓与外圈光效。

</td>
<td width="50%">

### 📌 常驻岛与多岛
多场景常驻岛、自动隐藏避让，以及单岛与三岛布局。

</td>
</tr>
<tr>
<td width="50%">

### 🤖 AI 通知摘要
兼容 OpenAI 的接口，自定义模型与提示词，生成简洁岛文本并支持超时回退。

</td>
<td width="50%">

### 🏠 Home Assistant
通过 WebSocket 订阅实体，条件满足时更新超级岛与焦点通知。

</td>
</tr>
<tr>
<td width="50%">

### 🐾 桌宠桌面组件
桌面/负一屏桌宠，支持喂食、陪玩、休息，并显示天气、日历与时间。

</td>
<td width="50%">

### 🧩 系统扩展
下载管理器、屏幕录制、Toast 转发、音乐岛频谱与心率岛。

</td>
</tr>
</table>

---

## 📖 使用文档

> 📌 完整的使用说明、模板介绍及配置指南请查看仓库文档：**[docs](docs/)**

---

## 🔨 构建

确保已安装 JDK 21 和 Android SDK，然后运行：

```bash
./android/gradlew -p android :app:assembleRelease
```

发布新版本、配置 GitHub Actions 签名与上传 APK 的完整流程见 [RELEASE.md](RELEASE.md)。

---

## Star History

<a href="https://star-history.dera.page/#HypertoolsPRO/HyperToolsPro&type=date&legend=top-left">
 <picture>
   <source media="(prefers-color-scheme: dark)" srcset="https://star-history.dera.page/svg?repos=HypertoolsPRO/HyperToolsPro&type=date&theme=dark&legend=top-left" />
   <source media="(prefers-color-scheme: light)" srcset="https://star-history.dera.page/svg?repos=HypertoolsPRO/HyperToolsPro&type=date&legend=top-left" />
   <img alt="Star History Chart" src="https://star-history.dera.page/svg?repos=HypertoolsPRO/HyperToolsPro&type=date&legend=top-left" />
 </picture>
</a>

---

## 📄 许可证

历史版本和第三方组件的授权信息见[许可证说明](LICENSE)及[第三方声明](THIRD_PARTY_NOTICES.md)。


<div align="center">

Made with ❤️ for HyperOS users

[![Star History](https://img.shields.io/github/stars/HypertoolsPRO/HyperToolsPro?style=social)](https://github.com/HypertoolsPRO/HyperToolsPro)

</div>
