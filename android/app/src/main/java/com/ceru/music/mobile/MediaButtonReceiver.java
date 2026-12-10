package com.ceru.music.mobile;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.view.KeyEvent;

import androidx.core.content.ContextCompat;

/**
 * 媒体按键兜底入口。
 *
 * <p>车机（以及部分手机系统）只把方向盘/耳机按键发给“当前默认媒体按键会话”。
 * 一旦车机把当前音源切到收音机、本地音乐或其它播放器，本应用的会话就不再是
 * 默认会话，按键会直接落到别的应用上。MediaSession#setMediaButtonReceiver
 * 指定的 PendingIntent 会在这种时候把按键派回这里，再从这儿转发给播放服务。</p>
 */
public class MediaButtonReceiver extends BroadcastReceiver {

    @Override
    public void onReceive(Context context, Intent intent) {
        if (intent == null || !Intent.ACTION_MEDIA_BUTTON.equals(intent.getAction())) return;

        KeyEvent event = (KeyEvent) intent.getParcelableExtra(Intent.EXTRA_KEY_EVENT);
        if (event == null || event.getAction() != KeyEvent.ACTION_DOWN) return;

        String action;
        switch (event.getKeyCode()) {
            case KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE:
            case KeyEvent.KEYCODE_HEADSETHOOK:
                action = MediaPlaybackService.ACTION_TOGGLE;
                break;
            case KeyEvent.KEYCODE_MEDIA_PLAY:
                action = MediaPlaybackService.ACTION_PLAY;
                break;
            case KeyEvent.KEYCODE_MEDIA_PAUSE:
                action = MediaPlaybackService.ACTION_PAUSE;
                break;
            case KeyEvent.KEYCODE_MEDIA_NEXT:
            case KeyEvent.KEYCODE_MEDIA_FAST_FORWARD:
                action = MediaPlaybackService.ACTION_NEXT;
                break;
            case KeyEvent.KEYCODE_MEDIA_PREVIOUS:
            case KeyEvent.KEYCODE_MEDIA_REWIND:
                action = MediaPlaybackService.ACTION_PREVIOUS;
                break;
            default:
                return;
        }

        Intent service = new Intent(context, MediaPlaybackService.class).setAction(action);
        try {
            // 服务已在播放时等价于 startService；被系统回收后由服务自己补前台通知。
            ContextCompat.startForegroundService(context, service);
        } catch (Exception ignored) {
            // 后台启动被限制时放弃本次按键，不影响正在播放的会话。
        }
    }
}
