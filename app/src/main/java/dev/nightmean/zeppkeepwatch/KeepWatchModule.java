package dev.nightmean.zeppkeepwatch;

import android.app.Activity;
import android.app.Application;
import android.app.Instrumentation;
import android.os.Bundle;

import org.luckypray.dexkit.DexKitBridge;
import org.luckypray.dexkit.query.FindMethod;
import org.luckypray.dexkit.query.matchers.MethodMatcher;
import org.luckypray.dexkit.result.MethodData;

import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicBoolean;

import de.robv.android.xposed.IXposedHookLoadPackage;
import de.robv.android.xposed.XC_MethodHook;
import de.robv.android.xposed.XposedBridge;
import de.robv.android.xposed.XposedHelpers;
import de.robv.android.xposed.callbacks.XC_LoadPackage.LoadPackageParam;

/**
 * Zepp allows one sign-in per account. When another app takes the sign-in, Zepp's conflict handler
 * deletes the paired devices, but signs in again (which downloads them) only while Zepp is on
 * screen. In the background the watch is lost until the owner opens Zepp.
 *
 * <p>This skips only that cleanup, only in the background. The conflict stays recorded, so Zepp
 * still signs in again when it is opened. A normal sign-out is not changed.
 *
 * <p>It also repairs a startup race. Zepp reads the account once. If a background thread asks for it
 * before the startup task opens the user's database, Zepp reads an empty one, takes the owner as
 * signed out and does not connect the watch until its next start.
 */
public final class KeepWatchModule implements IXposedHookLoadPackage {
    private static final String TAG = "[ZeppStayPaired " + BuildConfig.VERSION_NAME
            + " " + BuildConfig.GIT_HASH + "] ";
    private static final String ZEPP = "com.huami.watch.hmwatchmanager";
    private static final String ACCOUNT_DELEGATE =
            "com.xiaomi.hm.health.di.koin.imp.AccountDelegateImp";
    private static final String STARTUP_TASK =
            "com.xiaomi.hm.health.init.coldlaunch.ExistingUserInitTask";
    private static final String ACCOUNT = "com.xiaomi.hm.health.model.account.HMPersonInfo";

    private final ThreadLocal<Boolean> inConflictHandler = new ThreadLocal<>();
    private final ThreadLocal<Boolean> inStartupTask = new ThreadLocal<>();
    private volatile int startedActivities;

    @Override
    public void handleLoadPackage(LoadPackageParam zepp) {
        if (!ZEPP.equals(zepp.packageName) || !ZEPP.equals(zepp.processName)) {
            return;
        }
        try (DexKitBridge dex = openDex(zepp)) {
            // Separate, so that a Zepp update that breaks one does not stop the other.
            activate("Conflict protection", () -> protectFromConflict(dex, zepp.classLoader));
            activate("Startup repair", () -> repairStartup(dex, zepp.classLoader));
        } catch (Throwable e) {
            log("Not active: cannot search Zepp. " + e);
            XposedBridge.log(e);
        }
    }

    private static DexKitBridge openDex(LoadPackageParam zepp) {
        System.loadLibrary("dexkit");
        return DexKitBridge.create(zepp.appInfo.sourceDir);
    }

    private interface Feature {
        String start() throws ReflectiveOperationException;
    }

    private static void activate(String name, Feature feature) {
        try {
            long start = System.nanoTime();
            String details = feature.start();
            log(name + ": Active. " + details + ", " + (System.nanoTime() - start) / 1_000_000 + " ms");
        } catch (Throwable e) {
            log(name + ": Not active, this Zepp version does not match. " + e);
            XposedBridge.log(e);
        }
    }

    /** Zepp renames these methods in each release, so they are found by what they use. */
    private String protectFromConflict(DexKitBridge dex, ClassLoader loader)
            throws ReflectiveOperationException {
        MethodData handlerData = only("conflict handler", dex.findMethod(FindMethod.create()
                .matcher(MethodMatcher.create()
                        .returnType("void")
                        .paramTypes("long")
                        .usingStrings("mutexTime", "MUTEX_TIME"))));
        List<MethodData> cleanups = new ArrayList<>();
        for (MethodData called : handlerData.getInvokes()) {
            if (ACCOUNT_DELEGATE.equals(called.getClassName())
                    && "void".equals(called.getReturnTypeName())
                    && called.getParamTypeNames().isEmpty()) {
                cleanups.add(called);
            }
        }
        Method handler = handlerData.getMethodInstance(loader);
        Method cleanup = only("cleanup", cleanups).getMethodInstance(loader);
        trackForeground();
        hookConflict(handler, cleanup);
        return "Handler " + handler + ", cleanup " + cleanup;
    }

    private String repairStartup(DexKitBridge dex, ClassLoader loader)
            throws ReflectiveOperationException {
        MethodData taskData = only("startup task", dex.findMethod(FindMethod.create()
                .matcher(MethodMatcher.create()
                        .declaredClass(STARTUP_TASK)
                        .usingStrings("ExistingUserInitTask"))));
        List<MethodData> openers = new ArrayList<>();
        for (MethodData called : taskData.getInvokes()) {
            if ("void".equals(called.getReturnTypeName()) && called.getParamTypeNames().equals(
                    List.of("android.content.Context", "java.lang.String", "java.lang.String"))) {
                openers.add(called);
            }
        }
        Method task = taskData.getMethodInstance(loader);
        Method openDatabase = only("database opener", openers).getMethodInstance(loader);
        AtomicBoolean accountRead = (AtomicBoolean) XposedHelpers.getStaticObjectField(
                loader.loadClass(ACCOUNT), "isInitialized");
        hookStartup(task, openDatabase, accountRead);
        return "Task " + task + ", database " + openDatabase;
    }

    private static MethodData only(String what, List<MethodData> found) {
        if (found.size() != 1) {
            throw new IllegalStateException("Expected 1 " + what + ", found " + found.size());
        }
        return found.get(0);
    }

    /** A sign-in opens the database too. It must stay unchanged, so only the startup task counts. */
    private void hookStartup(Method task, Method openDatabase, AtomicBoolean accountRead) {
        XposedBridge.hookMethod(task, new XC_MethodHook() {
            @Override
            protected void beforeHookedMethod(MethodHookParam param) {
                inStartupTask.set(true);
            }

            @Override
            protected void afterHookedMethod(MethodHookParam param) {
                inStartupTask.remove();
            }
        });
        XposedBridge.hookMethod(openDatabase, new XC_MethodHook() {
            @Override
            protected void afterHookedMethod(MethodHookParam param) {
                if (inStartupTask.get() == null || param.hasThrowable()) {
                    return;
                }
                // Zepp holds this lock while it reads, so an unfinished early read is included.
                synchronized (accountRead) {
                    if (accountRead.compareAndSet(true, false)) {
                        log("The account was read too early: Zepp reads it again");
                    }
                }
            }
        });
    }

    private void hookConflict(Method handler, Method cleanup) {
        XposedBridge.hookMethod(handler, new XC_MethodHook() {
            @Override
            protected void beforeHookedMethod(MethodHookParam param) {
                inConflictHandler.set(true);
            }

            @Override
            protected void afterHookedMethod(MethodHookParam param) {
                inConflictHandler.remove();
            }
        });
        XposedBridge.hookMethod(cleanup, new XC_MethodHook() {
            @Override
            protected void beforeHookedMethod(MethodHookParam param) {
                if (inConflictHandler.get() == null) {
                    return;
                }
                if (startedActivities > 0) {
                    log("Sign-in conflict on screen: Zepp signs in again itself");
                    return;
                }
                log("Sign-in conflict in the background: kept the paired devices");
                param.setResult(null);
            }
        });
    }

    /** Same rule as Zepp's own foreground flag: at least one activity is started. */
    private void trackForeground() {
        XposedHelpers.findAndHookMethod(Instrumentation.class, "callApplicationOnCreate",
                Application.class, new XC_MethodHook() {
                    @Override
                    protected void beforeHookedMethod(MethodHookParam param) {
                        ((Application) param.args[0])
                                .registerActivityLifecycleCallbacks(new StartedCounter());
                    }
                });
    }

    private static void log(String message) {
        XposedBridge.log(TAG + message);
    }

    /** Android calls this on the main thread only. */
    private final class StartedCounter implements Application.ActivityLifecycleCallbacks {
        @Override
        public void onActivityStarted(Activity activity) {
            startedActivities = startedActivities + 1;
        }

        @Override
        public void onActivityStopped(Activity activity) {
            startedActivities = Math.max(0, startedActivities - 1);
        }

        @Override
        public void onActivityCreated(Activity activity, Bundle state) {
        }

        @Override
        public void onActivityResumed(Activity activity) {
        }

        @Override
        public void onActivityPaused(Activity activity) {
        }

        @Override
        public void onActivitySaveInstanceState(Activity activity, Bundle state) {
        }

        @Override
        public void onActivityDestroyed(Activity activity) {
        }
    }
}
