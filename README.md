<div align="center">

# Meridian · 时境

**Sync your Android GPS location & system timezone automatically from your current exit IP.**  
**根据当前出口 IP 自动同步 Android 定位与系统时区的优雅工具。**

![Android](https://img.shields.io/badge/Android-10%20--%2016%20(API%2029--35)-3DDC84?logo=android&logoColor=white)
![Kotlin](https://img.shields.io/badge/Kotlin-2.1.20-7F52FF?logo=kotlin&logoColor=white)
![Jetpack Compose](https://img.shields.io/badge/Jetpack%20Compose-Material%203-4285F4?logo=jetpackcompose&logoColor=white)
[![Android CI](https://github.com/zhixhangPaperIM/MeridianGeo/actions/workflows/android-ci.yml/badge.svg)](https://github.com/zhixhangPaperIM/MeridianGeo/actions/workflows/android-ci.yml)
[![Release](https://img.shields.io/github/v/release/zhixhangPaperIM/MeridianGeo?color=0EA5E9)](https://github.com/zhixhangPaperIM/MeridianGeo/releases)
![License](https://img.shields.io/badge/License-MIT-0EA5E9)

[中文文档](#-中文说明) • [English](#-english)

</div>

---

## 📱 界面预览 / Screenshots

| 静夜待命 · 东京 (Midnight) | 晴昼同步 · 伦敦 (Daylight) | 全屏地图选点 (Map Picker) |
| :---: | :---: | :---: |
| <img src="docs/screenshots/home-night.png" width="240" alt="Home Night"/> | <img src="docs/screenshots/home-daylight.png" width="240" alt="Home Daylight"/> | <img src="docs/screenshots/map-picker.png" width="240" alt="Map Picker"/> |

| 足迹收藏与实时时钟 (Vault) | 混合权限与诊断控制台 (Console) |
| :---: | :---: |
| <img src="docs/screenshots/vault.png" width="240" alt="Vault"/> | <img src="docs/screenshots/settings.png" width="240" alt="Settings"/> |

---

## 🇨🇳 中文说明

### 核心特性
- **大气天象玻璃态 UI（Atmospheric Chrono-Glass）**：基于 NOAA 天文太阳赤纬与时角算法，主界面背景与太阳轨迹弧随目标经纬度的**破晓 / 晴昼 / 暮光 / 蓝调 / 静夜**自动平滑渐变，完整适配浅色与深色模式及 Edge-to-Edge 全面屏。
- **双模 Compose 交互地图与昼夜晨昏线**：内置免 Key ArcGIS 在线街景/暗夜底图与精简全球大陆离线矢量兜底层；支持双指缩放、拖曳、实时地球昼夜晨昏线、呼吸脉冲定位针与全屏点击微调锚点坐标。
- **智能混合权限引擎（Root > Shizuku > 标准免 Root 优雅降级）**：
  - **Root (`su`)**：自动授予 `android:mock_location` 权限，关闭系统自动时区并写入目标 IANA 时区后回读校验。
  - **Shizuku (`13.1.5` AIDL UserService)**：免 Root 在特权进程中直接调用 `IAlarmManager.setTimeZone` 与 `cmd time_zone_detector`，并自动授予模拟定位权限。
  - **标准模式**：在开发者选项指定模拟位置应用完成定位模拟，并在界面提供目标/本机时区差值对比与一键跳转系统日期时间设置。
- **多源 IP 解析与防分流**：内置 `ipwho.is`、`get.geojs.io`、`ipapi.co`、`ipinfo.io`（支持 Token）与自定义接口，支持自动故障切换、节点测速、**IPv4 优先 DNS 排序**（防止双栈网络下 IPv6 泄密误判）及本地 HTTP / SOCKS5 代理。
- **真实感 GPS 微漂移与后台保活**：内置 Ornstein-Uhlenbeck 均值回归平滑微漂移算法（15m–120m 可调），同时注入 `gps` 与 `network` 测试提供器；支持可选后台监听网络/VPN 切换（2.5s 防抖自动同步）以及 Android **下拉控制中心快捷磁贴**一键启停与还原真实环境。

### 权限模式对比

| 能力 | Root (`su`) | Shizuku (`UID 0 / 2000`) | 标准免 Root 模式 |
| :--- | :---: | :---: | :---: |
| 模拟 GPS & Network 定位 | 自动授权 | 自动授权 | 开发者选项手动选择 |
| 自动修改系统时区 | ✅ 完全支持 | ✅ 支持（视 ROM 权限策略，受限时自动提示降级） | 一键跳转系统日期与时间设置 |
| 一键还原真实定位与自动时区 | ✅ | ✅ | ✅（定位立即还原，时区跳转恢复） |

### 系统架构

```mermaid
flowchart TD
    UI["Jetpack Compose UI\nHome / Vault / Settings"] --> VM["MeridianViewModel"]
    QS["MeridianTileService (快捷磁贴)"] --> SVC["LocationMockService (前台服务)"]
    VM --> IP["IpGeoRepository\n多源容灾 + IPv4 优先 + 代理"]
    VM --> PRIV["PrivilegeManager\nRoot > Shizuku UserService > Standard"]
    VM --> STORE["MeridianStore (DataStore)"]
    VM --> SVC
    SVC --> DRIFT["LocationDriftEngine (均值回归微漂移)"]
    SVC --> MOCK["MockLocationController (GPS + Network)"]
```

### 本地编译与测试

需要 **JDK 21**（或 JDK 17+）与 **Android SDK Platform 35**：

```bash
# 运行全部 JVM 单元测试（共 5 组 16 项用例）
./gradlew testDebugUnitTest

# 编译可安装 Debug APK
./gradlew assembleDebug
```

编译产物位于 `app/build/outputs/apk/debug/app-debug.apk`，也可直接前往仓库的 **Releases** 页面下载预编译安装包。

---

## 🇺🇸 English

### Highlights
- **Atmospheric Chrono-Glass Design**: Real-time NOAA solar elevation calculation smoothly transitions the backdrop across **Dawn, Daylight, Golden Hour, Twilight, and Midnight** for the target coordinate, paired with a horizon solar-arc indicator and tabular ticking dual clocks.
- **Dual-Mode Compose Map & Solar Terminator**: Pure Jetpack Compose Canvas map combining zero-key ArcGIS online tiles (Street / Dark Canvas) with an offline world coastline vector fallback, real-time solar terminator shadow, sonar anchor pulse, scaled drift ring, and a full-screen coordinate fine-tuning picker.
- **Smart Hybrid Privilege Engine (`Root > Shizuku > Standard Fallback`)**:
  - **Root (`su`)** & **Shizuku (`13.1.5` AIDL `UserService`)**: Automatically grants `android:mock_location`, disables `auto_time_zone`, applies the target IANA timezone via `IAlarmManager` / `cmd time_zone_detector`, and verifies `persist.sys.timezone`.
  - **Standard Mode**: Cleanly falls back to Developer Options mock location + one-tap System Date & Time deep link when direct timezone writes are restricted by the ROM.
- **Resilient Multi-Provider IP Geolocation**: Automatic failover across `ipwho.is`, `get.geojs.io`, `ipapi.co`, `ipinfo.io`, and custom JSON endpoints, with built-in **IPv4-preferred DNS** (to mitigate dual-stack split-tunnel mismatches), parallel provider latency benchmarking, and optional HTTP/SOCKS5 proxy routing.
- **Realistic GPS Micro-Drift & Automation**: Bounded Ornstein-Uhlenbeck wandering within a configurable `15m–120m` radius pushed across both `GPS_PROVIDER` and `NETWORK_PROVIDER`, optional debounced network/VPN change auto-sync, and an Android Quick Settings tile (`Meridian Sync`) for instant toggle & restore.

### Build & Test

Requires **JDK 21** (or 17+) and **Android SDK Platform 35**:

```bash
./gradlew testDebugUnitTest assembleDebug
```

Prebuilt APKs are also available under **GitHub Releases**.

---

## ⚠️ Disclaimer / 合规声明

This project is open-sourced under the [MIT License](LICENSE) for **app localization testing, travel-time simulation, network diagnostics, and educational research**. It relies solely on official Android `LocationManager` test providers (`ACCESS_MOCK_LOCATION`) and standard system time APIs without bypassing OS integrity mechanisms. Please comply with applicable laws and terms of service when using this software.
