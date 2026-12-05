package com.sumizuri.app.data.model.controls

import com.sumizuri.app.shared.resources.Res
import com.sumizuri.app.shared.resources.player_action_close
import com.sumizuri.app.shared.resources.player_action_controls
import com.sumizuri.app.shared.resources.player_action_faster
import com.sumizuri.app.shared.resources.player_action_fit
import com.sumizuri.app.shared.resources.player_action_fullscreen
import com.sumizuri.app.shared.resources.player_action_jump_back
import com.sumizuri.app.shared.resources.player_action_jump_on
import com.sumizuri.app.shared.resources.player_action_load_subtitle
import com.sumizuri.app.shared.resources.player_action_lock
import com.sumizuri.app.shared.resources.player_action_log
import com.sumizuri.app.shared.resources.player_action_mini
import com.sumizuri.app.shared.resources.player_action_mute
import com.sumizuri.app.shared.resources.player_action_next_audio
import com.sumizuri.app.shared.resources.player_action_next_episode
import com.sumizuri.app.shared.resources.player_action_next_subtitle
import com.sumizuri.app.shared.resources.player_action_open_audio
import com.sumizuri.app.shared.resources.player_action_open_episodes
import com.sumizuri.app.shared.resources.player_action_open_options
import com.sumizuri.app.shared.resources.player_action_open_quality
import com.sumizuri.app.shared.resources.player_action_open_speed
import com.sumizuri.app.shared.resources.player_action_open_subtitles
import com.sumizuri.app.shared.resources.player_action_pause
import com.sumizuri.app.shared.resources.player_action_play
import com.sumizuri.app.shared.resources.player_action_play_pause
import com.sumizuri.app.shared.resources.player_action_previous_audio
import com.sumizuri.app.shared.resources.player_action_previous_episode
import com.sumizuri.app.shared.resources.player_action_previous_subtitle
import com.sumizuri.app.shared.resources.player_action_restart
import com.sumizuri.app.shared.resources.player_action_seek_to
import com.sumizuri.app.shared.resources.player_action_set_speed
import com.sumizuri.app.shared.resources.player_action_set_volume
import com.sumizuri.app.shared.resources.player_action_skip_marker
import com.sumizuri.app.shared.resources.player_action_slower
import com.sumizuri.app.shared.resources.player_action_subtitles
import com.sumizuri.app.shared.resources.player_action_volume_down
import com.sumizuri.app.shared.resources.player_action_volume_up
import org.jetbrains.compose.resources.StringResource

// Everything the player can be told to do from a key or a button, with the group it is listed under and how its value is set.
enum class PlayerAction(val label: StringResource, val group: BindGroup, val value: ValueSpec? = null) {
    PlayPause(Res.string.player_action_play_pause, BindGroup.Playback),
    JumpBack(Res.string.player_action_jump_back, BindGroup.Seeking, BindValues.JumpSeconds),
    JumpOn(Res.string.player_action_jump_on, BindGroup.Seeking, BindValues.JumpSeconds),
    SkipMarker(Res.string.player_action_skip_marker, BindGroup.Seeking),
    VolumeUp(Res.string.player_action_volume_up, BindGroup.Volume, BindValues.VolumeStep),
    VolumeDown(Res.string.player_action_volume_down, BindGroup.Volume, BindValues.VolumeStep),
    Mute(Res.string.player_action_mute, BindGroup.Volume),
    Faster(Res.string.player_action_faster, BindGroup.Speed, BindValues.SpeedStep),
    Slower(Res.string.player_action_slower, BindGroup.Speed, BindValues.SpeedStep),
    SetSpeed(Res.string.player_action_set_speed, BindGroup.Speed, BindValues.SpeedSet),
    Subtitles(Res.string.player_action_subtitles, BindGroup.Tracks),
    NextSubtitle(Res.string.player_action_next_subtitle, BindGroup.Tracks),
    NextAudio(Res.string.player_action_next_audio, BindGroup.Tracks),
    Fullscreen(Res.string.player_action_fullscreen, BindGroup.Window),
    MiniPlayer(Res.string.player_action_mini, BindGroup.Window),
    Fit(Res.string.player_action_fit, BindGroup.Window),
    NextEpisode(Res.string.player_action_next_episode, BindGroup.Episodes),
    PreviousEpisode(Res.string.player_action_previous_episode, BindGroup.Episodes),
    Close(Res.string.player_action_close, BindGroup.Window),
    Play(Res.string.player_action_play, BindGroup.Playback),
    Pause(Res.string.player_action_pause, BindGroup.Playback),
    Restart(Res.string.player_action_restart, BindGroup.Seeking),
    SeekTo(Res.string.player_action_seek_to, BindGroup.Seeking, BindValues.SeekShare),
    SetVolume(Res.string.player_action_set_volume, BindGroup.Volume, BindValues.VolumeSet),
    PreviousSubtitle(Res.string.player_action_previous_subtitle, BindGroup.Tracks),
    PreviousAudio(Res.string.player_action_previous_audio, BindGroup.Tracks),
    LoadSubtitle(Res.string.player_action_load_subtitle, BindGroup.Tracks),
    ToggleControls(Res.string.player_action_controls, BindGroup.Menus),
    Lock(Res.string.player_action_lock, BindGroup.Menus),
    ToggleLog(Res.string.player_action_log, BindGroup.Menus),
    OpenEpisodes(Res.string.player_action_open_episodes, BindGroup.Menus),
    OpenSpeed(Res.string.player_action_open_speed, BindGroup.Menus),
    OpenQuality(Res.string.player_action_open_quality, BindGroup.Menus),
    OpenSubtitles(Res.string.player_action_open_subtitles, BindGroup.Menus),
    OpenAudio(Res.string.player_action_open_audio, BindGroup.Menus),
    OpenOptions(Res.string.player_action_open_options, BindGroup.Menus),
}
