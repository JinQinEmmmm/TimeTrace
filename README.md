# 时迹 TimeTrace

一个以「时间」为第一视角的安卓本地文件管理工具：打开就是按修改时间倒序排列的下载文件时间轴，同时提供分类浏览、空间概览、重复文件一键清理、空文件夹清理、大文件排行、批量压缩、重命名、缩略图开关与批量删除。

所有扫描与统计均在本机完成，应用不申请网络权限、不上传任何文件信息。

## 仓库结构

```
.
├── TimeTrace/                 # Android 工程（Kotlin + Jetpack Compose）
│   ├── app/                   # 应用模块源码与资源
│   ├── dist/                  # 已构建的调试 APK
│   ├── gradle/                # Gradle 配置
│   └── README.md              # 功能、技术栈与构建说明
└── docs/
    └── 设计文档.html           # 功能与界面设计文档（含可点击原型）
```

## 快速开始

- 直接安装：`TimeTrace/dist/TimeTrace-v1.0-debug.apk`
- 源码构建：见 [`TimeTrace/README.md`](TimeTrace/README.md)
- 功能与界面设计：用浏览器打开 [`docs/设计文档.html`](docs/设计文档.html)

## 技术栈

Kotlin 1.9.24 · Jetpack Compose (BOM 2024.06.00) · Material 3 · AGP 8.5.2 · Gradle 8.7 · minSdk 26 / targetSdk 34

## 权限说明

- Android 11+：`MANAGE_EXTERNAL_STORAGE`（首次启动引导到系统设置授权）
- Android 8–10：`READ/WRITE_EXTERNAL_STORAGE`
- 打开 / 分享文件通过 `FileProvider` 临时授权，不额外申请权限
