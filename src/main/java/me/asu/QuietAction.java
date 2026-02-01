package me.asu;


import java.util.Objects;
import java.util.concurrent.Callable;

/**
 * 静默处理
 */
public class QuietAction {
    /**
     * 执行一个操作，忽略任何异常
     *
     * @param actions 要执行的操作
     */
    public static ActionResult[] execute(QuietRunnable... actions) {
        if (actions == null) {
            return null; // 如果没有操作，直接返回
        }
        ActionResult[] results = new ActionResult[actions.length];
        for (int i = 0; i < actions.length; i++) {
            QuietRunnable action = actions[i];
            try {
                action.run();
                results[i] = new ActionResult(true, null, null);
            } catch (Exception e) {
                // 忽略异常
                results[i] = new ActionResult(false, null, e);
            }
        }
        return results;
    }

    /**
     * 执行一个操作，并返回结果，忽略任何异常
     *
     * @param actions 要执行的操作
     * @return 操作结果或 null
     */
    public static ActionResult[] execute(Callable<?>... actions) {
        if (actions == null || actions.length == 0) {
            return null; // 如果没有操作，直接返回 null
        }
        ActionResult[] results = new ActionResult[actions.length];
        for (int i = 0, actionsLength = actions.length; i < actionsLength; i++) {
            Callable<?> action = actions[i];
            try {
                Object ret = action.call();
                results[i] = new ActionResult(true, ret, null);
            } catch (Exception e) {
                // 忽略异常
                results[i] = new ActionResult(false, null, e);
            }
        }
        return results; // 返回结果列表
    }


    public static <T> T executeWithUncheckedEx(Callable<T> action) {
        Objects.requireNonNull(action);

        try {
            return action.call();
        } catch (Throwable e) {
            if (e instanceof RuntimeException) {
                throw (RuntimeException) e;
            } else if (e instanceof Error) {
                throw (Error) e;
            } else {
                throw new RuntimeException(e);
            }
        }

    }

    public static void executeWithUncheckedEx(QuietRunnable action) {
        Objects.requireNonNull(action);

        try {
            action.run();
        } catch (Throwable e) {
            if (e instanceof RuntimeException) {
                throw (RuntimeException) e;
            } else if (e instanceof Error) {
                throw (Error) e;
            } else {
                throw new RuntimeException(e);
            }
        }
    }

    public static interface QuietRunnable {
        void run() throws Exception;
    }
}