# 五子棋（Android TV）

离线五子棋，包名 `com.zcc.gomoku`，面向 Android TV / 横屏设备。技术栈与 `sudokuTv`
一致：Kotlin、原生 `View` + `Canvas` 自绘、单 `Activity`、`SharedPreferences`、无网络。


## 游戏界面

首页（人机 · 困难）：

![首页](screenshots/h02_home_ai_hard.png)

对局中：

![对局中](screenshots/h06_mid_game.png)

## 目标功能

- 15×15 棋盘，五连（含长连）即胜，**无禁手**
- 人机对战（3 档难度）与双人同屏轮流落子
- 悔棋 / 重新开始（均二次确认）
- 未完成对局存档、计时、历史战绩
- 落子与胜利音效（内置 `res/raw`，离线）

## 进度

- [x] 阶段 0：工程骨架（可编译运行，自绘 15×15 棋盘）
- [x] 阶段 1：棋盘模型与胜负规则 + 单元测试
- [x] 阶段 2：棋盘交互 + 双人同屏 + 人机入口（基础贪心 AI，悔棋/重开二次确认）
- [x] 阶段 3：人机 AI（negamax + alpha-beta、棋型评估、迭代加深、三档难度、后台线程）
- [x] 阶段 4：计时、未完成对局存档（首页「继续对局」）、历史战绩页
- [x] 阶段 5（部分）：落子 / 胜利音效已接入；图标与横幅终稿待定

## 音效

- 每次落子（人类和电脑）播放 `raw/ring_play_move.mp3`。
- 成五结束对局播放 `raw/victory_winning.mp3`。
- `audio/SoundEffects.kt` 用 `SoundPool` 放短音效、`MediaPlayer` 放胜利音；
  加载/播放失败一律静默跳过，不影响对局。

## 存档与战绩

- 计时：对局中显示「用时」，切后台 / 回首页自动停表，回来后接着走。
- 未完成对局：单槽存档（模式 / 难度 / 先手 / 用时 / 落子顺序），下次启动首页出现「继续对局」，
  棋盘与计时原样恢复；开新局会二次确认是否覆盖存档。
- 历史战绩：每局结束记录模式、结果、手数、用时与完成时间，保留最近 50 局，首页可进入查看。

## 人机 AI

- 必杀检查：己方一手成五直接下，对手一手成五直接堵。
- 搜索：棋子附近候选点 → negamax + alpha-beta，叶子按「连续棋型 + 开放端」打分。
- 难度：简单 2 层 / 中等 4 层 / 困难 6 层（迭代加深，困难约 1.6 s 上限）。
- 搜索在后台线程执行，落子回到主线程，不会卡住遥控器。

## 构建

```bash
./gradlew :app:testDebugUnitTest :app:assembleRelease
```

输出：`app/build/outputs/apk/release/app-release.apk`
