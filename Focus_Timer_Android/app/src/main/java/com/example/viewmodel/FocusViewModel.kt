package com.example.viewmodel

import android.app.Application
import android.content.Context
import android.content.Intent
import android.media.AudioManager
import android.media.ToneGenerator
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.alarm.AlarmHelper
import com.example.alarm.AlarmService
import com.example.data.local.AppDatabase
import com.example.data.model.RoutineMode
import com.example.data.model.RoutineSlot
import com.example.data.model.StudySessionEntity
import com.example.data.model.SubjectEntity
import com.example.data.model.WorkTypeEntity
import com.example.data.repository.FocusRepository
import com.example.data.repository.RoutineRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import com.example.ui.theme.AppTheme
import com.example.util.ExamGoal
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class FocusViewModel(application: Application) : AndroidViewModel(application) {

    private val prefs = application.getSharedPreferences("focus_timer_prefs", Context.MODE_PRIVATE)
    private val _isOnboarded = MutableStateFlow(prefs.getBoolean("ft_onboarded", false))
    val isOnboarded: StateFlow<Boolean> = _isOnboarded.asStateFlow()

    fun markOnboarded() {
        if (!_isOnboarded.value) {
            _isOnboarded.value = true
            prefs.edit().putBoolean("ft_onboarded", true).apply()
        }
    }

    private val _currentAppTheme = MutableStateFlow(
        AppTheme.fromId(prefs.getString("app_theme", "dark"))
    )
    val currentAppTheme: StateFlow<AppTheme> = _currentAppTheme.asStateFlow()

    private val _examGoal = MutableStateFlow(
        ExamGoal(
            examName = prefs.getString("exam_goal_name", "Target Exam / Syllabus") ?: "Target Exam / Syllabus",
            targetDate = prefs.getString("exam_goal_date", "") ?: "",
            targetHours = prefs.getFloat("exam_goal_hours", 150f).toDouble(),
            subjectScope = prefs.getStringSet("exam_goal_scope", emptySet()) ?: emptySet()
        )
    )
    val examGoal: StateFlow<ExamGoal> = _examGoal.asStateFlow()

    fun updateExamGoal(name: String, targetDate: String, targetHours: Double, subjectScope: Set<String>) {
        val newGoal = ExamGoal(
            examName = name.ifBlank { "Target Exam / Syllabus" },
            targetDate = targetDate,
            targetHours = targetHours.coerceAtLeast(1.0),
            subjectScope = subjectScope
        )
        _examGoal.value = newGoal
        prefs.edit()
            .putString("exam_goal_name", newGoal.examName)
            .putString("exam_goal_date", newGoal.targetDate)
            .putFloat("exam_goal_hours", newGoal.targetHours.toFloat())
            .putStringSet("exam_goal_scope", newGoal.subjectScope)
            .apply()

        viewModelScope.launch(Dispatchers.IO) {
            try {
                val subs = repository.getAllSubjects().first()
                val wts = repository.getAllWorkTypes().first()
                repository.syncManager.uploadPrefsToCloud(
                    dailyTarget = _dailyTargetMinutes.value,
                    subjects = subs,
                    workTypes = wts
                )
            } catch (e: Exception) {
                // Ignore network/offline error
            }
        }
    }

    fun reloadSettingsAndExamGoal() {
        _dailyTargetMinutes.value = repository.dailyTargetMinutes
        _examGoal.value = repository.getExamGoal()
    }

    fun toggleTheme() {
        val nextTheme = if (_currentAppTheme.value.isLight) AppTheme.OLED_DARK else AppTheme.PURE_WHITE
        setAppTheme(nextTheme)
    }

    fun setAppTheme(theme: AppTheme) {
        _currentAppTheme.value = theme
        prefs.edit().putString("app_theme", theme.id).apply()
        showToast("${theme.displayName} applied")
    }

    private val db = AppDatabase.getInstance(application)
    val repository = FocusRepository(db.studyDao(), application)
    val routineRepository = RoutineRepository(application)

    val routineMode: StateFlow<RoutineMode> = routineRepository.activeMode
    val isTodayHoliday: StateFlow<Boolean> = routineRepository.isTodayHoliday
    val routineAlarmsEnabled: StateFlow<Boolean> = routineRepository.alarmsEnabled
    val routineSlots: StateFlow<List<RoutineSlot>> = routineRepository.slots

    fun setTodayHoliday(isHoliday: Boolean) {
        routineRepository.setTodayHoliday(isHoliday)
        showToast(if (isHoliday) "Today set to Holiday routine" else "Today set to School Day routine")
    }

    fun getNextRoutineAlarmSummary(): String = routineRepository.getNextAlarmSummary()

    fun toggleRoutineAlarms() {
        val next = !routineAlarmsEnabled.value
        routineRepository.setAlarmsEnabled(next)
        showToast(if (next) "Routine alarms enabled" else "Routine alarms paused")
    }

    fun toggleRoutineSlot(slotId: String) {
        routineRepository.toggleSlotEnabled(slotId)
    }

    fun saveRoutineSlot(slot: RoutineSlot) {
        routineRepository.upsertSlot(slot)
        showToast("Routine updated")
    }

    fun deleteRoutineSlot(slotId: String) {
        routineRepository.deleteSlot(slotId)
        showToast("Routine item removed")
    }

    fun resetRoutineDefaults() {
        routineRepository.resetToDefaults()
        showToast("Default routines restored")
    }

    data class IntervalSegment(val label: String, val minutes: Int, val isBreak: Boolean)
    private val intervalQueue = mutableListOf<IntervalSegment>()
    private val _intervalBadge = MutableStateFlow<String?>(null)
    val intervalBadge: StateFlow<String?> = _intervalBadge.asStateFlow()

    fun prepareTimerFromRoutine(slot: RoutineSlot) {
        if (!_isTimerActive.value) {
            if (!slot.subjectTag.isNullOrBlank()) {
                val match = allSubjects.value.find {
                    it.name.equals(slot.subjectTag, ignoreCase = true)
                }
                if (match != null) {
                    selectSubject(match)
                }
            }
            intervalQueue.clear()
            _intervalBadge.value = null
            if (slot.durationMinutes >= 75) {
                if (_pomodoroMode.value) togglePomodoro()
                val built = mutableListOf<IntervalSegment>()
                var rem = slot.durationMinutes
                var blockIdx = 1
                while (rem > 0) {
                    val work = if (rem >= 55) 45 else rem
                    built.add(IntervalSegment("Block $blockIdx · Focus", work, isBreak = false))
                    rem -= work
                    if (rem >= 25) {
                        built.add(IntervalSegment("Short Break", 10, isBreak = true))
                        rem -= 10
                    }
                    blockIdx++
                }
                val first = built.removeAt(0)
                intervalQueue.addAll(built)
                _inputHours.value = first.minutes / 60
                _inputMinutes.value = first.minutes % 60
                val totalBlocks = built.count { !it.isBreak } + 1
                _intervalBadge.value = "Block 1/$totalBlocks · ${first.minutes}m Focus (10m breaks)"
            } else if (slot.durationMinutes > 0) {
                if (_pomodoroMode.value) togglePomodoro()
                _inputHours.value = slot.durationMinutes / 60
                _inputMinutes.value = slot.durationMinutes % 60
            }
        }
    }

    private val _isStartupReady = MutableStateFlow(false)
    val isStartupReady: StateFlow<Boolean> = _isStartupReady.asStateFlow()

    // Pre-populate data off the main thread so cold launch never blocks frame 1
    init {
        viewModelScope.launch(Dispatchers.IO) {
            try {
                AppDatabase.prepopulateData(db.studyDao())
                routineRepository.syncAlarms()
            } finally {
                _isStartupReady.value = true
            }
        }
    }

    val allSessions: StateFlow<List<StudySessionEntity>> = repository.getAllSessions()
        .flowOn(Dispatchers.IO)
        .stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    val allSubjects: StateFlow<List<SubjectEntity>> = repository.getAllSubjects()
        .flowOn(Dispatchers.IO)
        .stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    val allWorkTypes: StateFlow<List<WorkTypeEntity>> = repository.getAllWorkTypes()
        .flowOn(Dispatchers.IO)
        .stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    // Deduplicated sessions computed off the UI thread so switching to History/Analytics is instant
    val deduplicatedSessions: StateFlow<List<StudySessionEntity>> = allSessions
        .map { com.example.data.local.SessionDeduplicator.deduplicateList(it) }
        .flowOn(Dispatchers.Default)
        .stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    // Pre-filtered study-only sessions for Analytics off the UI thread
    val studySessionsOnly: StateFlow<List<StudySessionEntity>> = combine(
        deduplicatedSessions,
        allSubjects
    ) { deduped, subjects ->
        deduped.filter { s ->
            s.minutes > 0 && !com.example.data.local.SessionDeduplicator.isNonStudySession(s, subjects)
        }
    }
        .flowOn(Dispatchers.Default)
        .stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    // Alarm & Sync States
    val isAlarmRinging: StateFlow<Boolean> = AlarmService.isAlarmRinging
    val currentUser = repository.syncManager.currentUser
    val syncStatus = repository.syncManager.syncStatus
    val isSyncing = repository.syncManager.isSyncing

    fun stopAlarm() {
        AlarmService.stop(getApplication())
    }

    fun signInWithGoogle(activity: android.app.Activity) {
        viewModelScope.launch {
            val result = repository.syncManager.signInWithGoogle(activity)
            result.onSuccess { user ->
                markOnboarded()
                showToast("Signed in as ${user.email ?: "User"}")
            }.onFailure { err ->
                showToast("Sign in: ${err.message ?: "Cancelled"}")
            }
        }
    }

    fun manualSync() {
        viewModelScope.launch {
            repository.syncManager.manualSyncNow()
            showToast("Cloud sync complete")
        }
    }

    fun signOut() {
        repository.syncManager.signOut()
        showToast("Signed out")
    }


    // Timer States
    private val _isTimerActive = MutableStateFlow(false)
    val isTimerActive: StateFlow<Boolean> = _isTimerActive.asStateFlow()

    private val _isRunning = MutableStateFlow(false)
    val isRunning: StateFlow<Boolean> = _isRunning.asStateFlow()

    private val _stopwatchMode = MutableStateFlow(false)
    val stopwatchMode: StateFlow<Boolean> = _stopwatchMode.asStateFlow()

    private val _pomodoroMode = MutableStateFlow(false)
    val pomodoroMode: StateFlow<Boolean> = _pomodoroMode.asStateFlow()

    private val _pomoPhase = MutableStateFlow("work") // "work" or "break"
    val pomoPhase: StateFlow<String> = _pomoPhase.asStateFlow()

    private val _remainingSeconds = MutableStateFlow(0L)
    val remainingSeconds: StateFlow<Long> = _remainingSeconds.asStateFlow()

    private val _totalSeconds = MutableStateFlow(0L)
    val totalSeconds: StateFlow<Long> = _totalSeconds.asStateFlow()

    private val _inputHours = MutableStateFlow(0)
    val inputHours: StateFlow<Int> = _inputHours.asStateFlow()

    private val _inputMinutes = MutableStateFlow(0)
    val inputMinutes: StateFlow<Int> = _inputMinutes.asStateFlow()

    private val _selectedSubject = MutableStateFlow("")
    val selectedSubject: StateFlow<String> = _selectedSubject.asStateFlow()

    private val _selectedSubSubject = MutableStateFlow<String?>(null)
    val selectedSubSubject: StateFlow<String?> = _selectedSubSubject.asStateFlow()

    private val _selectedWorkType = MutableStateFlow("Revision")
    val selectedWorkType: StateFlow<String> = _selectedWorkType.asStateFlow()

    private val _showResetConfirmDialog = MutableStateFlow(false)
    val showResetConfirmDialog: StateFlow<Boolean> = _showResetConfirmDialog.asStateFlow()

    private val _pendingResetMinutes = MutableStateFlow(0)
    val pendingResetMinutes: StateFlow<Int> = _pendingResetMinutes.asStateFlow()

    private val _isMuted = MutableStateFlow(repository.isSoundMuted)
    val isMuted: StateFlow<Boolean> = _isMuted.asStateFlow()

    private val _isDialVisible = MutableStateFlow(repository.isDialVisible)
    val isDialVisible: StateFlow<Boolean> = _isDialVisible.asStateFlow()

    private val _isEditMode = MutableStateFlow(false)
    val isEditMode: StateFlow<Boolean> = _isEditMode.asStateFlow()

    private val _isFullscreen = MutableStateFlow(false)
    val isFullscreen: StateFlow<Boolean> = _isFullscreen.asStateFlow()

    private val _dailyTargetMinutes = MutableStateFlow(repository.dailyTargetMinutes)
    val dailyTargetMinutes: StateFlow<Int> = _dailyTargetMinutes.asStateFlow()

    val statsInsightsReport: StateFlow<com.example.util.AnalyticsReport> = combine(
        studySessionsOnly,
        dailyTargetMinutes
    ) { studySess, targetMins ->
        com.example.util.AnalyticsEngine.computeReport(
            allSessions = studySess,
            timeframe = com.example.util.AnalyticsTimeframe.LAST_7_DAYS,
            dailyTargetMinutes = targetMins
        )
    }
        .flowOn(Dispatchers.Default)
        .stateIn(
            viewModelScope,
            SharingStarted.Eagerly,
            com.example.util.AnalyticsReport.empty(com.example.util.AnalyticsTimeframe.LAST_7_DAYS)
        )

    private val _showConfetti = MutableStateFlow(false)
    val showConfetti: StateFlow<Boolean> = _showConfetti.asStateFlow()

    private val _toastMessage = MutableStateFlow<String?>(null)
    val toastMessage: StateFlow<String?> = _toastMessage.asStateFlow()

    private val _alarmToneId = MutableStateFlow(repository.alarmToneId)
    val alarmToneId: StateFlow<String> = _alarmToneId.asStateFlow()

    private val _alarmCustomUri = MutableStateFlow(repository.alarmCustomUri)
    val alarmCustomUri: StateFlow<String?> = _alarmCustomUri.asStateFlow()

    private val _alarmVolumeBoost = MutableStateFlow(repository.alarmVolumeBoost)
    val alarmVolumeBoost: StateFlow<Boolean> = _alarmVolumeBoost.asStateFlow()

    private val _isPreviewingSound = MutableStateFlow(false)
    val isPreviewingSound: StateFlow<Boolean> = _isPreviewingSound.asStateFlow()

    private var timerJob: Job? = null
    private var startAtTimestamp: Long = 0L
    private var endTimestamp: Long = 0L

    private val vibrator: Vibrator? by lazy {
        val ctx = getApplication<Application>()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            val vibratorManager = ctx.getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as? VibratorManager
            vibratorManager?.defaultVibrator
        } else {
            @Suppress("DEPRECATION")
            ctx.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
        }
    }

    @Volatile
    private var toneGenerator: ToneGenerator? = null

    init {
        viewModelScope.launch(Dispatchers.IO) {
            try {
                toneGenerator = ToneGenerator(AudioManager.STREAM_NOTIFICATION, 80)
            } catch (_: Exception) {}
        }

        restoreSavedTimerState()
    }

    private fun restoreSavedTimerState() {
        if (!repository.getSavedTimerActive()) return

        val wasRunning = repository.getSavedTimerRunning()
        val isStopwatch = repository.getSavedTimerStopwatch()
        val isPomo = repository.getSavedTimerPomodoro()
        val pomoPhaseSaved = repository.getSavedTimerPomoPhase()
        val subj = repository.getSavedTimerSubject()
        val subSubj = repository.getSavedTimerSubSubject()
        val workType = repository.getSavedTimerWorkType()
        val startTs = repository.getSavedTimerStartAtTs()
        val endTs = repository.getSavedTimerEndTs()
        val totalSec = repository.getSavedTimerTotalSec()
        val remSec = repository.getSavedTimerRemainingSec()

        _isTimerActive.value = true
        _stopwatchMode.value = isStopwatch
        _pomodoroMode.value = isPomo
        _pomoPhase.value = pomoPhaseSaved
        _selectedSubject.value = subj
        _selectedSubSubject.value = subSubj
        _selectedWorkType.value = workType
        _totalSeconds.value = totalSec
        startAtTimestamp = startTs
        endTimestamp = endTs

        if (wasRunning) {
            val now = System.currentTimeMillis()
            if (isStopwatch) {
                val elapsed = (now - startTs) / 1000
                _remainingSeconds.value = elapsed.coerceAtLeast(0L)
                _isRunning.value = true
                startForegroundTracking()
                startTicker()
            } else {
                val left = (endTs - now) / 1000
                if (left <= 0) {
                    _remainingSeconds.value = 0L
                    _isRunning.value = false
                    if (now - endTs > 5 * 60 * 1000L) {
                        // Timer expired more than 5 minutes ago while app was closed: save quietly without blasting an alarm
                        _isTimerActive.value = false
                        repository.clearRunningTimerState()
                        val mins = if (isPomo) {
                            if (pomoPhaseSaved == "work") 25 else 0
                        } else {
                            (totalSec / 60).toInt()
                        }
                        if (mins >= 1) {
                            saveSession(mins)
                        }
                        if (isPomo) _pomoPhase.value = if (pomoPhaseSaved == "work") "break" else "work"
                    } else {
                        onTimerFinished()
                    }
                } else {
                    _remainingSeconds.value = left
                    _isRunning.value = true
                    startForegroundTracking()
                    startTicker()
                }
            }
        } else {
            // Paused state restored
            _remainingSeconds.value = remSec
            _isRunning.value = false
        }
    }

    private fun persistCurrentTimerState() {
        if (!_isTimerActive.value) {
            repository.clearRunningTimerState()
            return
        }
        repository.saveRunningTimerState(
            isActive = _isTimerActive.value,
            isRunning = _isRunning.value,
            isStopwatch = _stopwatchMode.value,
            isPomodoro = _pomodoroMode.value,
            pomoPhase = _pomoPhase.value,
            subject = _selectedSubject.value,
            subSubject = _selectedSubSubject.value,
            workType = _selectedWorkType.value,
            startAtTs = startAtTimestamp,
            endTs = endTimestamp,
            totalSec = _totalSeconds.value,
            remainingSec = _remainingSeconds.value
        )
    }

    private fun startForegroundTracking() {
        val sec = _remainingSeconds.value
        val h = sec / 3600
        val m = (sec % 3600) / 60
        val s = sec % 60
        val timeText = String.format(Locale.getDefault(), "%02d:%02d:%02d", h, m, s)
        AlarmService.startTracking(getApplication(), _selectedSubject.value, timeText)
    }

    fun showToast(msg: String) {
        _toastMessage.value = msg
    }

    fun clearToast() {
        _toastMessage.value = null
    }

    fun dismissConfetti() {
        _showConfetti.value = false
    }

    fun setInputHours(h: Int) {
        _inputHours.value = h.coerceIn(0, 12)
    }

    fun setInputMinutes(m: Int) {
        _inputMinutes.value = m.coerceIn(0, 59)
    }

    fun selectSubject(subject: SubjectEntity) {
        _selectedSubject.value = subject.name
        _selectedSubSubject.value = subject.subSubjects.firstOrNull()
    }

    fun selectSubSubject(sub: String) {
        _selectedSubSubject.value = sub
    }

    fun selectWorkType(wt: String) {
        _selectedWorkType.value = wt
    }


    fun togglePomodoro() {
        if (_isTimerActive.value) return
        val newMode = !_pomodoroMode.value
        _pomodoroMode.value = newMode
        _pomoPhase.value = "work"
    }

    fun toggleDial() {
        val newVisible = !_isDialVisible.value
        _isDialVisible.value = newVisible
        repository.isDialVisible = newVisible
    }

    fun toggleMute() {
        val newMuted = !_isMuted.value
        _isMuted.value = newMuted
        repository.isSoundMuted = newMuted
    }

    fun toggleEditMode() {
        _isEditMode.value = !_isEditMode.value
    }

    fun toggleFullscreen() {
        _isFullscreen.value = !_isFullscreen.value
    }

    fun setDailyTarget(target: Int) {
        val clamped = target.coerceAtLeast(10)
        _dailyTargetMinutes.value = clamped
        repository.dailyTargetMinutes = clamped
        viewModelScope.launch {
            repository.syncPrefsToCloud()
        }
    }


    fun startTimer() {
        if (_selectedSubject.value.isBlank()) {
            showToast("Please select a subject to start")
            return
        }
        AlarmHelper.cancelPauseReminder(getApplication())
        vibratePhone(40)
        if (!_isTimerActive.value) {
            // First time start
            if (_pomodoroMode.value) {
                val mins = if (_pomoPhase.value == "work") 25 else 5
                val secs = mins * 60L
                _totalSeconds.value = secs
                _remainingSeconds.value = secs
                _stopwatchMode.value = false
                endTimestamp = System.currentTimeMillis() + secs * 1000
            } else {
                val h = _inputHours.value
                val m = _inputMinutes.value
                val secs = (h * 3600 + m * 60).toLong()
                if (secs == 0L) {
                    // Stopwatch mode
                    _stopwatchMode.value = true
                    _totalSeconds.value = 0L
                    _remainingSeconds.value = 0L
                    startAtTimestamp = System.currentTimeMillis()
                } else {
                    // Countdown mode
                    _stopwatchMode.value = false
                    _totalSeconds.value = secs
                    _remainingSeconds.value = secs
                    endTimestamp = System.currentTimeMillis() + secs * 1000
                }
            }
            _isTimerActive.value = true
        } else {
            // Resuming from pause
            if (_stopwatchMode.value) {
                startAtTimestamp = System.currentTimeMillis() - (_remainingSeconds.value * 1000)
            } else {
                endTimestamp = System.currentTimeMillis() + (_remainingSeconds.value * 1000)
            }
        }

        _isRunning.value = true
        persistCurrentTimerState()
        startForegroundTracking()

        if (!_stopwatchMode.value) {
            AlarmHelper.scheduleAlarm(getApplication(), endTimestamp, _selectedSubject.value)
        }
        startTicker()
    }

    private fun startTicker() {
        timerJob?.cancel()
        timerJob = viewModelScope.launch {
            var counter = 0
            while (_isRunning.value) {
                delay(1000L)
                counter++
                if (_stopwatchMode.value) {
                    val elapsed = (System.currentTimeMillis() - startAtTimestamp) / 1000
                    _remainingSeconds.value = elapsed.coerceAtLeast(0L)
                } else {
                    val left = (endTimestamp - System.currentTimeMillis()) / 1000
                    if (left <= 0) {
                        _remainingSeconds.value = 0
                        onTimerFinished()
                        break
                    } else {
                        _remainingSeconds.value = left
                    }
                }

                // Update notification text every 30 seconds to minimize Binder IPC and CPU churn
                if (counter % 30 == 0) {
                    val sec = _remainingSeconds.value
                    val h = sec / 3600
                    val m = (sec % 3600) / 60
                    val s = sec % 60
                    val timeText = String.format(Locale.getDefault(), "%02d:%02d:%02d", h, m, s)
                    val updateIntent = Intent(getApplication(), AlarmService::class.java).apply {
                        action = AlarmService.ACTION_UPDATE_TRACKING
                        putExtra(AlarmService.EXTRA_TITLE, _selectedSubject.value)
                        putExtra(AlarmService.EXTRA_TIME_TEXT, timeText)
                    }
                    try {
                        getApplication<Application>().startService(updateIntent)
                    } catch (_: Exception) {}
                }
            }
        }
    }

    fun pauseTimer() {
        vibratePhone(40)
        _isRunning.value = false
        timerJob?.cancel()
        AlarmHelper.cancelAlarm(getApplication())
        if (_isTimerActive.value) {
            AlarmHelper.schedulePauseReminder(
                getApplication(),
                System.currentTimeMillis() + 10L * 60_000L,
                _selectedSubject.value.ifBlank { "Study Session" }
            )
        }
        persistCurrentTimerState()
        // Stop foreground notification when user explicitly pauses
        AlarmService.stop(getApplication())
    }

    fun resetTimer() {
        vibratePhone(60)
        AlarmHelper.cancelAlarm(getApplication())
        AlarmHelper.cancelPauseReminder(getApplication())
        AlarmService.stop(getApplication())
        val wasActive = _isTimerActive.value
        val wasStopwatch = _stopwatchMode.value
        val finalSecs = if (wasStopwatch) {
            _remainingSeconds.value
        } else {
            _totalSeconds.value - _remainingSeconds.value
        }

        val isBreakPhase = _pomodoroMode.value && _pomoPhase.value == "break"
        if (isBreakPhase) {
            pauseTimer()
            _isTimerActive.value = false
            _remainingSeconds.value = 0
            _totalSeconds.value = 0
            _stopwatchMode.value = false
            repository.clearRunningTimerState()
            _pomoPhase.value = "work"
            showToast("Break cancelled")
            return
        }

        if (wasActive && finalSecs >= 60) {
            pauseTimer()
            _pendingResetMinutes.value = (finalSecs / 60).toInt()
            _showResetConfirmDialog.value = true
            return
        }

        pauseTimer()
        _isTimerActive.value = false
        _remainingSeconds.value = 0
        _totalSeconds.value = 0
        _stopwatchMode.value = false
        repository.clearRunningTimerState()

        if (wasActive && finalSecs > 0) {
            showToast("Not saved as it was less than 1 min")
        }

        if (_pomodoroMode.value) {
            _pomoPhase.value = "work"
        }
        intervalQueue.clear()
        _intervalBadge.value = null
    }

    fun confirmResetAndSave() {
        val mins = _pendingResetMinutes.value
        _showResetConfirmDialog.value = false
        _pendingResetMinutes.value = 0
        _isTimerActive.value = false
        _remainingSeconds.value = 0
        _totalSeconds.value = 0
        _stopwatchMode.value = false
        repository.clearRunningTimerState()
        if (_pomodoroMode.value) {
            _pomoPhase.value = "work"
        }
        if (mins >= 1) {
            saveSession(mins)
        }
    }

    fun confirmResetAndDiscard() {
        _showResetConfirmDialog.value = false
        _pendingResetMinutes.value = 0
        _isTimerActive.value = false
        _remainingSeconds.value = 0
        _totalSeconds.value = 0
        _stopwatchMode.value = false
        repository.clearRunningTimerState()
        if (_pomodoroMode.value) {
            _pomoPhase.value = "work"
        }
        showToast("Session discarded")
    }

    fun cancelResetDialog() {
        _showResetConfirmDialog.value = false
        _pendingResetMinutes.value = 0
    }

    private fun onTimerFinished() {
        _isRunning.value = false
        _isTimerActive.value = false
        timerJob?.cancel()
        AlarmHelper.cancelAlarm(getApplication())
        repository.clearRunningTimerState()

        // Trigger continuous loud alarm service
        try {
            val serviceIntent = Intent(getApplication(), AlarmService::class.java).apply {
                action = AlarmService.ACTION_START_ALARM
                putExtra(AlarmService.EXTRA_TITLE, _selectedSubject.value)
                putExtra(AlarmService.EXTRA_IS_MUTED, _isMuted.value)
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                getApplication<Application>().startForegroundService(serviceIntent)
            } else {
                getApplication<Application>().startService(serviceIntent)
            }
        } catch (_: Exception) {
            playAlertSound()
            vibratePhone(800)
        }

        if (intervalQueue.isNotEmpty()) {
            val finishedMins = (_totalSeconds.value / 60).toInt()
            val wasBreak = _intervalBadge.value?.startsWith("Short Break") == true
            if (!wasBreak && finishedMins >= 1) {
                saveSession(finishedMins)
            }
            val next = intervalQueue.removeAt(0)
            _inputHours.value = next.minutes / 60
            _inputMinutes.value = next.minutes % 60
            _intervalBadge.value = "${next.label} (${next.minutes}m)"
            showToast(if (next.isBreak) "Block complete! Take a ${next.minutes}m break." else "Break over! Ready for ${next.label} (${next.minutes}m).")
        } else if (_pomodoroMode.value) {
            if (_pomoPhase.value == "work") {
                saveSession(25)
                showToast("Focus session complete! Take a 5-min break.")
                _pomoPhase.value = "break"
            } else {
                showToast("Break finished! Ready for next session.")
                _pomoPhase.value = "work"
            }
        } else {
            val mins = (_totalSeconds.value / 60).toInt()
            if (mins >= 1) {
                saveSession(mins)
            }
            showToast("Time is up!")
        }
    }

    private fun saveSession(minutes: Int) {
        if (minutes <= 0) return
        viewModelScope.launch {
            val subj = allSubjects.value.find { it.name.equals(_selectedSubject.value, ignoreCase = true) }
            val isNS = subj?.isNonStudy ?: false
            val sessionName = if (!_selectedSubSubject.value.isNullOrBlank()) {
                "${_selectedSubject.value} - ${_selectedSubSubject.value}"
            } else {
                _selectedSubject.value
            }

            val entity = StudySessionEntity(
                date = FocusRepository.getTodayString(),
                subject = sessionName,
                subSubject = _selectedSubSubject.value,
                workType = _selectedWorkType.value,
                minutes = minutes,
                timestamp = System.currentTimeMillis(),
                isNonStudy = isNS
            )
            repository.addSession(entity)
            showToast("✅ $minutes mins saved")

            // Check if daily target completed
            checkDailyTargetAchievement(minutes)
        }
    }

    private fun checkDailyTargetAchievement(addedMinutes: Int) {
        val today = FocusRepository.getTodayString()
        val subjects = allSubjects.value
        val currentTotal = com.example.data.local.SessionDeduplicator
            .deduplicateList(allSessions.value)
            .filter { it.date == today && !com.example.data.local.SessionDeduplicator.isNonStudySession(it, subjects) }
            .sumOf { it.minutes }
        val prevTotal = currentTotal - addedMinutes
        val target = _dailyTargetMinutes.value

        if (prevTotal < target && currentTotal >= target) {
            _showConfetti.value = true
            showToast("🎉 Daily target achieved! Great job!")
        }
    }

    private fun playAlertSound() {
        if (_isMuted.value) return
        try {
            toneGenerator?.startTone(ToneGenerator.TONE_PROP_BEEP2, 1000)
        } catch (_: Exception) {}
    }

    private fun vibratePhone(durationMs: Long) {
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                vibrator?.vibrate(
                    VibrationEffect.createOneShot(
                        durationMs,
                        VibrationEffect.DEFAULT_AMPLITUDE
                    )
                )
            } else {
                @Suppress("DEPRECATION")
                vibrator?.vibrate(durationMs)
            }
        } catch (_: Exception) {}
    }

    fun updateSession(
        session: StudySessionEntity,
        previousIsNonStudy: Boolean? = null,
        previousTimestamp: Long? = null
    ) {
        viewModelScope.launch {
            repository.updateSession(session, previousIsNonStudy, previousTimestamp)
            showToast("Session updated & synced")
        }
    }

    fun addManualSession(
        date: String,
        subject: String,
        subSubject: String?,
        workType: String,
        minutes: Int,
        endTimestamp: Long,
        isNonStudy: Boolean
    ) {
        viewModelScope.launch {
            val entity = StudySessionEntity(
                date = date,
                subject = subject,
                subSubject = subSubject,
                workType = workType,
                minutes = minutes,
                timestamp = endTimestamp,
                isNonStudy = isNonStudy
            )
            repository.addSession(entity)
            showToast("✅ $minutes mins added & synced")
            if (!isNonStudy && date == FocusRepository.getTodayString()) {
                checkDailyTargetAchievement(minutes)
            }
        }
    }

    fun restoreSession(session: StudySessionEntity) {
        viewModelScope.launch {
            repository.addSession(session)
            showToast("Session restored")
        }
    }

    fun deleteSession(id: Long) {
        viewModelScope.launch {
            repository.deleteSession(id)
            showToast("Session deleted")
        }
    }

    fun bulkDelete(fromDate: String, toDate: String) {
        viewModelScope.launch {
            val count = repository.deleteSessionsBetweenDates(fromDate, toDate)
            showToast("$count sessions deleted")
        }
    }

    fun addSubject(name: String, isCore: Boolean, isNonStudy: Boolean) {
        viewModelScope.launch {
            repository.addSubject(SubjectEntity(name = name, isCore = isCore, isNonStudy = isNonStudy))
            _selectedSubject.value = name
            _selectedSubSubject.value = null
        }
    }

    fun updateSubject(subject: SubjectEntity) {
        viewModelScope.launch {
            val previous = allSubjects.value.find { it.id == subject.id }
            repository.updateSubject(subject)
            if (previous != null && _selectedSubject.value.equals(previous.name, ignoreCase = true)) {
                _selectedSubject.value = subject.name
                val currentSub = _selectedSubSubject.value
                if (currentSub != null && subject.subSubjects.none { it.equals(currentSub, ignoreCase = true) }) {
                    _selectedSubSubject.value = subject.subSubjects.firstOrNull()
                }
            } else if (_selectedSubject.value.equals(subject.name, ignoreCase = true)) {
                _selectedSubject.value = subject.name
            }
            showToast("Subject '${subject.name}' updated")
        }
    }

    fun addSubSubject(subjectName: String, subName: String) {
        viewModelScope.launch {
            val subj = allSubjects.value.find { it.name.equals(subjectName, ignoreCase = true) } ?: return@launch
            if (subj.subSubjects.any { it.equals(subName, ignoreCase = true) }) {
                _selectedSubSubject.value = subj.subSubjects.first { it.equals(subName, ignoreCase = true) }
                return@launch
            }
            val updatedSubs = subj.subSubjects + subName
            repository.updateSubject(subj.copy(subSubjects = updatedSubs))
            _selectedSubSubject.value = subName
        }
    }

    fun deleteSubject(id: Long) {
        viewModelScope.launch {
            val currentList = allSubjects.value
            if (currentList.size <= 1) {
                showToast("Keep at least one subject")
                return@launch
            }
            val subj = currentList.find { it.id == id }
            repository.deleteSubject(id)
            if (subj?.name == _selectedSubject.value) {
                val remaining = currentList.filter { it.id != id }
                val next = remaining.firstOrNull()
                _selectedSubject.value = next?.name ?: "General"
                _selectedSubSubject.value = next?.subSubjects?.firstOrNull()
            }
            showToast("Subject '${subj?.name ?: ""}' deleted")
        }
    }

    fun addWorkType(name: String) {
        viewModelScope.launch {
            repository.addWorkType(name)
            _selectedWorkType.value = name
        }
    }

    fun updateWorkType(id: Long, name: String) {
        viewModelScope.launch {
            val previous = allWorkTypes.value.find { it.id == id }
            repository.updateWorkType(id, name)
            if (previous != null && _selectedWorkType.value.equals(previous.name, ignoreCase = true)) {
                _selectedWorkType.value = name
            } else if (_selectedWorkType.value.equals(name, ignoreCase = true)) {
                _selectedWorkType.value = name
            }
            showToast("Work type updated")
        }
    }

    fun deleteWorkType(id: Long) {
        viewModelScope.launch {
            val currentList = allWorkTypes.value
            if (currentList.size <= 1) {
                showToast("Keep at least one work type")
                return@launch
            }
            val wt = currentList.find { it.id == id }
            repository.deleteWorkType(id)
            if (wt?.name.equals(_selectedWorkType.value, ignoreCase = true)) {
                val remaining = currentList.filter { it.id != id }
                _selectedWorkType.value = remaining.firstOrNull()?.name ?: "Revision"
            }
            showToast("Work type '${wt?.name ?: ""}' deleted")
        }
    }

    fun setAlarmTone(toneId: String) {
        _alarmToneId.value = toneId
        repository.alarmToneId = toneId
        showToast("Alarm sound set to ${com.example.alarm.AlarmToneOption.fromId(toneId).displayName}")
    }

    fun setAlarmCustomUri(uriStr: String?) {
        _alarmCustomUri.value = uriStr
        repository.alarmCustomUri = uriStr
        _alarmToneId.value = com.example.alarm.AlarmToneOption.CUSTOM_PICKER.id
        repository.alarmToneId = com.example.alarm.AlarmToneOption.CUSTOM_PICKER.id
        showToast("Custom alarm tone selected")
    }

    fun toggleAlarmVolumeBoost() {
        val newVal = !_alarmVolumeBoost.value
        _alarmVolumeBoost.value = newVal
        repository.alarmVolumeBoost = newVal
        showToast(if (newVal) "Maximum Alarm Volume Boost: ON 🔊" else "Maximum Volume Boost: OFF")
    }

    fun previewAlarmTone(toneOption: com.example.alarm.AlarmToneOption) {
        _isPreviewingSound.value = true
        com.example.alarm.AlarmSoundManager.playPreview(
            context = getApplication(),
            toneOption = toneOption,
            customUriStr = _alarmCustomUri.value,
            onFinished = {
                _isPreviewingSound.value = false
            }
        )
    }

    fun stopAlarmTonePreview() {
        com.example.alarm.AlarmSoundManager.stopPreview()
        _isPreviewingSound.value = false
    }

    override fun onCleared() {
        super.onCleared()
        timerJob?.cancel()
        toneGenerator?.release()
        com.example.alarm.AlarmSoundManager.stopPreview()
    }
}
