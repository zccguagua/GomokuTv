package com.zcc.gomoku.model

/** 对战模式。双人同屏不选择先手，默认黑先。 */
enum class GameMode { VS_HUMAN, VS_AI }

/** 人机难度：对应 [AiEngine] 的搜索深度 / 时间预算（2 / 4 / 6 层）。 */
enum class AiLevel(val label: String) {
    EASY("简单"),
    MEDIUM("中等"),
    HARD("困难"),
}
