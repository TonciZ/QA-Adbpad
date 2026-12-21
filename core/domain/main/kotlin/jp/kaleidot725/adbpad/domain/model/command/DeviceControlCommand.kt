package jp.kaleidot725.adbpad.domain.model.command

enum class DeviceControlCommand(
    val keyCode: Int,
) {
    Home(3),
    Back(4),
    Up(19),
    Down(20),
    Left(21),
    Right(22),
    Center(23),
    VolumeUp(24),
    VolumeDown(25),
    Power(26),
    Menu(82),
    PlayPause(85),
    Rewind(89),
    FastForward(90),
    VolumeMute(164),
    Recents(187),
}
