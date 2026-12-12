# 无限观影
Android 观影客户端。Android 端使用 Kotlin 与 Jetpack Compose。用户可以添加视频源，搜索和浏览影片，并管理播放历史与收藏。

## 功能

- 管理视频源与弹幕源，并导入或导出配置。
- 聚合搜索视频源，浏览源目录、影片和分页结果。
- 查看豆瓣和红果短剧推荐。
- 管理播放历史、收藏、视频源和推荐配置。
- 使用 Android 客户端搜索、浏览视频源、播放视频和管理本地历史与收藏。

默认视频源配置位于 `lib/constants.js`。来源可能不可用，可在应用设置中更换。请只添加自己有权访问和使用的视频源。

## Web 端

### 环境要求

- Node.js 18 或更高版本
- npm，或 Bun

### 本地开发

```bash
git clone <项目仓库地址>
cd NextTV
npm install
```

在项目根目录创建 `.env.local`：

```dotenv
PASSWORD=设置一个登录密码
SESSION_SECRET=设置一个随机且保密的会话密钥
```

启动开发服务器：

```bash
npm run dev
```

打开 <http://localhost:3000>。也可以使用 Bun：

```bash
bun install
bun dev
```

`PASSWORD` 用于登录。生产环境必须配置 `SESSION_SECRET`，并使用足够随机的密钥签署会话。`.env.local` 已加入 Git 忽略规则，请勿提交密码或密钥。

### 检查与生产构建

```bash
npm run lint
npm run build
npm start
```

项目使用 Next.js standalone 输出。Windows 用户也可以运行 `启动服务器.bat` 启动本地服务；`停止服务器.bat` 用于停止相应服务。

### Docker

仓库提供 `Dockerfile`，构建阶段会下载并验证外部的 `constants.js` 配置。构建镜像前，请检查 Dockerfile 中的 `EXTERNAL_CONSTANTS_URL` 是否适合你的部署环境。

```bash
docker build -t nexttv .
docker run --rm -p 3000:3000 \
  -e PASSWORD='设置一个登录密码' \
  -e SESSION_SECRET='设置一个随机且保密的会话密钥' \
  nexttv
```

## Android 端

Android 客户端工程位于 `android/`，包名为 `app.nexttv`。使用 Android Studio 打开该目录，安装对应的 Android SDK 后，即可同步 Gradle 并运行 `app` 配置。

命令行构建与单元测试：

```bash
cd android
./gradlew :app:assembleDebug
./gradlew :app:testDebugUnitTest
```

Windows PowerShell 使用：

```powershell
cd android
.\gradlew.bat :app:assembleDebug
.\gradlew.bat :app:testDebugUnitTest
```

当前 Android 配置要求 `compileSdk 36`、`minSdk 24`，并使用 Java 17 编译。Android 和 Web 是独立客户端，Android 客户端有自己的视频源配置与本地播放数据。

## 视频源配置导入格式

在 Web 设置中可以通过 JSON 导入或导出视频源与弹幕源配置。配置对象结构如下：

```json
{
  "videoSources": [
    {
      "name": "视频源名称",
      "key": "源标识",
      "url": "https://example.com/api.php/provide/vod",
      "description": ""
    }
  ],
  "danmakuSources": [
    {
      "name": "弹幕源名称",
      "url": "https://example.com"
    }
  ]
}
```

请按实际服务填写可访问的地址和源标识。弹幕源需要符合应用当前支持的接口格式。

## 播放器快捷键

| 按键 | 操作 |
| --- | --- |
| 空格 | 播放或暂停 |
| ← / → | 快退或快进 10 秒 |
| Alt + ← / Alt + → | 切换上一集或下一集 |
| ↑ / ↓ | 调整音量 |
| F | 切换全屏 |

## 技术栈

- Web：Next.js、React、Tailwind CSS、Zustand
- Web 播放器：ArtPlayer、HLS.js、artplayer-plugin-danmuku
- Android：Kotlin、Jetpack Compose、AndroidX、Coil
- Android 模块：`app`、`domain`、`data`、`playback`

## 许可证

本项目使用 MIT 许可证，详见 [LICENSE](LICENSE)。
