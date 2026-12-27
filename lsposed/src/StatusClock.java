package io.github.milesmingz.personalsettings.warninghook;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.database.ContentObserver;
import android.graphics.Rect;
import android.os.PowerManager;
import android.provider.Settings;
import android.text.format.DateFormat;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewConfiguration;
import android.view.ViewParent;
import android.widget.TextView;

import java.text.SimpleDateFormat;
import java.lang.ref.WeakReference;
import java.util.Date;
import java.util.Locale;
import java.util.TimeZone;

import de.robv.android.xposed.XC_MethodHook;
import de.robv.android.xposed.XposedBridge;
import de.robv.android.xposed.XposedHelpers;

final class StatusClock {
    private static final String CLOCK = "com.android.systemui.statusbar.views.MiuiClock";
    private static final String BAR = "com.android.systemui.statusbar.phone.PhoneStatusBarView";
    private static final String STATE = "personalsettings.statusClock";
    private static final String TAP_LISTENER = "com.android.systemui.statusbar.gesture."
            + "StatusBarLongPressGestureDetector$gestureDetector$1";
    private static final ThreadLocal<StatusClock> DISPATCH = new ThreadLocal<>();
    private static WeakReference<StatusClock> visibleClock = new WeakReference<>(null);
    private static long reservedDown = -1;
    private final TextView clock;
    private final View bar;
    private final Rect bounds = new Rect();
    private final int slop;
    private final int doubleSlop;
    private boolean enabled;
    private boolean seconds;
    private boolean tracking;
    private boolean secondTap;
    private float downX, downY, lastX, lastY;
    private long firstDown;
    private long firstUp;
    private long matchedFirst = -1;
    private long matchedSecond = -1;
    private SimpleDateFormat format;

    static void install(ClassLoader loader) {
        try {
            Class<?> barClass = XposedHelpers.findClass(BAR, loader);
            XposedHelpers.findAndHookMethod(barClass, "dispatchTouchEvent", MotionEvent.class,
                    new XC_MethodHook() {
                        @Override
                        protected void beforeHookedMethod(MethodHookParam hook) {
                            StatusClock state = stateOf(hook.thisObject);
                            if (state != null && state.enabled) {
                                state.touch((MotionEvent) hook.args[0]);
                                DISPATCH.set(state);
                            }
                        }

                        @Override
                        protected void afterHookedMethod(MethodHookParam hook) {
                            DISPATCH.remove();
                        }
                    });
            XposedHelpers.findAndHookMethod(CLOCK, loader, "updateTime", new XC_MethodHook() {
                @Override
                protected void afterHookedMethod(MethodHookParam hook) {
                    StatusClock state = stateOf(hook.thisObject);
                    if (state != null && state.seconds && !hook.hasThrowable()) {
                        state.render();
                    }
                }
            });
            XposedHelpers.findAndHookMethod(CLOCK, loader, "onAttachedToWindow", new XC_MethodHook() {
                @Override
                protected void afterHookedMethod(MethodHookParam hook) {
                    TextView view = (TextView) hook.thisObject;
                    if (hook.hasThrowable() || view.getId() == View.NO_ID || stateOf(view) != null
                            || !"clock".equals(view.getResources().getResourceEntryName(view.getId()))) {
                        return;
                    }
                    for (ViewParent parent = view.getParent(); parent != null; parent = parent.getParent()) {
                        if (barClass.isInstance(parent)) {
                            new StatusClock(view, (View) parent).attach();
                            return;
                        }
                    }
                }
            });
            // Xiaomi calls this for every event of the second tap, starting with DOWN.
            // Leave the original touch stream intact for notification shade drags.
            XposedHelpers.findAndHookMethod(TAP_LISTENER, loader, "onDoubleTapEvent", MotionEvent.class,
                    new XC_MethodHook() {
                        @Override
                        protected void beforeHookedMethod(MethodHookParam hook) {
                            StatusClock current = visibleClock.get();
                            MotionEvent event = (MotionEvent) hook.args[0];
                            if (event.getActionMasked() == MotionEvent.ACTION_DOWN) {
                                reservedDown = current != null && current.enabled && current.inside(event)
                                        ? event.getDownTime() : -1;
                            }
                            if (reservedDown == event.getDownTime()) {
                                hook.setResult(true);
                            }
                        }
                    });
            // HyperOS can report one half of a clock double tap as a delayed single tap.
            XposedHelpers.findAndHookMethod(TAP_LISTENER, loader, "onSingleTapConfirmed", MotionEvent.class,
                    new XC_MethodHook() {
                        @Override
                        protected void beforeHookedMethod(MethodHookParam hook) {
                            StatusClock current = visibleClock.get();
                            MotionEvent event = (MotionEvent) hook.args[0];
                            if (current != null && current.enabled && event != null
                                    && (event.getDownTime() == current.matchedFirst
                                    || event.getDownTime() == current.matchedSecond)) {
                                hook.setResult(true);
                            }
                        }
                    });
            // HyperOS can inline the gesture listener and invoke the scroll action directly.
            XposedHelpers.findAndHookMethod("com.miui.systemui.statusbar.StatusBarClickTool", loader,
                    "invokeInputManager", boolean.class, new XC_MethodHook() {
                        @Override
                        protected void beforeHookedMethod(MethodHookParam hook) {
                            StatusClock current = DISPATCH.get();
                            if (current != null && current.secondTap && (boolean) hook.args[0]) {
                                hook.setResult(null);
                            }
                        }
                    });
        } catch (Throwable error) {
            XposedBridge.log("PersonalSettings: status clock unavailable: " + error);
        }
    }

    private static StatusClock stateOf(Object view) {
        return (StatusClock) XposedHelpers.getAdditionalInstanceField(view, STATE);
    }

    private StatusClock(TextView clock, View bar) {
        this.clock = clock;
        this.bar = bar;
        ViewConfiguration config = ViewConfiguration.get(clock.getContext());
        slop = config.getScaledTouchSlop();
        doubleSlop = config.getScaledDoubleTapSlop();
    }

    private void attach() {
        Context context = clock.getContext();
        XposedBridge.log("PersonalSettings: status clock attached");
        ContentObserver observer = new ContentObserver(clock.getHandler()) {
            @Override
            public void onChange(boolean selfChange) {
                if (stateOf(clock) == StatusClock.this) {
                    readSetting();
                }
            }
        };
        context.getContentResolver().registerContentObserver(
                Settings.Global.getUriFor(Feature.CLOCK_DOUBLE_TAP.key), false, observer);
        XposedHelpers.setAdditionalInstanceField(clock, STATE, this);
        XposedHelpers.setAdditionalInstanceField(bar, STATE, this);
        visibleClock = new WeakReference<>(this);
        clock.addOnAttachStateChangeListener(new View.OnAttachStateChangeListener() {
            @Override
            public void onViewAttachedToWindow(View view) {}

            @Override
            public void onViewDetachedFromWindow(View view) {
                view.removeOnAttachStateChangeListener(this);
                context.getContentResolver().unregisterContentObserver(observer);
                if (stateOf(bar) == StatusClock.this) {
                    XposedHelpers.removeAdditionalInstanceField(bar, STATE);
                }
                XposedHelpers.removeAdditionalInstanceField(clock, STATE);
                if (visibleClock.get() == StatusClock.this) {
                    visibleClock.clear();
                }
                if (seconds) {
                    stopSeconds();
                }
            }
        });
        readSetting();
    }

    private void readSetting() {
        enabled = Feature.CLOCK_DOUBLE_TAP.isEnabled(clock.getContext().getContentResolver());
        tracking = false;
        secondTap = false;
        firstUp = 0;
        if (!enabled && seconds) {
            stopSeconds();
        }
    }

    private boolean inside(MotionEvent event) {
        return clock.isShown() && clock.getGlobalVisibleRect(bounds)
                && bounds.contains((int) event.getRawX(), (int) event.getRawY());
    }

    private void touch(MotionEvent event) {
        int action = event.getActionMasked();
        float x = event.getRawX();
        float y = event.getRawY();
        if (action == MotionEvent.ACTION_DOWN) {
            tracking = inside(event);
            downX = x;
            downY = y;
            secondTap = tracking && firstUp != 0
                    && event.getDownTime() - firstUp <= ViewConfiguration.getDoubleTapTimeout()
                    && Math.hypot(x - lastX, y - lastY) <= doubleSlop;
        }
        if (!tracking || event.getPointerCount() != 1 || action == MotionEvent.ACTION_CANCEL
                || Math.hypot(x - downX, y - downY) > slop
                || event.getEventTime() - event.getDownTime() > ViewConfiguration.getLongPressTimeout()) {
            tracking = false;
            firstUp = 0;
            return;
        }
        if (action != MotionEvent.ACTION_UP) {
            return;
        }
        tracking = false;
        if (secondTap) {
            matchedFirst = firstDown;
            matchedSecond = event.getDownTime();
            firstUp = 0;
            if (seconds) {
                stopSeconds();
            } else {
                startSeconds();
            }
        } else {
            firstDown = event.getDownTime();
            firstUp = event.getEventTime();
            lastX = x;
            lastY = y;
        }
    }

    private final BroadcastReceiver screen = new BroadcastReceiver() {
        @Override
        public void onReceive(Context context, Intent intent) {
            clock.removeCallbacks(tick);
            if (seconds && !Intent.ACTION_SCREEN_OFF.equals(intent.getAction())) {
                format = null;
                tick.run();
            }
        }
    };

    private void startSeconds() {
        IntentFilter filter = new IntentFilter(Intent.ACTION_SCREEN_OFF);
        filter.addAction(Intent.ACTION_SCREEN_ON);
        filter.addAction(Intent.ACTION_TIME_CHANGED);
        filter.addAction(Intent.ACTION_TIMEZONE_CHANGED);
        filter.addAction(Intent.ACTION_LOCALE_CHANGED);
        clock.getContext().registerReceiver(screen, filter, Context.RECEIVER_NOT_EXPORTED);
        seconds = true;
        tick.run();
    }

    private void stopSeconds() {
        seconds = false;
        clock.removeCallbacks(tick);
        clock.getContext().unregisterReceiver(screen);
        format = null;
        if (clock.isAttachedToWindow()) {
            XposedHelpers.callMethod(clock, "updateTime");
        }
    }

    private final Runnable tick = new Runnable() {
        @Override
        public void run() {
            if (!seconds || !clock.isAttachedToWindow()
                    || !clock.getContext().getSystemService(PowerManager.class).isInteractive()) {
                return;
            }
            if (clock.isShown()) {
                render();
            }
            clock.postDelayed(this, 1000 - System.currentTimeMillis() % 1000);
        }
    };

    private void render() {
        if (format == null) {
            Context context = clock.getContext();
            Locale locale = context.getResources().getConfiguration().getLocales().get(0);
            String skeleton = DateFormat.is24HourFormat(context) ? "Hms" : "hms";
            String pattern = DateFormat.getBestDateTimePattern(locale, skeleton);
            format = new SimpleDateFormat(pattern, locale);
            format.setTimeZone(TimeZone.getDefault());
        }
        String text = format.format(new Date());
        if (!text.contentEquals(clock.getText())) {
            clock.setText(text);
        }
    }
}
