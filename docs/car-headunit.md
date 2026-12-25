# 车机适配说明（媒体会话 / 方向盘按键 / 蓝牙歌词）

本 fork 相对上游 `baipiao5555/CeruMusic-Mobile` 只多了这一组改动，全部集中在 11 个文件里（含音频焦点分级与车机蓝牙歌词）。
上游同步后如果冲突或者想重放，照本文最后一节操作即可。

## 一、改了什么

| 文件 | 改动 | 原因 |
|---|---|---|
| `android/app/src/main/AndroidManifest.xml` | `MediaPlaybackService` 改 `exported="true"`，加 `android.media.browse.MediaBrowserService` intent-filter；新增 `MediaButtonReceiver` | 车机媒体列表靠 `MediaBrowserService` 枚举应用；按键兜底靠静态广播 |
| `android/.../MediaPlaybackService.java` | 继承 `MediaBrowserService`；`setSessionToken` / `setPlaybackToLocal` / `setMediaButtonReceiver`；`onGetRoot`、`onLoadChildren`；通知常驻；播放期间维持音频焦点；新增车机蓝牙歌词 | 会话要能被车机绑定；焦点决定车机把按键给谁 |
| `android/.../MediaButtonReceiver.java` | 新增 | 会话被车机切走后，`MEDIA_BUTTON` 仍能派回本应用 |
| `android/.../BackgroundAudioPlugin.java` | 透传 `carLyrics` | 前端开关下发到原生 |
| `src/core/settings.ts` | `allowAudioMix` 默认 `false`；新增 `carBluetoothLyrics`（默认 `false`）；迁移逻辑改为按版本逐级执行 | 车机按焦点判断当前音源；旧迁移每次启动都会重置用户开关 |
| `src/core/native/backgroundAudio.ts` | 透传 `carLyrics`（start/update/progress） | 中途开关立即生效 |
| `src/views/Settings.vue` | 新增“车机蓝牙歌词”开关；恢复默认值同步 | 用户可自行开启 |
| `scripts/test-audio-focus-contract.mjs` | 契约断言改成默认关混音 | 与设置默认值保持一致 |
| `.github/workflows/android-release.yml` | 新增构建工作流 | 云端出包（无需本地 JDK/SDK） |

## 二、车机为什么需要这些

车机不认“能出声的 App”，只认 Android 媒体框架：

- **媒体列表**：枚举声明了 `MediaBrowserService` 的应用，所以你必须是 `MediaBrowserService` 且 `exported="true"`；
- **方向盘按键**：只发给“当前默认媒体按键会话”，会话被收音机/其它播放器顶掉后，靠 `setMediaButtonReceiver` 兜底；
- **音源归属**：不少车机按音频焦点判断谁是当前媒体通道，所以播放时要持有焦点（`allowAudioMix` 默认关）。

注意：`android.media.session.MediaSession` 只保证锁屏/通知正常，**不保证车机媒体列表能看到你**。

## 三、蓝牙歌词（实验功能）

蓝牙 AVRCP 没有歌词字段，QQ/网易云的做法是把歌词塞进标准元数据字段。本 fork 复刻了这一点：

- 开关：`设置 → 播放 → 车机蓝牙歌词`（默认关）；
- 实现：`updateMetadata()` 在开关打开时把**当前歌词行**写进 `METADATA_KEY_ARTIST`，歌名仍在 `METADATA_KEY_TITLE`；
- 刷新：歌词行变化立即重推，另外每 3 秒兜底重推一次（车机会缓存 metadata）；
- 代价：**歌手名会被歌词顶掉**，关掉即恢复。

限制：

- 只对“手机播放、车机当蓝牙音响”有效；车机本机播放时不需要这个；
- 部分车机只在切歌时刷新 metadata，表现是“歌词停在第一句”；
- 字段是猜的：如果某台车机读的是 `ALBUM` 位，把 `updateMetadata()` 里的 `METADATA_KEY_ARTIST` 改成 `METADATA_KEY_ALBUM` 即可。

## 四、上游升级后如何重放

```bash
git fetch upstream
git checkout main
git merge upstream/main            # 冲突时先别急着手工改
```

如果冲突太多，用“回退到上游 + 重放补丁”的方式更省事：

```bash
git checkout upstream/main -- .
git apply patches/car-headunit.diff
git add -A
git commit -m "reapply car head-unit patch"
git push origin main
```

`patches/car-headunit.diff` 是针对上游 v2.9.7（`e2159937`）生成的，包含 11 个文件（含 2 个新增文件）。
上游如果改了 `MediaPlaybackService.java` 的结构，补丁可能打不上，此时按第一节的表格手工补：

1. Manifest 的 `exported` + intent-filter + receiver；
2. 服务的父类、`setSessionToken`、`onGetRoot`/`onLoadChildren`；
3. `setMediaButtonReceiver` 与 `MediaButtonReceiver`；
4. 焦点维持（`updateSession()` 里调 `updateAudioFocus()`）；
5. 车机歌词的 metadata 覆盖与重推。

## 五、每次升级后的验收

```powershell
adb shell dumpsys media_session | findstr /i "com.ceru.music.mobile"
adb shell dumpsys package com.ceru.music.mobile | findstr /i "MediaBrowserService"
adb shell dumpsys audio | findstr /i "com.ceru"
```

- 第一条要有 `state=3`（播放中）；
- 第二条要有 `MediaBrowserService`；
- 第三条要有 `USAGE_MEDIA`。

再实测：车机“音乐”列表出现“澜音”、方向盘键可暂停切歌、车机卡片显示歌名（开蓝牙歌词后第二行是歌词）。

## 六、什么时候可以删掉这个补丁

如果上游主线自己实现了 `MediaBrowserService`（看 Manifest 有没有 `android.media.browse.MediaBrowserService` intent-filter）或车机歌词，直接丢弃本补丁，只保留 `settings.ts` 的迁移修复。

## 七、CI 说明

`.github/workflows/android-release.yml` 的 `push` 过滤了 `docs/**`、`patches/**` 和 `**/*.md`：

- 纯文档 / 补丁提交**不再触发构建**；
- 改 `src/`、`android/`、`package.json` 或工作流本身仍会出包；
- 打 tag（`v*`）不受路径过滤影响，始终构建并发 Release。

