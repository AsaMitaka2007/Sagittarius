<div align="center">

# Sagittarius

**本地记账 / 饮食记录 + AI 管家。**

一款 Android 记账与饮食应用：收支、预算、统计、营养、食材库，全部保存在本机；可选接入多种大模型，用对话完成记账、查询与预算分配。

[下载 Release](https://github.com/AsaMitaka2007/Sagittarius/releases/latest) · [构建说明](BUILDING.md) · [验证记录](VERIFICATION.md) · [反馈 Issue](https://github.com/AsaMitaka2007/Sagittarius/issues)

![version](https://img.shields.io/badge/version-v1.2.0-4C6EF5?style=flat-square)
![platform](https://img.shields.io/badge/platform-Android%208.0%2B-2E9D5B?style=flat-square)
![language](https://img.shields.io/badge/language-Kotlin-7F52FF?style=flat-square)
![room](https://img.shields.io/badge/database-Room%20v12-3B5BDB?style=flat-square)
![license](https://img.shields.io/badge/license-MIT-2E9D5B?style=flat-square)

</div>

---

## 安装

1. 打开 [Releases](https://github.com/AsaMitaka2007/Sagittarius/releases/latest)
2. 下载 `sgr-release-1.2.0.apk`
3. 允许安装未知来源应用后安装
4. Android 8.0（API 26）及以上

首次打开后，在「系统设置」中填写自己的 API Key 即可使用 AI 管家；不填也能正常使用记账与饮食功能。

---

## 功能

### 记账与预算
- 记一笔：金额输入、分类轮盘、日期切换、备注
- 预算：预算树、上限与剩余比例、超支提示
- 历史：按日期筛选、分类汇总、搜索、CSV 导出
- 统计：分类饼图、月度趋势线、锁定视图

### 饮食与营养
- 记饮食：早餐 / 午餐 / 晚餐 / 加餐，收藏槽位，自定义食材
- 食材库：分类与食材胶囊、拖拽排序、移动至分类、长按删除、点击加量
- 历史饮食：区间筛选、同步食材库（缺失 / 变更标记）
- 营养：当日目标、热量 / 碳水 / 脂肪 / 蛋白质、钠与维生素细分

### AI 管家
- 多服务商：可配置 API Key 与自定义 Base URL
- 对话式记账、查询、预算分配、食材库管理、历史饮食同步
- 工具权限：仅查看 / 每次批准 / 完全权限
- 附件：图片、文本、CSV、Word、Excel
- 记忆人设：自定义称呼、语气与长期偏好
- 余额角标、富文本渲染、执行过程折叠

### 界面
- 四套主题：黑色 / 浅色 / 磨砂 / 奶油
- 天气与桌面悬浮窗、4×1 小组件
- 深色磨砂：半透明窗口透出桌面壁纸

---

## 从源码构建

环境要求（JDK 17 + Android SDK 34）、Windows / macOS 命令、版本号与数据库改动规则见 [BUILDING.md](BUILDING.md)。

```bash
# Windows
set JAVA_HOME=C:\Program Files\Java\jdk-17
set ANDROID_HOME=C:\Android\Sdk
gradlew :app:assembleDebug

# macOS / Linux
JAVA_HOME=/path/to/jdk-17 ANDROID_HOME=/path/to/sdk ./gradlew :app:assembleDebug
```

单元测试与静态检查见 [VERIFICATION.md](VERIFICATION.md)。

---

## 数据与隐私

- 预算、账单、饮食、食材、聊天记录保存在本机 Room / DataStore
- API Key 使用 Android Keystore 加密保存，不写入日志，不随导出文件发送
- 联网仅用于用户主动配置的 AI 对话、可选网页搜索与天气服务
- 卸载应用会删除本机数据，卸载前请从历史页导出 CSV
