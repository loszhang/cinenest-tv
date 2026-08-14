# MyTV

Android TV 媒体库播放器。通过 [OpenList](https://github.com/OpenListTeam/OpenList) 连接网盘，浏览和扫描影片，匹配海报与元数据，用 ExoPlayer 在线播放，并支持网络弹幕。

面向自己搭了 OpenList 的用户。仓库里**不包含**任何服务器地址、账号密码或 API Key。

## 功能

- 连接 OpenList，浏览目录，获取播放直链
- 扫描媒体库，按电影 / 剧集入库（Room）
- MediaMatcher / TMDB 刮削，支持手动匹配
- 首页继续观看、播放进度
- 网络弹幕（默认 [弹弹play](https://www.dandanplay.com/) 兼容接口）
- 电视端设置页；同一局域网可用网页改配置

## 环境

- Android Studio Hedgehog 或更新版本
- JDK 17+（AGP 8.x 要求；不要把本机 `org.gradle.java.home` 写进仓库）
- Android TV / Google TV，或官方 TV 模拟器
- `minSdk 26`，`targetSdk 34`

还需要一台可访问的 OpenList。TMDB Key、刮削服务、弹幕地址都可在应用里稍后配置。

## 构建

```bash
./gradlew :app:assembleDebug
```

Windows 可用 `gradlew.bat`。产物在 `app/build/outputs/apk/debug/`。

公开构建不读取任何本地密钥文件。clone 下来应能直接编译。

## 首次使用

1. 安装到电视或模拟器。
2. 未配置 OpenList 时会先进入连接向导；填写地址、账号、密码和默认路径，测试通过后进入应用。
3. 按需在设置里填写 TMDB API Key、刮削服务地址、弹幕服务地址。
4. 到媒体库发起扫描。

遥控器输入不便时，可在同一局域网用浏览器打开：

```text
http://<电视IP>:8090
```

网页不会回显已保存的 OpenList 密码；密码框留空表示不修改。

## 本地默认值（仅自己安装）

不想每次在电视上敲配置，可以复制示例文件：

```bash
cp secrets.properties.example secrets.properties
```

填写后重新编译。`secrets.properties` 已被忽略，不要提交。

这些值会打进你自己的 APK，只适合本机安装。**不要把带真实凭据的 APK 公开发布或发给别人。**

## 安全说明

当前版本适合可信家庭局域网，不适合当作公网服务。

- 网页配置默认关闭。开启后监听 `0.0.0.0:8090`，必须输入电视上显示的 6 位 PIN，10 分钟后自动关闭。
- OpenList 密码使用 Android Keystore 的 AES/GCM 保存在本机；有设备访问权限的人仍可能通过备份以外的方式读取应用数据。
- 系统自动备份已关闭，避免账号和媒体库被一并导出。
- 日志会去掉 URL 里的 Key/Token，也不会打印完整网盘路径。
- 公开发布前请自行申请并保管 TMDB Key；不要把长期 Token 写进源码或公开 APK。

## 模块

```text
app/                 入口
core/                模型、UI、存储、数据库、网络
storage/openlist/    OpenList 客户端
library/scraper/     文件名解析与 TMDB
danmaku/dandan/      弹幕源
feature/             首页、媒体库、播放器、设置
```

## 许可证

[Apache License 2.0](LICENSE)
