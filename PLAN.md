# 五子棋（Android TV）实施计划

> 目标：离线五子棋，支持人机对战（3 档难度）与双人同屏轮流落子，自绘棋盘，
> 支持悔棋 / 重新开始（均二次确认）、未完成对局存档、计时与历史战绩。
> 包名 `com.zcc.gomoku`，技术栈与 `sudokuTv` 一致（Kotlin + 原生 View + Canvas，单 Activity，离线）。

## 已确认

- 棋盘 15×15，五连（含长连）即胜，**不做禁手**
- AI 三档难度（简单 / 中等 / 困难）
- 双人模式：同一电视、同一遥控器，面对面轮流落子
- 人机对战可选择谁先手（玩家先手 / 电脑先手）；双人同屏不选择先手，默认黑先
- 需要：未完成对局存档、计时、历史战绩

## 阶段进度

- [x] **阶段 0 工程骨架**：Gradle、TV Manifest、主题/图标/横幅、`MainActivity` + 自绘 `GomokuView`
- [x] **阶段 1 模型与规则**：`Stone`、`GomokuRules`（五连 / 平局）、`GomokuBoard`（落子/悔棋/状态）+ 单元测试
- [x] **阶段 2 棋盘交互**：光标移动、落子、最后一手标记、五连高亮、双人轮流、按钮区；人机入口（基础贪心 AI），悔棋/重开二次确认
- [x] **阶段 3 人机 AI**：negamax + alpha-beta + 棋型评估 + 走法排序，三档深度（2/4/6 层），后台线程计算
- [x] **阶段 4 计时 / 存档 / 战绩**：
  - 计时：`elapsedRealtime` 累计，切后台与回首页自动暂停，恢复后接续；游戏中显示「用时」。
  - 存档：单槽保存模式 / 难度 / 先手 / 用时 / 落子顺序，首页出现「继续对局」并高亮；
    存档损坏或已结束则丢弃；开新局覆盖存档前二次确认。
  - 战绩：结算时写入模式 / 结果 / 手数 / 用时 / 完成时间，保留最近 50 局，新增「历史战绩」页。
- [x] **阶段 5 打磨（部分）**：
  - 音效：落子 `ring_play_move`、胜利 `victory_winning`，`SoundPool` + `MediaPlayer` 容错加载。
- [ ] **收尾**：图标（现为 64×64，偏小）/ 横幅终稿、全量 `lintRelease` 验收

## AI 设计（阶段 3）

- 先做「必杀检查」：己方一手成五直接下；对手一手成五直接堵。
- 其余在棋子附近（半径 2）的空点里搜索，按「进攻分 × 2 + 防守分」排序取前 N 个。
- negamax + alpha-beta，叶子用「连续同色段 + 开放端」评分（活四 / 冲四 / 活三 / 眠三 …）。
- 迭代加深：简单 2 层、中等 4 层、困难 6 层；困难上限约 1.6 s，超时沿用上一层结果。
- 搜索在 `GomokuView` 的单线程 `ExecutorService` 中执行，算完回主线程落子；
  开局/悔棋/重开/回首页用 generation 计数作废过期结果，避免 AI 落子串局。

## 资源生成

`tools/gen_banner.py` 用 Python 标准库生成 1280×720 的 TV 横幅占位图
（`drawable-nodpi/tv_gomoku_banner.png`），便于以后按需重新生成或替换。

## 规则约定

- 15×15 交叉点落子，黑先白后。
- 横/竖/斜连续 ≥5 即胜；无禁手，长连也算赢。
- 棋盘下满且无人五连为平局。
- 悔棋：双人回退 1 手；人机回退到玩家回合（通常 2 手）。

## 工程结构

```
app/src/main/java/com/zcc/gomoku/
  MainActivity.kt
  GomokuView.kt          // 页面状态机 + 绘制 + 交互
  input/GamepadInput.kt  // 手柄（后续移植）
  audio/SoundEffects.kt  // 落子 / 胜利音效
  model/
    Stone.kt             // SIZE / 棋子常量
    GomokuRules.kt       // 五连 / 平局判定
    GomokuBoard.kt       // 棋盘、落子、悔棋
    AiEngine.kt          // 必杀检查 + negamax/alpha-beta + 棋型评估
  data/
    GameState.kt             // 未完成对局快照 + 文本编解码
    GameStateRepository.kt   // 单槽存档（SharedPreferences）
    MatchRecord.kt           // 战绩记录 + 文本编解码
    MatchHistoryRepository.kt// 最近 50 局战绩
app/src/test/...         // 规则 / AI / 编解码单测
tools/gen_banner.py      // 生成 TV 横幅占位图
```
