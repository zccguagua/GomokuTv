package com.zcc.gomoku

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.os.SystemClock
import android.view.KeyEvent
import android.view.View
import com.zcc.gomoku.audio.SoundEffects
import com.zcc.gomoku.data.GameSnapshot
import com.zcc.gomoku.data.GameStateRepository
import com.zcc.gomoku.data.MatchHistoryRepository
import com.zcc.gomoku.data.MatchRecord
import com.zcc.gomoku.model.AiEngine
import com.zcc.gomoku.model.AiLevel
import com.zcc.gomoku.model.CELL_COUNT
import com.zcc.gomoku.model.GameMode
import com.zcc.gomoku.model.GomokuBoard
import com.zcc.gomoku.model.GomokuRules
import com.zcc.gomoku.model.SIZE
import com.zcc.gomoku.model.Stone
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.min
import kotlin.math.roundToInt

private enum class Page { HOME, GAME, RESULT, HISTORY }
private enum class HomeRow { CONTINUE, MODE, LEVEL, FIRST, START, HISTORY }
private enum class ConfirmKind { NONE, UNDO, RESTART, NEW_GAME, EXIT }

class GomokuView(context: Context, private val exitApp: () -> Unit) : View(context) {
    private val ink = Color.rgb(8, 19, 29)
    private val panel = Color.rgb(16, 37, 53)
    private val panelLight = Color.rgb(24, 54, 74)
    private val mint = Color.rgb(86, 214, 201)
    private val cream = Color.rgb(244, 240, 232)
    private val muted = Color.rgb(157, 176, 188)
    private val gold = Color.rgb(255, 208, 106)
    private val wood = Color.rgb(226, 190, 128)
    private val woodEdge = Color.rgb(122, 84, 42)
    private val line = Color.rgb(58, 44, 26)
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)

    private val board = GomokuBoard()
    private val gameState = GameStateRepository(context.applicationContext)
    private val history = MatchHistoryRepository(context.applicationContext)
    private val sounds = SoundEffects(context.applicationContext)

    private var page = Page.HOME
    private var cursor = GomokuRules.index(SIZE / 2, SIZE / 2)

    private var mode = GameMode.VS_HUMAN
    private var aiLevel = AiLevel.MEDIUM
    private var aiFirst = false

    private var homeRow = HomeRow.MODE
    private var buttonsFocused = false
    private var buttonFocus = 0
    private var confirm = ConfirmKind.NONE
    private var confirmOk = false
    private var aiThinking = false
    private var resultFocus = 0

    private var hasSave = false
    private var historyFocus = 0
    private var historyRecords: List<MatchRecord> = emptyList()
    private var lastRecord: MatchRecord? = null
    private val clockFormat = SimpleDateFormat("MM-dd HH:mm", Locale.getDefault())

    /** 计时：startedAt 为 0 表示暂停，否则是当前计时段的开始时刻。 */
    private var startedAt = 0L
    private var accumulatedMillis = 0L

    /** AI 计算放在单线程池里，避免 1~2 秒的搜索卡住遥控器输入。 */
    private val aiExecutor = java.util.concurrent.Executors.newSingleThreadExecutor()

    /** 每次开新一局 / 悔棋 / 回首页都会自增，用来丢弃已经过期的 AI 计算结果。 */
    private var aiGeneration = 0

    init {
        isFocusable = true
        isFocusableInTouchMode = true
        historyRecords = history.records()
        refreshSaveFlag()
        if (hasSave) homeRow = HomeRow.CONTINUE
    }

    private val humanStone: Int
        get() = if (mode == GameMode.VS_AI && aiFirst) Stone.WHITE else Stone.BLACK
    private val aiStone: Int get() = Stone.opposite(humanStone)

    private fun homes(): List<HomeRow> {
        val rows = ArrayList<HomeRow>(6)
        if (hasSave) rows.add(HomeRow.CONTINUE)
        rows.add(HomeRow.MODE)
        if (mode == GameMode.VS_AI) {
            rows.add(HomeRow.LEVEL)
            rows.add(HomeRow.FIRST)
        }
        rows.add(HomeRow.START)
        rows.add(HomeRow.HISTORY)
        return rows
    }

    private fun focusIndex(rows: List<HomeRow>): Int = rows.indexOf(homeRow).coerceAtLeast(0)

    override fun onDetachedFromWindow() {
        pauseTimer()
        saveProgress()
        cancelAi()
        stopTicker()
        aiExecutor.shutdownNow()
        sounds.release()
        super.onDetachedFromWindow()
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val scale = min(width / DESIGN_WIDTH, height / DESIGN_HEIGHT)
        canvas.save()
        canvas.translate((width - DESIGN_WIDTH * scale) / 2f, (height - DESIGN_HEIGHT * scale) / 2f)
        canvas.scale(scale, scale)
        drawBackground(canvas)
        when (page) {
            Page.HOME -> drawHome(canvas)
            Page.GAME -> drawGame(canvas)
            Page.RESULT -> drawResult(canvas)
            Page.HISTORY -> drawHistory(canvas)
        }
        if (confirm != ConfirmKind.NONE) drawConfirm(canvas)
        canvas.restore()
    }

    fun handleKey(keyCode: Int): Boolean {
        val handled = when (page) {
            Page.HOME -> handleHomeKey(keyCode)
            Page.GAME -> handleGameKey(keyCode)
            Page.RESULT -> handleResultKey(keyCode)
            Page.HISTORY -> handleHistoryKey(keyCode)
        }
        if (handled) invalidate()
        return handled
    }

    private fun handleTap(x: Float, y: Float): Boolean {
        val handled = when (page) {
            Page.HOME -> handleHomeTap(x, y)
            Page.GAME -> handleGameTap(x, y)
            Page.RESULT -> handleResultTap(x, y)
            Page.HISTORY -> handleHistoryTap(x, y)
        }
        if (handled) invalidate()
        return handled
    }

    override fun onTouchEvent(event: android.view.MotionEvent): Boolean {
        if (event.action == android.view.MotionEvent.ACTION_UP) {
            performClick()
            val scale = min(width / DESIGN_WIDTH, height / DESIGN_HEIGHT)
            if (scale > 0f) {
                val px = (event.x - (width - DESIGN_WIDTH * scale) / 2f) / scale
                val py = (event.y - (height - DESIGN_HEIGHT * scale) / 2f) / scale
                handleTap(px, py)
            }
        }
        return true
    }

    override fun performClick(): Boolean = super.performClick()

    // ---------------------------------------------------------------- home

    private fun homeRowRect(index: Int, count: Int): RectF {
        val h = 88f
        val gap = 14f
        val top = 340f
        val y = top + index * (h + gap)
        return RectF(560f, y, 1360f, y + h)
    }

    private fun handleHomeKey(keyCode: Int): Boolean {
        if (confirm != ConfirmKind.NONE) return handleConfirmKey(keyCode)
        val rows = homes()
        val index = focusIndex(rows)
        when (keyCode) {
            KeyEvent.KEYCODE_DPAD_UP -> homeRow = rows[(index - 1).coerceAtLeast(0)]
            KeyEvent.KEYCODE_DPAD_DOWN -> homeRow = rows[(index + 1).coerceAtMost(rows.size - 1)]
            KeyEvent.KEYCODE_DPAD_LEFT -> adjustHome(homeRow, -1)
            KeyEvent.KEYCODE_DPAD_RIGHT -> adjustHome(homeRow, 1)
            KeyEvent.KEYCODE_DPAD_CENTER, KeyEvent.KEYCODE_ENTER, KeyEvent.KEYCODE_NUMPAD_ENTER ->
                activateHome(homeRow)

            KeyEvent.KEYCODE_BACK -> {
                confirm = ConfirmKind.EXIT
                confirmOk = false
            }

            else -> return false
        }
        return true
    }

    private fun adjustHome(row: HomeRow, dir: Int) {
        when (row) {
            HomeRow.MODE -> mode = if (mode == GameMode.VS_HUMAN) GameMode.VS_AI else GameMode.VS_HUMAN
            HomeRow.LEVEL -> {
                val levels = AiLevel.entries
                aiLevel = levels[(aiLevel.ordinal + dir + levels.size) % levels.size]
            }

            HomeRow.FIRST -> aiFirst = !aiFirst
            HomeRow.CONTINUE, HomeRow.START, HomeRow.HISTORY -> Unit
        }
    }

    private fun activateHome(row: HomeRow) {
        when (row) {
            HomeRow.MODE, HomeRow.FIRST, HomeRow.LEVEL -> adjustHome(row, 1)
            HomeRow.START -> if (hasSave) openConfirm(ConfirmKind.NEW_GAME) else startGame()
            HomeRow.CONTINUE -> continueGame()
            HomeRow.HISTORY -> showHistory()
        }
    }

    private fun handleHomeTap(x: Float, y: Float): Boolean {
        if (confirm != ConfirmKind.NONE) return handleConfirmTap(x, y)
        val rows = homes()
        rows.forEachIndexed { index, row ->
            if (homeRowRect(index, rows.size).contains(x, y)) {
                homeRow = row
                activateHome(row)
                return true
            }
        }
        return false
    }

    // ---------------------------------------------------------------- game lifecycle

    private fun startGame() {
        cancelAi()
        board.reset()
        cursor = GomokuRules.index(SIZE / 2, SIZE / 2)
        buttonsFocused = false
        buttonFocus = 0
        aiThinking = false
        confirm = ConfirmKind.NONE
        lastRecord = null
        gameState.clear()
        hasSave = false
        resetTimer()
        page = Page.GAME
        startTicker()
        if (mode == GameMode.VS_AI && aiFirst) scheduleAi()
        invalidate()
    }

    /** 从存档恢复上一局；存档损坏或其实已经结束时丢掉存档并留在首页。 */
    private fun continueGame() {
        val snapshot = gameState.load() ?: run {
            refreshSaveFlag()
            return
        }
        board.reset()
        for (index in snapshot.moves) {
            if (!board.place(index)) {
                gameState.clear()
                refreshSaveFlag()
                invalidate()
                return
            }
        }
        if (board.isOver) {
            gameState.clear()
            refreshSaveFlag()
            invalidate()
            return
        }

        cancelAi()
        mode = snapshot.mode
        aiLevel = snapshot.aiLevel
        aiFirst = snapshot.aiFirst
        cursor = board.lastMove?.index ?: GomokuRules.index(SIZE / 2, SIZE / 2)
        buttonsFocused = false
        buttonFocus = 0
        confirm = ConfirmKind.NONE
        aiThinking = false
        accumulatedMillis = snapshot.elapsedMillis
        startedAt = SystemClock.elapsedRealtime()
        page = Page.GAME
        startTicker()
        if (mode == GameMode.VS_AI && board.currentStone == aiStone) scheduleAi()
        invalidate()
    }

    private fun showHome() {
        cancelAi()
        pauseTimer()
        saveProgress()
        stopTicker()
        confirm = ConfirmKind.NONE
        buttonsFocused = false
        aiThinking = false
        page = Page.HOME
        refreshSaveFlag()
        if (homeRow == HomeRow.CONTINUE && !hasSave) homeRow = HomeRow.MODE
        invalidate()
    }

    private fun showHistory() {
        historyRecords = history.records()
        historyFocus = 0
        page = Page.HISTORY
        invalidate()
    }

    private fun tryPlace(index: Int) {
        if (page != Page.GAME || board.isOver) return
        if (mode == GameMode.VS_AI && (aiThinking || board.currentStone != humanStone)) return
        if (board.stoneAt(index) != Stone.EMPTY) return
        if (!board.place(index)) return
        cursor = index
        afterMove()
    }

    private fun afterMove() {
        if (board.isOver) {
            sounds.playVictory()
            finishGame()
            return
        }
        sounds.playMove()
        saveProgress()
        if (mode == GameMode.VS_AI && board.currentStone == aiStone) scheduleAi()
    }

    /** 一局结束：停表、清存档、写入历史战绩，然后展示结算页。 */
    private fun finishGame() {
        page = Page.RESULT
        buttonsFocused = false
        resultFocus = 0
        pauseTimer()
        stopTicker()
        val record = MatchRecord(
            mode = mode,
            aiLevel = aiLevel,
            aiFirst = aiFirst,
            winner = board.winner,
            moves = board.moves.size,
            durationMillis = currentElapsedMillis(),
            finishedAt = System.currentTimeMillis(),
        )
        lastRecord = record
        historyRecords = history.append(record)
        gameState.clear()
        hasSave = false
        invalidate()
    }

    private fun saveProgress() {
        if (page != Page.GAME || board.isOver || board.isEmpty()) return
        gameState.save(
            GameSnapshot(
                mode = mode,
                aiLevel = aiLevel,
                aiFirst = aiFirst,
                elapsedMillis = currentElapsedMillis(),
                moves = board.moves.map { it.index },
                updatedAt = System.currentTimeMillis(),
            )
        )
        hasSave = true
    }

    private fun refreshSaveFlag() {
        hasSave = gameState.hasSave()
    }

    private fun openConfirm(kind: ConfirmKind) {
        confirm = kind
        confirmOk = false
    }

    // ---------------------------------------------------------------- timer

    private fun currentElapsedMillis(): Long =
        accumulatedMillis + if (startedAt > 0L) SystemClock.elapsedRealtime() - startedAt else 0L

    private fun resetTimer() {
        accumulatedMillis = 0L
        startedAt = SystemClock.elapsedRealtime()
    }

    private fun pauseTimer() {
        if (startedAt > 0L) {
            accumulatedMillis += SystemClock.elapsedRealtime() - startedAt
            startedAt = 0L
        }
    }

    private fun resumeTimer() {
        if (startedAt == 0L) startedAt = SystemClock.elapsedRealtime()
    }

    private fun formatDuration(millis: Long): String {
        val totalSeconds = (millis / 1000L).coerceAtLeast(0L)
        val hours = totalSeconds / 3600
        val minutes = (totalSeconds % 3600) / 60
        val seconds = totalSeconds % 60
        return if (hours > 0) {
            String.format(Locale.ROOT, "%d:%02d:%02d", hours, minutes, seconds)
        } else {
            String.format(Locale.ROOT, "%02d:%02d", minutes, seconds)
        }
    }

    /** 每秒重绘一次，让游戏里的计时器走动。 */
    private val ticker = object : Runnable {
        override fun run() {
            if (page != Page.GAME) return
            invalidate()
            postDelayed(this, CLOCK_TICK_MS)
        }
    }

    private fun startTicker() {
        removeCallbacks(ticker)
        postDelayed(ticker, CLOCK_TICK_MS)
    }

    private fun stopTicker() {
        removeCallbacks(ticker)
    }

    // ---------------------------------------------------------------- host lifecycle

    /** Activity 进入后台：停表、存档，并放弃正在进行的 AI 计算。 */
    fun onHostPause() {
        if (page != Page.GAME || board.isOver) return
        pauseTimer()
        saveProgress()
        cancelAi()
        stopTicker()
    }

    /** Activity 回到前台：继续计时；若轮到电脑就重新排队思考。 */
    fun onHostResume() {
        if (page != Page.GAME || board.isOver) return
        resumeTimer()
        startTicker()
        if (mode == GameMode.VS_AI && board.currentStone == aiStone && !aiThinking) scheduleAi()
    }

    /** 延迟一点点再思考，让「电脑思考中…」可被看到，也避免连按误触发。 */
    private val aiDelay = Runnable { launchAi() }

    private fun scheduleAi() {
        if (aiThinking) return
        aiThinking = true
        removeCallbacks(aiDelay)
        postDelayed(aiDelay, AI_THINK_DELAY_MS)
        invalidate()
    }

    /** 把当前盘面快照交给后台线程搜索，算完再回主线程落子。 */
    private fun launchAi() {
        if (page != Page.GAME || mode != GameMode.VS_AI || board.isOver || board.currentStone != aiStone) {
            aiThinking = false
            invalidate()
            return
        }
        val generation = ++aiGeneration
        val snapshot = board.boardCopy()
        val stone = aiStone
        val level = aiLevel
        aiExecutor.execute {
            val move = runCatching { AiEngine.chooseMove(snapshot, stone, level) }.getOrDefault(-1)
            post { applyAiMove(generation, move) }
        }
    }

    private fun applyAiMove(generation: Int, move: Int) {
        if (generation != aiGeneration) return
        aiThinking = false
        if (page == Page.GAME && mode == GameMode.VS_AI && !board.isOver &&
            board.currentStone == aiStone && move >= 0 && board.place(move)
        ) {
            cursor = move
            afterMove()
        }
        invalidate()
    }

    /** 作废还没落地的 AI 计算（悔棋 / 重新开始 / 回首页 / 视图销毁时调用）。 */
    private fun cancelAi() {
        aiGeneration++
        removeCallbacks(aiDelay)
        aiThinking = false
    }

    private fun performUndo() {
        if (aiThinking || board.isEmpty()) return
        if (mode == GameMode.VS_AI) {
            board.undo() ?: return
            while (!board.isEmpty() && board.currentStone != humanStone) {
                if (board.undo() == null) break
            }
            if (board.isEmpty() && aiFirst) {
                cursor = GomokuRules.index(SIZE / 2, SIZE / 2)
                page = Page.GAME
                scheduleAi()
                saveAfterUndo()
                return
            }
        } else {
            board.undo() ?: return
        }
        page = Page.GAME
        board.lastMove?.let { cursor = it.index }
        saveAfterUndo()
    }

    private fun saveAfterUndo() {
        if (board.isEmpty()) {
            gameState.clear()
            hasSave = false
        } else {
            saveProgress()
        }
    }

    private fun canUndo(): Boolean = !aiThinking && !board.isEmpty()

    // ---------------------------------------------------------------- game input

    private fun handleGameKey(keyCode: Int): Boolean {
        if (confirm != ConfirmKind.NONE) return handleConfirmKey(keyCode)

        if (buttonsFocused) {
            when (keyCode) {
                KeyEvent.KEYCODE_DPAD_LEFT -> buttonFocus = (buttonFocus + 2) % 3
                KeyEvent.KEYCODE_DPAD_RIGHT -> buttonFocus = (buttonFocus + 1) % 3
                KeyEvent.KEYCODE_DPAD_UP -> buttonsFocused = false
                KeyEvent.KEYCODE_DPAD_CENTER, KeyEvent.KEYCODE_ENTER, KeyEvent.KEYCODE_NUMPAD_ENTER ->
                    activateGameButton(buttonFocus)

                KeyEvent.KEYCODE_BACK -> buttonsFocused = false
                else -> return false
            }
            return true
        }

        val row = GomokuRules.rowOf(cursor)
        val col = GomokuRules.colOf(cursor)
        when (keyCode) {
            KeyEvent.KEYCODE_DPAD_UP -> cursor = GomokuRules.index((row - 1).coerceAtLeast(0), col)
            KeyEvent.KEYCODE_DPAD_DOWN -> if (row == SIZE - 1) {
                buttonsFocused = true
                buttonFocus = 0
            } else {
                cursor = GomokuRules.index(row + 1, col)
            }

            KeyEvent.KEYCODE_DPAD_LEFT -> cursor = GomokuRules.index(row, (col - 1).coerceAtLeast(0))
            KeyEvent.KEYCODE_DPAD_RIGHT -> cursor = GomokuRules.index(row, (col + 1).coerceAtMost(SIZE - 1))
            KeyEvent.KEYCODE_DPAD_CENTER, KeyEvent.KEYCODE_ENTER, KeyEvent.KEYCODE_NUMPAD_ENTER ->
                tryPlace(cursor)

            KeyEvent.KEYCODE_BACK -> showHome()
            else -> return false
        }
        return true
    }

    private fun activateGameButton(index: Int) {
        when (index) {
            0 -> if (canUndo()) {
                confirm = ConfirmKind.UNDO
                confirmOk = false
            }

            1 -> {
                confirm = ConfirmKind.RESTART
                confirmOk = false
            }

            else -> showHome()
        }
    }

    private fun handleGameTap(x: Float, y: Float): Boolean {
        if (confirm != ConfirmKind.NONE) return handleConfirmTap(x, y)
        repeat(3) { index ->
            if (gameButtonRect(index).contains(x, y)) {
                buttonsFocused = true
                buttonFocus = index
                activateGameButton(index)
                return true
            }
        }
        val cell = boardCellAt(x, y) ?: return false
        cursor = cell
        tryPlace(cell)
        return true
    }

    private fun boardCellAt(x: Float, y: Float): Int? {
        val cell = BOARD_SIZE / (SIZE - 1)
        if (x < BOARD_LEFT - cell || x > BOARD_LEFT + BOARD_SIZE + cell ||
            y < BOARD_TOP - cell || y > BOARD_TOP + BOARD_SIZE + cell
        ) {
            return null
        }
        val col = ((x - BOARD_LEFT) / cell).roundToInt()
        val row = ((y - BOARD_TOP) / cell).roundToInt()
        if (row !in 0 until SIZE || col !in 0 until SIZE) return null
        return GomokuRules.index(row, col)
    }

    // ---------------------------------------------------------------- confirm / result

    private fun handleConfirmKey(keyCode: Int): Boolean {
        when (keyCode) {
            KeyEvent.KEYCODE_DPAD_LEFT, KeyEvent.KEYCODE_DPAD_RIGHT,
            KeyEvent.KEYCODE_DPAD_UP, KeyEvent.KEYCODE_DPAD_DOWN -> confirmOk = !confirmOk

            KeyEvent.KEYCODE_DPAD_CENTER, KeyEvent.KEYCODE_ENTER, KeyEvent.KEYCODE_NUMPAD_ENTER -> {
                val kind = confirm
                confirm = ConfirmKind.NONE
                performConfirm(kind)
            }

            KeyEvent.KEYCODE_BACK -> confirm = ConfirmKind.NONE
            else -> return false
        }
        return true
    }

    private fun handleConfirmTap(x: Float, y: Float): Boolean {
        if (confirmCancelRect().contains(x, y)) {
            confirm = ConfirmKind.NONE
            return true
        }
        if (confirmOkRect().contains(x, y)) {
            val kind = confirm
            confirm = ConfirmKind.NONE
            performConfirm(kind)
            return true
        }
        return true
    }

    private fun performConfirm(kind: ConfirmKind) {
        when (kind) {
            ConfirmKind.UNDO -> performUndo()
            ConfirmKind.RESTART -> startGame()
            ConfirmKind.NEW_GAME -> startGame()
            ConfirmKind.EXIT -> exitApp()
            ConfirmKind.NONE -> Unit
        }
    }

    private fun handleResultKey(keyCode: Int): Boolean {
        when (keyCode) {
            KeyEvent.KEYCODE_DPAD_LEFT, KeyEvent.KEYCODE_DPAD_RIGHT -> resultFocus = 1 - resultFocus
            KeyEvent.KEYCODE_DPAD_CENTER, KeyEvent.KEYCODE_ENTER, KeyEvent.KEYCODE_NUMPAD_ENTER ->
                if (resultFocus == 0) startGame() else showHome()

            KeyEvent.KEYCODE_BACK -> showHome()
            else -> return false
        }
        return true
    }

    private fun handleResultTap(x: Float, y: Float): Boolean {
        if (resultReplayRect().contains(x, y)) {
            resultFocus = 0
            startGame()
            return true
        }
        if (resultHomeRect().contains(x, y)) {
            resultFocus = 1
            showHome()
            return true
        }
        return false
    }

    // ---------------------------------------------------------------- history

    private fun handleHistoryKey(keyCode: Int): Boolean {
        val count = historyRecords.size
        when (keyCode) {
            KeyEvent.KEYCODE_DPAD_UP ->
                if (count > 0) historyFocus = (historyFocus - 1).coerceAtLeast(0)

            KeyEvent.KEYCODE_DPAD_DOWN ->
                if (count > 0) historyFocus = (historyFocus + 1).coerceAtMost(count - 1)

            KeyEvent.KEYCODE_BACK -> showHome()
            else -> return false
        }
        return true
    }

    private fun handleHistoryTap(x: Float, y: Float): Boolean {
        val start = historyWindowStart()
        for (slot in 0 until HISTORY_VISIBLE) {
            val index = start + slot
            if (index >= historyRecords.size) break
            if (historyRowRect(slot).contains(x, y)) {
                historyFocus = index
                return true
            }
        }
        return false
    }

    private fun historyWindowStart(): Int =
        if (historyFocus < HISTORY_VISIBLE) 0 else historyFocus - HISTORY_VISIBLE + 1

    // ---------------------------------------------------------------- drawing

    private fun drawBackground(canvas: Canvas) {
        canvas.drawColor(ink)
        paint.style = Paint.Style.FILL
        paint.color = panel
        canvas.drawCircle(110f, 25f, 390f, paint)
        paint.color = Color.argb(15, 86, 214, 201)
        canvas.drawCircle(1760f, 970f, 500f, paint)
    }

    private fun drawHome(canvas: Canvas) {
        textCenter(canvas, "五子棋", 960f, 240f, 96f, cream, true)
        textCenter(canvas, "离线 · 15×15", 960f, 296f, 30f, mint)
        val rows = homes()
        rows.forEachIndexed { index, row ->
            val rect = homeRowRect(index, rows.size)
            val focused = row == homeRow
            if (row == HomeRow.START) {
                drawButton(canvas, rect, "开始游戏", focused, true, true)
            } else {
                drawOptionRow(canvas, rect, homeLabel(row), homeValue(row), focused)
            }
        }
        textCenter(canvas, "方向键选择 · 左右切换 · 确定开始", 960f, 1020f, 24f, muted)
    }

    private fun homeLabel(row: HomeRow): String = when (row) {
        HomeRow.CONTINUE -> "继续对局"
        HomeRow.MODE -> "对战模式"
        HomeRow.LEVEL -> "AI 难度"
        HomeRow.FIRST -> "先手"
        HomeRow.START -> ""
        HomeRow.HISTORY -> "历史战绩"
    }

    private fun homeValue(row: HomeRow): String = when (row) {
        HomeRow.CONTINUE -> continueSummary()
        HomeRow.MODE -> if (mode == GameMode.VS_HUMAN) "双人同屏" else "人机对战"
        HomeRow.LEVEL -> aiLevel.label
        HomeRow.FIRST -> if (aiFirst) "电脑先手" else "玩家先手"
        HomeRow.START -> ""
        HomeRow.HISTORY -> "共 ${historyRecords.size} 局"
    }

    private fun continueSummary(): String {
        val snapshot = gameState.load() ?: return ""
        val who = if (snapshot.mode == GameMode.VS_HUMAN) "双人" else "人机·${snapshot.aiLevel.label}"
        return "$who · ${snapshot.moves.size} 手 · ${formatDuration(snapshot.elapsedMillis)}"
    }

    private fun drawOptionRow(canvas: Canvas, rect: RectF, label: String, value: String, focused: Boolean) {
        rounded(canvas, rect.left, rect.top, rect.right, rect.bottom, 18f, if (focused) mint else panel)
        if (focused) strokeRound(canvas, rect.left, rect.top, rect.right, rect.bottom, 18f, cream, 5f)
        val labelColor = if (focused) ink else cream
        val valueColor = if (focused) ink else mint
        text(canvas, label, rect.left + 34f, rect.top + 62f, 34f, labelColor, true)
        text(canvas, value, rect.right - 34f, rect.top + 62f, 34f, valueColor, true, Paint.Align.RIGHT)
    }

    private fun drawGame(canvas: Canvas) {
        drawBoard(canvas, showCursor = true)

        text(canvas, "五子棋", 1080f, 140f, 44f, cream, true)
        text(canvas, turnText(), 1080f, 210f, 34f, mint, true)
        text(canvas, "手数 ${board.moves.size}", 1080f, 258f, 26f, muted)
        text(canvas, "用时 ${formatDuration(currentElapsedMillis())}", 1080f, 300f, 26f, muted)
        text(canvas, modeText(), 1080f, 342f, 26f, muted)

        val labels = listOf("悔棋", "重新开始", "返回首页")
        val enabled = listOf(canUndo(), true, true)
        for (i in 0..2) {
            val focused = buttonsFocused && buttonFocus == i
            drawButton(canvas, gameButtonRect(i), labels[i], focused, i == 0, enabled[i])
        }

        text(canvas, "方向键移动 · 确定落子", 1080f, 840f, 24f, muted)
        text(canvas, "棋盘最下排按下进入按钮区", 1080f, 884f, 24f, muted)
        text(canvas, "返回键回首页", 1080f, 928f, 24f, muted)
    }

    private fun turnText(): String {
        if (aiThinking) return "电脑思考中…"
        if (board.isOver) return "对局结束"
        return if (mode == GameMode.VS_AI) {
            if (board.currentStone == humanStone) "你的回合（${stoneName(humanStone)}）"
            else "电脑回合（${stoneName(aiStone)}）"
        } else {
            "轮到 ${stoneName(board.currentStone)}"
        }
    }

    private fun modeText(): String =
        if (mode == GameMode.VS_AI) {
            "人机 · ${aiLevel.label} · ${if (aiFirst) "电脑先手" else "玩家先手"}"
        } else {
            "双人同屏"
        }

    private fun stoneName(stone: Int): String = if (stone == Stone.BLACK) "黑棋" else "白棋"

    private fun drawBoard(canvas: Canvas, showCursor: Boolean) {
        val left = BOARD_LEFT
        val top = BOARD_TOP
        val size = BOARD_SIZE
        val cell = size / (SIZE - 1)

        paint.style = Paint.Style.FILL
        paint.color = woodEdge
        canvas.drawRect(left - cell, top - cell, left + size + cell, top + size + cell, paint)
        paint.color = wood
        canvas.drawRect(
            left - cell + 6f, top - cell + 6f,
            left + size + cell - 6f, top + size + cell - 6f, paint
        )

        paint.color = line
        paint.strokeWidth = 2f
        for (i in 0 until SIZE) {
            val x = left + i * cell
            canvas.drawLine(x, top, x, top + size, paint)
            val y = top + i * cell
            canvas.drawLine(left, y, left + size, y, paint)
        }

        paint.style = Paint.Style.FILL
        paint.color = line
        listOf(3 to 3, 3 to 11, 11 to 3, 11 to 11, 7 to 7).forEach { (r, c) ->
            canvas.drawCircle(left + c * cell, top + r * cell, 6f, paint)
        }

        val radius = cell * 0.44f
        for (i in 0 until CELL_COUNT) {
            val stone = board.stoneAt(i)
            if (stone == Stone.EMPTY) continue
            val cx = left + GomokuRules.colOf(i) * cell
            val cy = top + GomokuRules.rowOf(i) * cell
            if (stone == Stone.BLACK) {
                paint.style = Paint.Style.FILL
                paint.color = Color.rgb(24, 26, 30)
                canvas.drawCircle(cx, cy, radius, paint)
                paint.color = Color.argb(70, 255, 255, 255)
                canvas.drawCircle(cx - radius * 0.3f, cy - radius * 0.3f, radius * 0.35f, paint)
            } else {
                paint.style = Paint.Style.FILL
                paint.color = Color.rgb(244, 242, 236)
                canvas.drawCircle(cx, cy, radius, paint)
                paint.style = Paint.Style.STROKE
                paint.strokeWidth = 2f
                paint.color = Color.rgb(120, 120, 120)
                canvas.drawCircle(cx, cy, radius, paint)
                paint.style = Paint.Style.FILL
            }
        }

        board.lastMove?.let { move ->
            val cx = left + GomokuRules.colOf(move.index) * cell
            val cy = top + GomokuRules.rowOf(move.index) * cell
            paint.style = Paint.Style.FILL
            paint.color = gold
            canvas.drawCircle(cx, cy, radius * 0.22f, paint)
        }

        board.winningLine?.let { winning ->
            paint.style = Paint.Style.STROKE
            paint.strokeWidth = 5f
            paint.color = gold
            for (index in winning) {
                val cx = left + GomokuRules.colOf(index) * cell
                val cy = top + GomokuRules.rowOf(index) * cell
                canvas.drawCircle(cx, cy, radius + 4f, paint)
            }
            paint.style = Paint.Style.FILL
        }

        if (showCursor) {
            val cx = left + GomokuRules.colOf(cursor) * cell
            val cy = top + GomokuRules.rowOf(cursor) * cell
            val half = cell * 0.46f
            strokeRound(canvas, cx - half, cy - half, cx + half, cy + half, 8f, mint, 4f)
        }
    }

    private fun drawResult(canvas: Canvas) {
        drawBoard(canvas, showCursor = false)
        paint.style = Paint.Style.FILL
        paint.color = Color.argb(190, 8, 19, 29)
        canvas.drawRect(0f, 0f, DESIGN_WIDTH, DESIGN_HEIGHT, paint)

        rounded(canvas, 480f, 280f, 1440f, 800f, 32f, panel)
        strokeRound(canvas, 480f, 280f, 1440f, 800f, 32f, panelLight, 4f)
        textCenter(canvas, "对局结束", 960f, 390f, 52f, cream, true)
        textCenter(canvas, winnerText(), 960f, 478f, 64f, mint, true)
        textCenter(canvas, resultDetailText(), 960f, 552f, 30f, muted)

        val replayFocused = resultFocus == 0
        drawButton(canvas, resultReplayRect(), "再来一局", replayFocused, true, true)
        drawButton(canvas, resultHomeRect(), "返回首页", !replayFocused, false, true)
    }

    private fun resultDetailText(): String {
        val record = lastRecord
        if (record != null) {
            return "${matchModeText(record)} · ${record.moves} 手 · 用时 ${formatDuration(record.durationMillis)}"
        }
        return "${modeText()} · ${board.moves.size} 手 · 用时 ${formatDuration(currentElapsedMillis())}"
    }

    private fun matchModeText(record: MatchRecord): String =
        if (record.mode == GameMode.VS_HUMAN) {
            "双人同屏"
        } else {
            "人机 · ${record.aiLevel.label} · ${if (record.aiFirst) "电脑先手" else "玩家先手"}"
        }

    // ---------------------------------------------------------------- history drawing

    private fun drawHistory(canvas: Canvas) {
        textCenter(canvas, "历史战绩", 960f, 170f, 64f, cream, true)
        textCenter(
            canvas,
            if (historyRecords.isEmpty()) "还没有对局记录" else "最近 ${historyRecords.size} 局",
            960f, 216f, 26f, muted
        )

        if (historyRecords.isEmpty()) {
            textCenter(canvas, "下完一局后这里会显示结果", 960f, 520f, 38f, muted)
        } else {
            val start = historyWindowStart()
            for (slot in 0 until HISTORY_VISIBLE) {
                val index = start + slot
                if (index >= historyRecords.size) break
                drawHistoryRow(canvas, historyRowRect(slot), historyRecords[index], index == historyFocus)
            }
        }

        textCenter(canvas, "方向键浏览 · 返回键回首页", 960f, 1020f, 24f, muted)
    }

    private fun drawHistoryRow(canvas: Canvas, rect: RectF, record: MatchRecord, focused: Boolean) {
        rounded(canvas, rect.left, rect.top, rect.right, rect.bottom, 16f, if (focused) mint else panel)
        if (focused) strokeRound(canvas, rect.left, rect.top, rect.right, rect.bottom, 16f, cream, 4f)
        val primary = if (focused) ink else cream
        val secondary = if (focused) ink else muted
        val accent = if (focused) ink else gold

        text(canvas, clockFormat.format(Date(record.finishedAt)), rect.left + 30f, rect.top + 56f, 26f, secondary)
        text(canvas, matchModeText(record), rect.left + 320f, rect.top + 56f, 28f, primary)
        text(canvas, resultLabel(record), rect.left + 900f, rect.top + 58f, 30f, accent, true)
        text(
            canvas,
            "${record.moves} 手 · ${formatDuration(record.durationMillis)}",
            rect.right - 30f, rect.top + 56f, 26f, secondary, false, Paint.Align.RIGHT
        )
    }

    private fun resultLabel(record: MatchRecord): String = when (record.winner) {
        Stone.BLACK -> "黑棋胜"
        Stone.WHITE -> "白棋胜"
        else -> "平局"
    }

    private fun winnerText(): String = when {
        board.winner == Stone.BLACK -> "黑棋胜"
        board.winner == Stone.WHITE -> "白棋胜"
        else -> "平局"
    }

    private fun drawConfirm(canvas: Canvas) {
        paint.style = Paint.Style.FILL
        paint.color = Color.argb(215, 8, 19, 29)
        canvas.drawRect(0f, 0f, DESIGN_WIDTH, DESIGN_HEIGHT, paint)

        rounded(canvas, 560f, 360f, 1360f, 720f, 30f, panel)
        strokeRound(canvas, 560f, 360f, 1360f, 720f, 30f, panelLight, 4f)
        textCenter(canvas, confirmTitle(), 960f, 470f, 50f, cream, true)
        textCenter(canvas, confirmMessage(), 960f, 530f, 28f, muted)

        drawButton(canvas, confirmCancelRect(), "取消", !confirmOk, false, true)
        drawButton(canvas, confirmOkRect(), "确定", confirmOk, true, true)
    }

    private fun confirmTitle(): String = when (confirm) {
        ConfirmKind.UNDO -> "悔棋？"
        ConfirmKind.RESTART -> "重新开始？"
        ConfirmKind.NEW_GAME -> "开始新对局？"
        ConfirmKind.EXIT -> "退出应用？"
        ConfirmKind.NONE -> ""
    }

    private fun confirmMessage(): String = when (confirm) {
        ConfirmKind.UNDO -> "将撤销最近的一手。"
        ConfirmKind.RESTART -> "将清空当前棋局。"
        ConfirmKind.NEW_GAME -> "未完成的对局会被覆盖。"
        ConfirmKind.EXIT -> "未完成的对局会自动保存。"
        ConfirmKind.NONE -> ""
    }

    // ---------------------------------------------------------------- geometry

    private fun gameButtonRect(index: Int): RectF =
        RectF(1050f, 430f + index * 120f, 1824f, 430f + index * 120f + 96f)

    private fun confirmCancelRect(): RectF = RectF(610f, 590f, 930f, 690f)
    private fun confirmOkRect(): RectF = RectF(1000f, 590f, 1320f, 690f)
    private fun resultReplayRect(): RectF = RectF(620f, 620f, 940f, 720f)
    private fun resultHomeRect(): RectF = RectF(980f, 620f, 1300f, 720f)

    private fun historyRowRect(slot: Int): RectF {
        val top = 268f + slot * (HISTORY_ROW_HEIGHT + HISTORY_ROW_GAP)
        return RectF(180f, top, 1740f, top + HISTORY_ROW_HEIGHT)
    }

    // ---------------------------------------------------------------- primitives

    private fun drawButton(
        canvas: Canvas, rect: RectF, label: String, focused: Boolean, primary: Boolean, enabled: Boolean,
    ) {
        val background = when {
            !enabled -> panel
            primary || focused -> mint
            else -> panelLight
        }
        rounded(canvas, rect.left, rect.top, rect.right, rect.bottom, 18f, background)
        if (focused) strokeRound(canvas, rect.left, rect.top, rect.right, rect.bottom, 18f, cream, 6f)
        val textColor = when {
            !enabled -> muted
            primary || focused -> ink
            else -> cream
        }
        textCenter(
            canvas,
            label,
            (rect.left + rect.right) / 2f,
            (rect.top + rect.bottom) / 2f + 12f,
            34f,
            textColor,
            true
        )
    }

    private fun text(
        canvas: Canvas, value: String, x: Float, baseline: Float, size: Float, color: Int,
        bold: Boolean = false, align: Paint.Align = Paint.Align.LEFT,
    ) {
        paint.style = Paint.Style.FILL
        paint.color = color
        paint.textSize = size
        paint.textAlign = align
        paint.typeface = Typeface.create(Typeface.SANS_SERIF, if (bold) Typeface.BOLD else Typeface.NORMAL)
        canvas.drawText(value, x, baseline, paint)
    }

    private fun textCenter(
        canvas: Canvas, value: String, x: Float, baseline: Float, size: Float, color: Int, bold: Boolean = false,
    ) = text(canvas, value, x, baseline, size, color, bold, Paint.Align.CENTER)

    private fun rounded(canvas: Canvas, l: Float, t: Float, r: Float, b: Float, radius: Float, color: Int) {
        paint.style = Paint.Style.FILL
        paint.color = color
        canvas.drawRoundRect(RectF(l, t, r, b), radius, radius, paint)
    }

    private fun strokeRound(
        canvas: Canvas, l: Float, t: Float, r: Float, b: Float, radius: Float, color: Int, width: Float,
    ) {
        paint.style = Paint.Style.STROKE
        paint.strokeWidth = width
        paint.color = color
        canvas.drawRoundRect(RectF(l, t, r, b), radius, radius, paint)
        paint.style = Paint.Style.FILL
    }

    private companion object {
        const val DESIGN_WIDTH = 1920f
        const val DESIGN_HEIGHT = 1080f
        const val BOARD_LEFT = 96f
        const val BOARD_TOP = 96f
        const val BOARD_SIZE = 888f
        const val AI_THINK_DELAY_MS = 300L
        const val CLOCK_TICK_MS = 500L
        const val HISTORY_VISIBLE = 7
        const val HISTORY_ROW_HEIGHT = 84f
        const val HISTORY_ROW_GAP = 12f
    }
}
