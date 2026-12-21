package jp.kaleidot725.adbpad.di

import jp.kaleidot725.adbpad.domain.usecase.adb.RestartAdbUseCase
import jp.kaleidot725.adbpad.domain.usecase.adb.StartAdbUseCase
import jp.kaleidot725.adbpad.domain.usecase.adb.StopBundledAdbServerUseCase
import jp.kaleidot725.adbpad.domain.usecase.app.ShutdownAppUseCase
import jp.kaleidot725.adbpad.domain.usecase.appearance.GetAccentColorUseCase
import jp.kaleidot725.adbpad.domain.usecase.appearance.GetAppearanceUseCase
import jp.kaleidot725.adbpad.domain.usecase.appearance.SaveAccentColorUseCase
import jp.kaleidot725.adbpad.domain.usecase.appearance.SaveAppearanceUseCase
import jp.kaleidot725.adbpad.domain.usecase.command.ExecuteCommandUseCase
import jp.kaleidot725.adbpad.domain.usecase.command.ExecuteCustomCommandUseCase
import jp.kaleidot725.adbpad.domain.usecase.command.ExecuteDeviceControlCommandUseCase
import jp.kaleidot725.adbpad.domain.usecase.command.FocusUseCase
import jp.kaleidot725.adbpad.domain.usecase.command.GetNormalCommandGroup
import jp.kaleidot725.adbpad.domain.usecase.command.GetRemoteControlsUseCase
import jp.kaleidot725.adbpad.domain.usecase.command.QaCapture
import jp.kaleidot725.adbpad.domain.usecase.command.QaToolsUseCase
import jp.kaleidot725.adbpad.domain.usecase.command.RemoteSettingsUseCase
import jp.kaleidot725.adbpad.domain.usecase.command.ToggleNormalCommandFavorite
import jp.kaleidot725.adbpad.domain.usecase.device.CheckDeviceLivenessUseCase
import jp.kaleidot725.adbpad.domain.usecase.device.ConnectDeviceUseCase
import jp.kaleidot725.adbpad.domain.usecase.device.DisconnectDeviceUseCase
import jp.kaleidot725.adbpad.domain.usecase.device.GetLastWirelessAdbTargetUseCase
import jp.kaleidot725.adbpad.domain.usecase.device.GetSavedWirelessDevicesUseCase
import jp.kaleidot725.adbpad.domain.usecase.device.GetSelectedDeviceFlowUseCase
import jp.kaleidot725.adbpad.domain.usecase.device.GetWifiAddressUseCase
import jp.kaleidot725.adbpad.domain.usecase.device.PairDeviceUseCase
import jp.kaleidot725.adbpad.domain.usecase.device.RestartDeviceUseCase
import jp.kaleidot725.adbpad.domain.usecase.device.SaveSavedWirelessDevicesUseCase
import jp.kaleidot725.adbpad.domain.usecase.device.SelectDeviceUseCase
import jp.kaleidot725.adbpad.domain.usecase.device.UpdateDevicesUseCase
import jp.kaleidot725.adbpad.domain.usecase.language.GetLanguageUseCase
import jp.kaleidot725.adbpad.domain.usecase.language.SaveLanguageUseCase
import jp.kaleidot725.adbpad.domain.usecase.refresh.RefreshUseCase
import jp.kaleidot725.adbpad.domain.usecase.scrcpy.GetScrcpySettingsUseCase
import jp.kaleidot725.adbpad.domain.usecase.scrcpy.GetScrcpyTierPresetsUseCase
import jp.kaleidot725.adbpad.domain.usecase.scrcpy.LaunchScrcpyUseCase
import jp.kaleidot725.adbpad.domain.usecase.scrcpy.ProfileDeviceUseCase
import jp.kaleidot725.adbpad.domain.usecase.scrcpy.SaveScrcpySettingsUseCase
import jp.kaleidot725.adbpad.domain.usecase.scrcpy.SaveScrcpyTierPresetsUseCase
import jp.kaleidot725.adbpad.domain.usecase.screenshot.RenameScreenshotUseCase
import jp.kaleidot725.adbpad.domain.usecase.screenshot.TakeScreenshotUseCase
import jp.kaleidot725.adbpad.domain.usecase.sdkpath.GetSdkPathUseCase
import jp.kaleidot725.adbpad.domain.usecase.sdkpath.SaveSdkPathUseCase
import jp.kaleidot725.adbpad.domain.usecase.text.AddTextCommandUseCase
import jp.kaleidot725.adbpad.domain.usecase.text.ExecuteTextCommandUseCase
import jp.kaleidot725.adbpad.domain.usecase.text.GetTextCommandUseCase
import jp.kaleidot725.adbpad.domain.usecase.theme.GetDarkModeFlowUseCase
import jp.kaleidot725.adbpad.domain.usecase.update.CheckForUpdateUseCase
import jp.kaleidot725.adbpad.domain.usecase.update.DownloadAndInstallUpdateUseCase
import jp.kaleidot725.adbpad.domain.usecase.window.GetWindowSizeUseCase
import jp.kaleidot725.adbpad.domain.usecase.window.SaveWindowSizeUseCase
import org.koin.dsl.module

val domainModule =
    module {
        factory { FocusUseCase(get(), get()) }
        factory { QaCapture(get(), get()) }
        factory { QaToolsUseCase(get(), get(), get(), get(), get()) }
        factory {
            StartAdbUseCase(get())
        }
        factory {
            RestartAdbUseCase(get())
        }
        factory {
            ExecuteCommandUseCase(get(), get())
        }
        factory {
            ExecuteCustomCommandUseCase(get(), get())
        }
        factory {
            ExecuteDeviceControlCommandUseCase(get())
        }
        factory {
            GetRemoteControlsUseCase(get())
        }
        factory {
            RemoteSettingsUseCase(get())
        }
        factory {
            GetNormalCommandGroup(get(), get())
        }
        factory {
            ToggleNormalCommandFavorite(get())
        }
        factory {
            GetSelectedDeviceFlowUseCase(get())
        }
        factory {
            SelectDeviceUseCase(get())
        }
        factory {
            CheckDeviceLivenessUseCase(get())
        }
        factory {
            RestartDeviceUseCase(get())
        }
        factory {
            AddTextCommandUseCase(get())
        }
        factory {
            ExecuteTextCommandUseCase(get())
        }
        factory {
            GetTextCommandUseCase(get())
        }
        factory {
            TakeScreenshotUseCase(get())
        }
        factory {
            RenameScreenshotUseCase(get())
        }
        factory {
            GetWindowSizeUseCase(get())
        }
        factory {
            SaveWindowSizeUseCase(get())
        }
        factory {
            GetSdkPathUseCase(get())
        }
        factory {
            SaveSdkPathUseCase(get())
        }
        factory {
            GetScrcpyTierPresetsUseCase(get())
        }
        factory {
            GetLastWirelessAdbTargetUseCase(get())
        }
        factory {
            GetSavedWirelessDevicesUseCase(get())
        }
        factory {
            SaveSavedWirelessDevicesUseCase(get())
        }
        factory {
            SaveScrcpyTierPresetsUseCase(get())
        }
        factory {
            GetScrcpySettingsUseCase(get())
        }
        factory {
            SaveScrcpySettingsUseCase(get())
        }
        factory {
            LaunchScrcpyUseCase(get(), get(), get())
        }
        factory {
            ProfileDeviceUseCase(get(), get())
        }
        factory {
            CheckForUpdateUseCase()
        }
        factory {
            DownloadAndInstallUpdateUseCase(get(), get())
        }
        factory {
            GetAppearanceUseCase(get())
        }
        factory {
            SaveAppearanceUseCase(get())
        }
        factory {
            GetAccentColorUseCase(get())
        }
        factory {
            SaveAccentColorUseCase(get())
        }
        factory {
            GetDarkModeFlowUseCase(get())
        }
        factory {
            SaveLanguageUseCase(get())
        }
        factory {
            GetLanguageUseCase(get())
        }
        factory {
            RefreshUseCase(get(), get(), get())
        }
        factory {
            UpdateDevicesUseCase(get())
        }
        factory {
            ConnectDeviceUseCase(get())
        }
        factory {
            GetWifiAddressUseCase(get())
        }
        factory {
            PairDeviceUseCase(get())
        }
        factory {
            DisconnectDeviceUseCase(get())
        }
        factory {
            ShutdownAppUseCase(get(), get())
        }
        factory {
            StopBundledAdbServerUseCase(get())
        }
    }
