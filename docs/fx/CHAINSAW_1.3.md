# 1.3.0 Chainsaw（电锯人彩蛋版）

## 主题
- 主题键：`chainsaw`（`ThemeMode.CHAINSAW`，`Theme.Sagittarius.Chainsaw`）
- 色板：墨黑 `#0A0909`、血 `#C62828`、火 `#FF6B2C`、钢 `#D8DEE6`、纸 `#F4F0E8`、骨 `#FFE9D6`
- 隔离：flavor `chainsaw` → `applicationIdSuffix ".chainsaw"`，包名 `com.dsha.sagittarius.chainsaw`，可独立安装
- 进入：设置页连续点击「系统设置」标题 5 次；再点 5 次回到黑色主题

## 视觉资产（取自电锯人角色立绘，来自 MyAnimeList）
- `assets/chainsaw/denji.jpg`（电次）
- `assets/chainsaw/asuka.jpg`（三鹰朝）
- `assets/chainsaw/pochita.jpg`（波奇塔）
- `assets/chainsaw/duo.jpg`（双人拼图）
- `assets/chainsaw/icon_chainsaw.png`（锯齿图标）

## 特效分层
| 层 | 内容 | 文件 |
|---|---|---|
| L0 底 | 墨黑 + 血色光晕 + 剧画斜切带 + 纸纹颗粒 + 角色剪影（电次右/三鹰左）+ 旋转锯齿齿轮 + 火星粒子 | `csm/CsmBackdropView.kt` |
| L1 焦点 | 电锯内核气泡（锯齿环 + 血环 + 高光弧） | `csm/CsmHeroBubbleView.kt` |
| L2 FAB | 旋转锯片 + 波奇塔头像；按下加速 5x + 火星 + 脉冲环；长按语音 | `csm/CsmChainsawFab.kt` |
| L3 导航 | 锯齿滑块，切换时弹簧滑行 + 加速旋转 | `csm/CsmNavBladeView.kt` |
| L4 时刻 | 启动「鋸、起動」：角色冲入残影 + 锯刃撕裂 + 火星爆散 + 标题砸入；成功「電鋸斬撃」：斩痕 + 交叉裂口 + 血溅 | `csm/CsmSplashOverlay.kt`、`csm/CsmSlashBurst.kt` |

## 接线
- `SagittariusApp` 初始化 `Chainsaw`
- `MainActivity`：全屏氛围底图（唯一一份）、底部切换时锯片跟随、`playCsmSlash()` 供记一笔 / 记饮食成功态调用
- `ThemedActivity`：`isCsm` 与窗口底色 `#0A0909`
- `SettingsFragment`：标题 5 连点切换

## 构建与验证（2026-12-25）
- `./gradlew :app:assembleChainsawDebug :app:assembleStandardDebug` → BUILD SUCCESSFUL
- `./gradlew :app:testStandardDebugUnitTest` → 25 类 / 64 用例 / 0 失败
- `./gradlew :app:lintChainsawDebug` → 0 error / 488 warning
- 产物：`dist/sgr-chainsaw-1.3-debug.apk`（包名 `com.dsha.sagittarius.chainsaw`，versionCode 64 / 1.2.0）


## 遗留风险
- 本机模拟器（AVD sgr_aurora）在 WHPX 下可启动，但运行 1~2 分钟后进程会无故退出，本次未在模拟器上跑完整验收；仅代码编译、单测、lint 通过，真机待你验收。
- 角色立绘来自 MyAnimeList 角色页（电次 / 三鹰朝 / 波奇塔），仅供本地演示；若要公开发布，需替换为已获授权的素材。
- 主题仍沿用 versionCode 64 / versionName 1.2.0（彩蛋版不升版本号），独立包名 `com.dsha.sagittarius.chainsaw`，未 push。
