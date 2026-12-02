package app.familygem

/** Reads and writes the birthday reminder time (`Settings.notifyTime` is package-private); lives in upstream's package only for that. */
object GeniReminderTime {
    var value: String
        get() = Global.settings.notifyTime
        set(time) {
            Global.settings.notifyTime = time
        }
}
